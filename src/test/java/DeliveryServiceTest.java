import model.Customer;
import model.Courier;
import model.Delivery;
import model.DeliveryStatus;
import model.Package;

import repo.DeliveryRepo;
import repo.InMemoryDeliveryRepo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import config.ApplicationConfig;
import service.DeliveryService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.io.TempDir;
import service.FailingNotificationService;
import service.NotificationService;

public class DeliveryServiceTest {

    private DeliveryService deliveryService;
    private InMemoryDeliveryRepo repo;

    @BeforeEach
    void setUp() {
        repo = new InMemoryDeliveryRepo();
        deliveryService = new DeliveryService(repo);
    }

    @Test
    void test1() {
        // Тест 1: Успешный сценарий корректной последовательности статусов
        Package pkg = new Package("P01", "Электроника", 1.5);
        Customer customer = new Customer("C01", "Иван Иванов", "ул. Ленина, д. 10");
        Courier courier = new Courier("CR01", "Петр Петров");

        Delivery delivery = deliveryService.createDelivery("D01", pkg, customer);
        assertEquals(DeliveryStatus.CREATED, delivery.getStatus());

        deliveryService.assignCourier("D01", courier);
        assertEquals(DeliveryStatus.ASSIGNED, delivery.getStatus());

        deliveryService.changeStatus("D01", DeliveryStatus.IN_TRANSIT);
        assertEquals(DeliveryStatus.IN_TRANSIT, delivery.getStatus());

        deliveryService.changeStatus("D01", DeliveryStatus.DELIVERED);
        assertEquals(DeliveryStatus.DELIVERED, delivery.getStatus());
    }

    @Test
    void test2() {
        Package pkg = new Package("P02", "Книги", 0.8);
        Customer customer = new Customer("C02", "Анна Сидорова", "пр. Независимости, д. 50");

        deliveryService.createDelivery("D02", pkg, customer);

        assertThrows(IllegalStateException.class, () -> {
            deliveryService.changeStatus("D02", DeliveryStatus.DELIVERED);
        });
    }

    @Test
    void test3() {
        Package pkg = new Package("P03", "Одежда", 0.5);
        Customer customer = new Customer("C03", "Алексей Смирнов", "ул. Победителей, д. 15");

        deliveryService.createDelivery("D03", pkg, customer);
        deliveryService.changeStatus("D03", DeliveryStatus.CANCELLED);

        // Попытка сменить статус у уже отмененной доставки должна вызвать исключение
        assertThrows(IllegalStateException.class, () -> {
            deliveryService.changeStatus("D03", DeliveryStatus.IN_TRANSIT);
        });
    }

    @Test
    void test4() {
        Package pkg = new Package("P04", "Велосипед", 5);
        Customer customer = new Customer("C04", "Александр Шмат", "пр. Держинского, д. 11");
        Courier courier = new Courier("CR01", "Петр Петров");

        Delivery delivery = deliveryService.createDelivery("D04", pkg, customer);
        assertEquals(DeliveryStatus.CREATED, delivery.getStatus());

        assertThrows(IllegalStateException.class, () -> {
            deliveryService.changeStatus("D04", DeliveryStatus.IN_TRANSIT);
        });
    }

    @Test
    void test5() {
        // Тест 5: Ошибка создания доставки — пустой идентификатор (ERROR-логирование)
        Package pkg = new Package("P05", "Hardware", 2.0);
        Customer customer = new Customer("C05", "Елена Ковалева", "ул. Гагарина, д. 3");

        assertThrows(IllegalArgumentException.class, () -> {
            deliveryService.createDelivery("   ", pkg, customer);
        });
    }

    @Test
    void testEnvironmentConfigurationControlsCourierLimitAndDeliveryCost() {
        verifyEnvironment("config/dev.properties", "dev", 2, 5.0);
        verifyEnvironment("config/test.properties", "test", 1, 8.0);
    }

    private void verifyEnvironment(String configPath, String environment,
                                   int maxOrdersPerCourier, double baseDeliveryCost) {
        ApplicationConfig config = ApplicationConfig.loadFrom(configPath);
        assertEquals(environment, config.getEnvironment());
        assertEquals(maxOrdersPerCourier, config.getMaxOrdersPerCourier());
        assertEquals(baseDeliveryCost, config.getBaseDeliveryCost(), 0.00001);

        DeliveryService configuredService = new DeliveryService(new InMemoryDeliveryRepo(), config);
        Package pkg = new Package("P-config", "Test package", 2.0);
        Customer customer = new Customer("C-config", "Test customer", "Test address");
        Courier courier = new Courier("CR-config", "Test courier");

        for (int i = 0; i < maxOrdersPerCourier; i++) {
            String deliveryId = "D-config-" + i;
            configuredService.createDelivery(deliveryId, pkg, customer);
            configuredService.assignCourier(deliveryId, courier);
        }

        configuredService.createDelivery("D-config-over-limit", pkg, customer);
        assertThrows(IllegalStateException.class,
                () -> configuredService.assignCourier("D-config-over-limit", courier));
        assertEquals(baseDeliveryCost + 1.0,
                configuredService.calculateDeliveryCost("D-config-0"), 0.00001);
    }

