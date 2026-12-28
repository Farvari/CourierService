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

}