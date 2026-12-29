import config.ApplicationConfig;
import model.Courier;
import model.Customer;
import model.Delivery;
import model.DeliveryStatus;
import model.Package;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import repo.InMemoryDeliveryRepo;
import service.DeliveryService;
import service.FailingNotificationService;
import service.NotificationService;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class DeliveryTestingTest {
    private InMemoryDeliveryRepo repo;
    private DeliveryService deliveryService;

    @BeforeEach
    void setUp() {
        repo = new InMemoryDeliveryRepo();
        deliveryService = new DeliveryService(repo);
    }

    @Test
    void rejectAssignmentToNullCourierWithoutChangingState() {
        Package pkg = new Package("P-null", "Package", 1.0);
        Customer customer = new Customer("C-null", "Customer", "Address");
        Delivery delivery = deliveryService.createDelivery("D-null-courier", pkg, customer);
        // argument на state поменять
        assertThrows(IllegalArgumentException.class,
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
