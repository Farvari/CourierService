package org.example;

import config.ApplicationConfig;
import model.Courier;
import model.Customer;
import model.Delivery;
import model.DeliveryStatus;
import repo.DeliveryRepo;
import repo.InMemoryDeliveryRepo;
import service.DeliveryService;

/**
 * Демонстрационный сценарий для развернутого JAR (ЛР №8, вариант 10 - служба доставки).
 * Завершается самостоятельно: код 0 - сценарий выполнен и поведение соответствует конфигурации,
 * код 1 - конфигурация некорректна или поведение не соответствует ожидаемому (этап Run and Verify упадет).
 */
public class DeployDemo {
    public static void main(String[] args) {
        try {
            runScenario();
        } catch (IllegalStateException e) {
            System.out.println("Config error: " + e.getMessage());
            System.exit(1);
        }
    }

    private static void runScenario() {
        ApplicationConfig config = ApplicationConfig.load();
        System.out.println("ENV: " + config.getEnvironment()
                + " ORDER LIMIT: " + config.getMaxOrdersPerCourier()
                + " BASE COST: " + config.getBaseDeliveryCost());

        DeliveryRepo repo = new InMemoryDeliveryRepo();
        DeliveryService service = new DeliveryService(repo, config);

        model.Package pkg = new model.Package("P-101", "Ноутбук", 2.5);
        Customer customer = new Customer("C-202", "Иван Иванов", "г. Минск, ул. Свердлова, 13a");
        Courier courier = new Courier("CR-303", "Дмитрий");
        Courier secondCourier = new Courier("CR-404", "Анна");

        Delivery first = service.createDelivery("DEL-001", pkg, customer);
        double cost = service.calculateDeliveryCost(first.getId());
        System.out.println("Delivery cost for DEL-001: " + cost
                + " (base cost " + config.getBaseDeliveryCost() + " + weight " + pkg.getWeightKg() + " kg)");

        int limit = config.getMaxOrdersPerCourier();
        for (int i = 1; i <= limit; i++) {
            String id = "DEL-10" + i;
            service.createDelivery(id, pkg, customer);
            service.assignCourier(id, courier);
            System.out.println("Order " + id + " assigned to courier " + courier.getName()
                    + " (" + i + " of " + limit + ")");
        }

        // 3. Следующий заказ сверх лимита должен быть отклонен
        String overId = "DEL-OVER";
        service.createDelivery(overId, pkg, customer);
        boolean rejected = false;
        try {
            service.assignCourier(overId, courier);
        } catch (IllegalStateException e) {
            rejected = true;
            System.out.println("REJECTED: " + e.getMessage());
        }
        if (!rejected) {
            System.out.println("FAIL: order limiter is not working");
            System.exit(1);
        }

        // 4. Переназначаем заказ второму курьеру - его лимит еще не исчерпан
        service.assignCourier(overId, secondCourier);
        System.out.println("Order " + overId + " reassigned to courier " + secondCourier.getName());

        // 5. Освобождаем заказ и проверяем смену статуса (завершение/отмена)
        service.changeStatus("DEL-10" + limit, DeliveryStatus.CANCELLED);
        System.out.println("Order DEL-10" + limit + " canceled");
    }
}