    @Test
    void rejectAssignmentToNullCourierWithoutChangingState() {
        Package pkg = new Package("P-null", "Package", 1.0);
        Customer customer = new Customer("C-null", "Customer", "Address");
        Delivery delivery = deliveryService.createDelivery("D-null-courier", pkg, customer);
        // argument поменял на state
        assertThrows(IllegalStateException.class,
                () -> deliveryService.assignCourier(delivery.getId(), null));
        assertNull(delivery.getCourier());
        assertEquals(DeliveryStatus.CREATED, delivery.getStatus());
    }

    @Test
    void rejectAssignmentToCourierWithBlankIdWithoutChangingState() {
        Package pkg = new Package("P-blank", "Package", 1.0);
        Customer customer = new Customer("C-blank", "Customer", "Address");
        Delivery delivery = deliveryService.createDelivery("D-blank-courier", pkg, customer);

        assertThrows(IllegalArgumentException.class,
                () -> deliveryService.assignCourier(delivery.getId(), new Courier(" ", "Unknown")));
        assertNull(delivery.getCourier());
        assertEquals(DeliveryStatus.CREATED, delivery.getStatus());
    }

    @Test
    void courierLimitBoundaryAcceptsOneAndRejectsSecond() {
        ApplicationConfig config = ApplicationConfig.loadFrom("config/test.properties");
        DeliveryService configuredService = new DeliveryService(repo, config);
        Package pkg = new Package("P-limit", "Package", 1.0);
        Customer customer = new Customer("C-limit", "Customer", "Address");
        Courier courier = new Courier("CR-limit", "Boundary Courier");

        Delivery first = configuredService.createDelivery("D-limit-1", pkg, customer);
        configuredService.assignCourier(first.getId(), courier);
        assertSame(courier, first.getCourier());

        Delivery second = configuredService.createDelivery("D-limit-2", pkg, customer);
        assertThrows(IllegalStateException.class,
                () -> configuredService.assignCourier(second.getId(), courier));
        assertNull(second.getCourier());
        assertEquals(DeliveryStatus.CREATED, second.getStatus());
    }

    @Test
    void rejectRepeatedAssignmentAndPreserveOriginalCourier() {
        Package pkg = new Package("P-repeat", "Package", 1.0);
        Customer customer = new Customer("C-repeat", "Customer", "Address");
        Courier firstCourier = new Courier("CR-repeat-1", "First Courier");
        Courier secondCourier = new Courier("CR-repeat-2", "Second Courier");
        Delivery delivery = deliveryService.createDelivery("D-repeat", pkg, customer);
        deliveryService.assignCourier(delivery.getId(), firstCourier);

        assertThrows(IllegalStateException.class,
                () -> deliveryService.assignCourier(delivery.getId(), firstCourier));
        assertSame(firstCourier, delivery.getCourier());
        assertEquals(DeliveryStatus.ASSIGNED, delivery.getStatus());

        assertThrows(IllegalStateException.class,
                () -> deliveryService.assignCourier(delivery.getId(), secondCourier));
        assertSame(firstCourier, delivery.getCourier());
    }

    @Test
    void notificationFailureDoesNotRollBackAssignmentAndServiceRecovers() {
        ApplicationConfig config = ApplicationConfig.loadFrom("config/dev.properties");
        NotificationService failingNotification = new FailingNotificationService();
        DeliveryService failingService =
                new DeliveryService(repo, config, failingNotification);
        Package pkg = new Package("P-notification", "Package", 1.0);
        Customer customer = new Customer("C-notification", "Customer", "Address");
        Courier courier = new Courier("CR-notification", "Notification Courier");
        Delivery failedDelivery =
                failingService.createDelivery("D-notification-failure", pkg, customer);

        failingService.assignCourier(failedDelivery.getId(), courier);
        assertSame(courier, failedDelivery.getCourier());
        assertEquals(DeliveryStatus.ASSIGNED, failedDelivery.getStatus());

        Delivery nextDelivery =
                failingService.createDelivery("D-recovery", pkg, customer);
        failingService.assignCourier(nextDelivery.getId(), courier);
        assertSame(courier, nextDelivery.getCourier());
        assertEquals(DeliveryStatus.ASSIGNED, nextDelivery.getStatus());
    }

    @TempDir
    Path tempDir;

    @Test
    void rejectInvalidCourierLimitFromConfiguration() throws Exception {
        Path invalidConfig = tempDir.resolve("invalid.properties");
        Files.writeString(invalidConfig,
                "app.environment=test\n"
                        + "app.name=DeliveryService\n"
                        + "max.orders.per.courier=0\n"
                        + "delivery.base.cost=8\n");

        assertThrows(IllegalStateException.class,
                () -> ApplicationConfig.loadFrom(invalidConfig.toString()));
    }
}