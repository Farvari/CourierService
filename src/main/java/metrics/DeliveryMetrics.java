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
    private final Counter operationsTotal;
    private final Counter operationsSuccess;
    private final Counter operationsError;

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

        operationsTotal = Counter.builder("application.operations")
                .description("Общее количество операций приложения")
                .register(registry);
        operationsSuccess = Counter.builder("application.operations.success")
                .description("Количество успешно выполненных операций")
                .register(registry);
        operationsError = Counter.builder("application.operations.error")
                .description("Количество операций, завершившихся ошибкой")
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
        operationsTotal.increment();
    }

    public void incrementSuccess() {
        operationsSuccess.increment();
    }

    public void incrementError() {
        operationsError.increment();
    }

    public void incrementDeliveriesCreated() {
        deliveriesCreated.increment();
    }

    public double getOperationsTotalCount() {
        return operationsTotal.count();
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
