package org.example;
import com.sun.net.httpserver.HttpServer;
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

/*
public class Main {
    public static void main(String[] args) throws Exception {
        // Part 4: HTTP endpoint /metrics для Prometheus (Scrape)
        // 8080 занят Jenkins, поэтому приложение на 8081
        startMetricsServer(8081);

        DeliveryRepo repo = new InMemoryDeliveryRepo();
        DeliveryService deliveryService = new DeliveryService(repo);

        model.Package pkg = new model.Package("P-101", "Игровой ноутбук", 2.5);
        Customer customer = new Customer("C-202", "Иван Иванов", "г. Минск, ул. Свердлова, д. 13a");
        Courier courier = new Courier("CR-303", "Дмитрий");

        System.out.println("\n1. Создание заказа");
        Delivery delivery = deliveryService.createDelivery("DEL-001", pkg, customer);
        printInfo(delivery);

        System.out.println("\n2. Назначение курьера");
        deliveryService.assignCourier("DEL-001", courier);
        delivery = deliveryService.getDeliveryOrThrow("DEL-001");
        printInfo(delivery);

        System.out.println("\n3. Изменение статуса на 'В пути'");
        deliveryService.changeStatus("DEL-001", DeliveryStatus.IN_TRANSIT);
        delivery = deliveryService.getDeliveryOrThrow("DEL-001");
        printInfo(delivery);

        System.out.println("\n4. Изменение статуса на 'Доставлено.'");
        deliveryService.changeStatus("DEL-001", DeliveryStatus.DELIVERED);
        delivery = deliveryService.getDeliveryOrThrow("DEL-001");
        printInfo(delivery);

        System.out.println("\n5. Перехват ошибок");
        try {
            System.out.println("Попытка сменить статус доставленного заказа обратно на IN_TRANSIT:");
            deliveryService.changeStatus("DEL-001", DeliveryStatus.IN_TRANSIT);
        } catch (IllegalStateException e) {
            System.out.println(e.getMessage());
        }

        try {
            System.out.println("Попытка создать заказ с пустым ID:");
            deliveryService.createDelivery("   ", pkg, customer);
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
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
        System.out.println("Посылка      : " + delivery.getPkg().getDescription()
                + " (" + delivery.getPkg().getWeightKg() + " кг)");
        System.out.println("Получатель   : " + delivery.getCustomer().getName()
                + " (" + delivery.getCustomer().getAddress() + ")");
        System.out.println("Курьер       : " + (delivery.getCourier()
                != null ? delivery.getCourier().getName() : "Не назначен"));
        System.out.println("Текущий статус: " + delivery.getStatus());
    }
}
 */
public class Main {
    public static void main(String[] args) throws Exception {
        // Запускаем сервер метрик на порту 8081
        startMetricsServer(8081);

        DeliveryRepo repo = new InMemoryDeliveryRepo();
        DeliveryService deliveryService = new DeliveryService(repo);

        model.Package pkg = new model.Package("P-101", "Игровой ноутбук", 2.5);
        Customer customer = new Customer("C-202", "Иван Иванов", "г. Минск, ул. Свердлова, д. 13a");
        Courier courier = new Courier("CR-303", "Дмитрий");

        System.out.println("Приложение запущенно! Ожидание запросов от Prometheus...");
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