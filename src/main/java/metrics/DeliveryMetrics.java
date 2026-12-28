package metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.prometheusmetrics.PrometheusConfig;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;

/**
 * Метрики приложения (Micrometer + Prometheus Registry).
 * Application -> Micrometer -> Prometheus Registry -> /metrics -> Prometheus
 */
public final class DeliveryMetrics {

    private static final DeliveryMetrics INSTANCE = new DeliveryMetrics();

    private final PrometheusMeterRegistry registry;
    private final Counter operationsSuccess;
    private final Counter operationsError;
    private final Counter notificationErrors;
    private final Counter configurationErrors;
    private final Counter applicationErrors;

    // Индивидуальная метрика (вариант 10, служба доставки):
    // количество успешно созданных доставок
    private final Counter deliveriesCreated;

    private DeliveryMetrics() {
        registry = new PrometheusMeterRegistry(new PrometheusConfig() {
            @Override
            public String get(final String key) {
                return null;
            }
        });

        operationsSuccess = Counter.builder("application.operations")
                .tag("result", "success")
                .description("Количество успешно выполненных операций")
                .register(registry);
        operationsError = Counter.builder("application.operations")
                .tag("result", "error")
                .description("Количество операций, завершившихся ошибкой")
                .register(registry);
        notificationErrors = Counter.builder("application.errors")
                .tag("reason", "notification")
                .description("Количество ошибок уведомлений")
                .register(registry);
        configurationErrors = Counter.builder("application.errors")
                .tag("reason", "configuration")
                .description("Количество ошибок конфигурации")
                .register(registry);
        applicationErrors = Counter.builder("application.errors")
                .tag("reason", "operation")
                .description("Общее количество ошибок приложения")
                .register(registry);
        // суффикс "created" зарезервирован в Prometheus, поэтому "creation"
        deliveriesCreated = Counter.builder("delivery.creation.total")
                .description("Количество успешно созданных доставок")
                .register(registry);
    }

    public static DeliveryMetrics getInstance() {
        return INSTANCE;
    }

    public void incrementOperations() {
        // Kept for backward-compatible calls. Operation outcomes are counted below.
    }

    public void incrementSuccess() {
        operationsSuccess.increment();
    }

    public void incrementError() {
        operationsError.increment();
        applicationErrors.increment();
    }

    public void incrementNotificationError() {
        notificationErrors.increment();
    }

    public void incrementConfigurationError() {
        configurationErrors.increment();
    }

    public void incrementDeliveriesCreated() {
        deliveriesCreated.increment();
    }

    public double getOperationsTotalCount() {
        return operationsSuccess.count() + operationsError.count();
    }

    public double getOperationsSuccessCount() {
        return operationsSuccess.count();
    }

    public double getOperationsErrorCount() {
        return operationsError.count();
    }

    public double getDeliveriesCreatedCount() {
        return deliveriesCreated.count();
    }

    public String scrape() {
        return registry.scrape();
    }
}
