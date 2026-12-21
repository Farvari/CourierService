package org.example;
import com.sun.net.httpserver.HttpServer;
import config.ApplicationConfig;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import metrics.DeliveryMetrics;
import model.Courier;
import model.Customer;
import model.Delivery;
import model.DeliveryStatus;
import repo.DeliveryRepo;
import repo.InMemoryDeliveryRepo;
import service.DeliveryService;

public class Main {
    public static void main(String[] args) throws Exception {
        // Запускаем сервер метрик на порту 8081
        startMetricsServer(8081);

        // ЛР №7: загрузка внешней конфигурации
        // (-Dapp.config=config/dev.properties или переменная окружения APP_CONFIG)
        ApplicationConfig config = ApplicationConfig.load();
        System.out.println("Конфигурация: окружение " + config.getEnvironment()
                + ", лимит заказов на курьера " + config.getMaxOrdersPerCourier()
                + ", базовая стоимость " + config.getBaseDeliveryCost());

        DeliveryRepo repo = new InMemoryDeliveryRepo();
        // Настройки из конфигурации передаются сервису через конструктор
        DeliveryService deliveryService = new DeliveryService(repo, config);

        model.Package pkg = new model.Package("P-101", "Игровой ноутбук", 2.5);
        Customer customer = new Customer("C-202", "Иван Иванов", "г. Минск, ул. Свердлова, д. 13a");
        Courier courier = new Courier("CR-303", "Дмитрий");

        System.out.println("Приложение запущено! Ожидание запросов от Prometheus...");
        System.out.println("Нажмите Ctrl+C для выхода.");

        // Счетчик для уникальности ID доставок в цикле
        int counter = 1;

        // Цикл для демонстрации Part 9 (метрики меняются в реальном времени)
        while (true) {
            String deliveryId = "DEL-00" + counter;

            try {
                // 1. Успешный сценарий
                System.out.println("\n--- Выполнение успешной операции #" + counter + " ---");
                Delivery delivery = deliveryService.createDelivery(deliveryId, pkg, customer);
                deliveryService.assignCourier(deliveryId, courier);
                deliveryService.changeStatus(deliveryId, DeliveryStatus.IN_TRANSIT);
                deliveryService.changeStatus(deliveryId, DeliveryStatus.DELIVERED);
                printInfo(delivery);

                // ЛР №7: расчет стоимости доставки (базовая стоимость из конфигурации)
                System.out.println("Стоимость доставки " + deliveryId + ": "
                        + deliveryService.calculateDeliveryCost(deliveryId));

                // ЛР №7: проверка лимита активных заказов на курьера (из конфигурации)
                System.out.println("Проверка лимита заказов курьера (максимум "
                        + config.getMaxOrdersPerCourier() + "):");
                for (int j = 0; j < config.getMaxOrdersPerCourier(); j++) {
                    String extraId = deliveryId + "-E" + j;
                    deliveryService.createDelivery(extraId, pkg, customer);
                    deliveryService.assignCourier(extraId, courier);
                    System.out.println("Заказ " + extraId + " назначен курьеру " + courier.getName());
                }
                try {
                    String overId = deliveryId + "-OVER";
                    deliveryService.createDelivery(overId, pkg, customer);
                    deliveryService.assignCourier(overId, courier);
                    System.out.println("Заказ " + overId + " назначен (лимит не достигнут)");
                } catch (IllegalStateException e) {
                    System.out.println("Отказ (ожидаемо): " + e.getMessage());
                }
                // Освобождаем лимит: отменяем временные заказы
                for (int j = 0; j < config.getMaxOrdersPerCourier(); j++) {
                    deliveryService.changeStatus(deliveryId + "-E" + j, DeliveryStatus.CANCELLED);
                }

                // ЛР №7: операция переназначения с секретом (APP_SECRET_TOKEN, раз за запуск)
                if (counter == 1) {
                    Courier otherCourier = new Courier("CR-404", "Анна");
                    try {
                        deliveryService.reassignCourier(deliveryId, otherCourier,
                                System.getenv("APP_SECRET_TOKEN"));
                        System.out.println("Переназначение заказа " + deliveryId
                                + " курьеру " + otherCourier.getName() + " выполнено");
                    } catch (SecurityException | IllegalStateException e) {
                        System.out.println("Переназначение отклонено: " + e.getMessage());
                    }
                }

                // 2. Ошибочный сценарий (для роста метрики ошибок)
                System.out.println("Генерация ошибочной операции...");
                try {
                    // Попытка повторно перевести в IN_TRANSIT вызовет IllegalStateException
                    deliveryService.changeStatus(deliveryId, DeliveryStatus.IN_TRANSIT);
                } catch (IllegalStateException e) {
                    System.out.println("Перехвачена ожидаемая ошибка: " + e.getMessage());
                }

            } catch (Exception e) {
                System.out.println("Ошибка в цикле: " + e.getMessage());
            }

            counter++;

            // Пауза 10 секунд между итерациями, чтобы успеть посмотреть Prometheus и Grafana
            Thread.sleep(10000);
        }
    }

    private static void startMetricsServer(int port) throws java.io.IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/metrics", exchange -> {
            byte[] response = DeliveryMetrics.getInstance().scrape().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/plain; version=0.0.4; charset=utf-8");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        System.out.println("Metrics endpoint: http://localhost:" + port + "/metrics");
    }

    private static void printInfo(Delivery delivery) {
        System.out.println("ID Доставки  : " + delivery.getId());
        System.out.println("Текущий статус: " + delivery.getStatus());
    }
}