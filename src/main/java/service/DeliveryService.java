package service;

import model.Courier;
import model.Customer;
import model.Delivery;
import model.DeliveryStatus;
import repo.DeliveryRepo;
import config.ApplicationConfig;
import metrics.DeliveryMetrics;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DeliveryService {
    private static final Logger logger = LoggerFactory.getLogger(DeliveryService.class);

    private final DeliveryRepo repo;
    private final DeliveryMetrics metrics = DeliveryMetrics.getInstance();

    // Настройки из внешней конфигурации (ЛР №7, вариант 10)
    private final int maxOrdersPerCourier;
    private final double baseDeliveryCost;
    private final String secretToken;
    private final NotificationService notificationService;

    /** Конструктор без конфигурации - значения по умолчанию (используется существующими тестами). */
    public DeliveryService(DeliveryRepo repo) {
        this(repo, 3, 5.0, null, new ConsoleNotificationService());
    }

    /** Конфигурация передается через конструктор (ЛР №7, Требование 4 Part 2). */
    public DeliveryService(DeliveryRepo repo, ApplicationConfig config) {
        this(repo, config.getMaxOrdersPerCourier(), config.getBaseDeliveryCost(),
                config.getSecretToken(), new ConsoleNotificationService());
    }

    public DeliveryService(DeliveryRepo repo, ApplicationConfig config,
                           NotificationService notificationService) {
        this(repo, config.getMaxOrdersPerCourier(), config.getBaseDeliveryCost(),
                config.getSecretToken(), notificationService);
    }

    private DeliveryService(DeliveryRepo repo, int maxOrdersPerCourier,
                            double baseDeliveryCost, String secretToken,
                            NotificationService notificationService) {
        this.repo = repo;
        this.maxOrdersPerCourier = maxOrdersPerCourier;
        this.baseDeliveryCost = baseDeliveryCost;
        this.secretToken = secretToken;
        this.notificationService = notificationService;
        logger.info("DeliveryService configured: maxOrdersPerCourier={}, baseDeliveryCost={}",
                maxOrdersPerCourier, baseDeliveryCost);
    }

    public Delivery createDelivery(String deliveryId, model.Package pkg, Customer customer) {
        logger.info("Delivery request received for ID: {}", deliveryId);
        metrics.incrementOperations();

        // Использование метода isBlank() из библиотеки commons-lang3
        if (StringUtils.isBlank(deliveryId)) {
            logger.error("Delivery operation failed: delivery ID must not be blank");
            metrics.incrementError();
            throw new IllegalArgumentException("Идентификатор доставки не может быть пустым");
        }
        if (pkg == null || customer == null) {
            logger.error("Delivery operation failed: package and customer must be provided for ID: {}", deliveryId);
            metrics.incrementError();
            throw new IllegalArgumentException("Посылка и клиент должны быть указаны");
        }

        Delivery delivery = new Delivery(deliveryId, pkg, customer);
        repo.save(delivery);
        metrics.incrementSuccess();
        metrics.incrementDeliveriesCreated();
        logger.info("Delivery created for ID: {} with status: {}", deliveryId, delivery.getStatus());
        return delivery;
    }

    public void assignCourier(String deliveryId, Courier courier) {
        logger.info("Courier assignment started for delivery ID: {}", deliveryId);
        metrics.incrementOperations();
        try {
            if (StringUtils.isBlank(deliveryId)) {
                throw new IllegalArgumentException("Идентификатор доставки не может быть пустым");
            }
            if (courier == null || StringUtils.isBlank(courier.getId())
                    || StringUtils.isBlank(courier.getName())) {
                throw new IllegalArgumentException("Курьер не существует или указан некорректно");
            }
            Delivery delivery = getDeliveryOrThrow(deliveryId);
            if (delivery.getCourier() != null) {
                throw new IllegalStateException(
                        "Заказ " + deliveryId + " уже назначен курьеру "
                                + delivery.getCourier().getName());
            }
            checkCourierLimit(courier);
            delivery.setCourier(courier);
            delivery.updateStatus(DeliveryStatus.ASSIGNED);
            repo.save(delivery);
            metrics.incrementSuccess();
            logger.info("Courier {} assigned to delivery ID: {}", courier.getName(), deliveryId);
            sendAssignmentNotification(deliveryId, courier);
        } catch (RuntimeException e) {
            metrics.incrementError();
            logger.warn("Courier assignment failed for delivery ID {}: {}", deliveryId, e.getMessage());
            throw e;
        }
    }

    private void sendAssignmentNotification(String deliveryId, Courier courier) {
        try {
            notificationService.sendNotification(
                    "Заказ " + deliveryId + " назначен курьеру " + courier.getName());
        } catch (RuntimeException e) {
            metrics.incrementNotificationError();
            logger.error("Notification dependency unavailable for delivery {}: {}",
                    deliveryId, e.getMessage());
        }
    }

    /** Проверка лимита активных заказов на курьера из внешней конфигурации. */
    private void checkCourierLimit(Courier courier) {
        long activeOrders = repo.findAll().stream()
                .filter(d -> d.getCourier() != null
                        && courier.getId().equals(d.getCourier().getId())
                        && d.getStatus() != DeliveryStatus.DELIVERED
                        && d.getStatus() != DeliveryStatus.CANCELLED)
                .count();
        if (activeOrders >= maxOrdersPerCourier) {
            logger.warn("Courier {} has reached the configured limit of active orders: {}",
                    courier.getName(), maxOrdersPerCourier);
            throw new IllegalStateException(
                    "Превышен лимит активных заказов для курьера " + courier.getName()
                            + " (максимум: " + maxOrdersPerCourier + ")");
        }
    }

    /** Расчет стоимости доставки: базовая стоимость из конфигурации + вес посылки. */
    public double calculateDeliveryCost(String deliveryId) {
        Delivery delivery = getDeliveryOrThrow(deliveryId);
        double cost = baseDeliveryCost + delivery.getPkg().getWeightKg() * 0.5;
        logger.info("Delivery cost calculated for ID: {}: base={} + weight -> {}",
                deliveryId, baseDeliveryCost, cost);
        return cost;
    }

    /**
     * Административная операция переназначения заказа другому курьеру.
     * Требует секретный тестовый токен (передается через APP_SECRET_TOKEN /
     * Jenkins Credentials и никогда не логируется).
     */
    public void reassignCourier(String deliveryId, Courier newCourier, String providedToken) {
        if (secretToken == null) {
            logger.error("Reassign operation is not available: secret token is not configured");
            throw new IllegalStateException("Операция переназначения недоступна: секрет не настроен");
        }
        if (providedToken == null || !secretToken.equals(providedToken)) {
            logger.warn("Reassign operation rejected: provided token is invalid for delivery ID: {}", deliveryId);
            throw new SecurityException("Недостаточно прав для переназначения заказа");
        }
        Delivery delivery = getDeliveryOrThrow(deliveryId);
        checkCourierLimit(newCourier);
        delivery.setCourier(newCourier);
        repo.save(delivery);
        logger.info("Delivery ID: {} reassigned to courier {} (operation authorized)",
                deliveryId, newCourier.getName());
    }

    public void changeStatus(String deliveryId, DeliveryStatus newStatus) {
        metrics.incrementOperations();
        try {
            if (StringUtils.isBlank(deliveryId)) {
                logger.error("Delivery operation failed: delivery ID must not be blank");
                throw new IllegalArgumentException("Идентификатор доставки не может быть пустым");
            }
            Delivery delivery = getDeliveryOrThrow(deliveryId);
            try {
                delivery.updateStatus(newStatus);
            } catch (IllegalStateException e) {
                logger.warn("Invalid status transition attempted for delivery ID: {} from {} to {}",
                        deliveryId, delivery.getStatus(), newStatus);
                throw e;
            }
            repo.save(delivery);
            metrics.incrementSuccess();
            logger.info("Delivery status updated for ID: {} to status: {}", deliveryId, newStatus);
        } catch (RuntimeException e) {
            metrics.incrementError();
            throw e;
        }
    }

    public Delivery getDeliveryOrThrow(String deliveryId) {
        return repo.findById(deliveryId)
                .orElseThrow(() -> {
                    logger.error("Delivery operation failed: delivery with ID {} not found in repository", deliveryId);
                    return new IllegalArgumentException("Доставка с ID " + deliveryId + " не найдена");
                });
    }
}