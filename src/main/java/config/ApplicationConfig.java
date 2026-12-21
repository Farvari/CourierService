package config;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Загрузка и проверка конфигурации приложения (ЛР №7).
 *
 * Приоритет источника пути к файлу:
 * 1) системное свойство  -Dapp.config=config/dev.properties
 * 2) переменная окружения APP_CONFIG
 *
 * Обязательные параметры:
 *   app.environment          - допустимые значения: dev, test
 *   max.orders.per.courier   - целое число, строго больше 0
 *   delivery.base.cost       - число, строго больше 0
 *
 * Секрет (фиктивный тестовый токен) передаётся через переменную
 * окружения APP_SECRET_TOKEN (в Jenkins - через Credentials),
 * в файлы конфигурации и в код он НЕ записывается.
 */
public class ApplicationConfig {
    private static final Logger logger = LoggerFactory.getLogger(ApplicationConfig.class);

    private final String environment;
    private final String appName;
    private final int maxOrdersPerCourier;
    private final double baseDeliveryCost;
    private final String secretToken;

    private ApplicationConfig(String environment, String appName,
                              int maxOrdersPerCourier, double baseDeliveryCost,
                              String secretToken) {
        this.environment = environment;
        this.appName = appName;
        this.maxOrdersPerCourier = maxOrdersPerCourier;
        this.baseDeliveryCost = baseDeliveryCost;
        this.secretToken = secretToken;
    }

    /** Загружает конфигурацию: путь берется из -Dapp.config, иначе из APP_CONFIG. */
    public static ApplicationConfig load() {
        String path = System.getProperty("app.config");
        String source = "системное свойство app.config";
        if (path == null || path.isBlank()) {
            path = System.getenv("APP_CONFIG");
            source = "переменная окружения APP_CONFIG";
        }
        if (path == null || path.isBlank()) {
            throw new IllegalStateException(
                    "Путь к конфигурации не задан. Укажите -Dapp.config=config/dev.properties "
                            + "или переменную окружения APP_CONFIG");
        }
        logger.info("Loading configuration from {} ({})", path, source);
        return loadFrom(path);
    }

    /** Загружает конфигурацию из указанного файла (используется и в тестах). */
    public static ApplicationConfig loadFrom(String path) {
        Path file = Path.of(path);
        if (!Files.exists(file)) {
            logger.error("Configuration file not found: {}", path);
            throw new IllegalStateException("Файл конфигурации не найден: " + path);
        }

        Properties props = new Properties();
        try (InputStream in = new FileInputStream(file.toFile())) {
            props.load(in);
        } catch (IOException e) {
            logger.error("Failed to read configuration file: {}", path);
            throw new IllegalStateException("Не удалось прочитать файл конфигурации: " + path, e);
        }

        String environment = require(props, "app.environment", path);
        String maxOrdersRaw = require(props, "max.orders.per.courier", path);
        String baseCostRaw = require(props, "delivery.base.cost", path);
        String appName = props.getProperty("app.name", "DeliveryService");

        if (!"dev".equals(environment) && !"test".equals(environment)) {
            logger.error("Unsupported environment: {}", environment);
            throw new IllegalStateException(
                    "Неподдерживаемое окружение: " + environment + " (допустимо: dev, test)");
        }

        int maxOrders;
        try {
            maxOrders = Integer.parseInt(maxOrdersRaw.trim());
        } catch (NumberFormatException e) {
            logger.error("max.orders.per.courier is not a number: {}", maxOrdersRaw);
            throw new IllegalStateException(
                    "Параметр max.orders.per.courier должен быть целым числом, получено: " + maxOrdersRaw);
        }
        if (maxOrders <= 0) {
            logger.error("max.orders.per.courier must be positive, got: {}", maxOrders);
            throw new IllegalStateException(
                    "Параметр max.orders.per.courier должен быть больше 0, получено: " + maxOrders);
        }

        double baseCost;
        try {
            baseCost = Double.parseDouble(baseCostRaw.trim());
        } catch (NumberFormatException e) {
            logger.error("delivery.base.cost is not a number: {}", baseCostRaw);
            throw new IllegalStateException(
                    "Параметр delivery.base.cost должен быть числом, получено: " + baseCostRaw);
        }
        if (baseCost <= 0) {
            logger.error("delivery.base.cost must be positive, got: {}", baseCost);
            throw new IllegalStateException(
                    "Параметр delivery.base.cost должен быть больше 0, получено: " + baseCost);
        }

        String secretToken = System.getenv("APP_SECRET_TOKEN");
        if (secretToken == null || secretToken.isBlank()) {
            logger.info("Secret token is not provided (APP_SECRET_TOKEN is not set)");
        } else {
            logger.info("Secret token is provided (value is not logged)");
        }

        ApplicationConfig config =
                new ApplicationConfig(environment, appName, maxOrders, baseCost, secretToken);
        logger.info("Configuration loaded successfully: environment={}, maxOrdersPerCourier={}, baseDeliveryCost={}",
                environment, maxOrders, baseCost);
        return config;
    }

    private static String require(Properties props, String key, String path) {
        String value = props.getProperty(key);
        if (value == null || value.isBlank()) {
            logger.error("Required configuration parameter is missing: {}", key);
            throw new IllegalStateException(
                    "Отсутствует обязательный параметр " + key + " в файле " + path);
        }
        return value;
    }

    public String getEnvironment() {
        return environment;
    }

    public String getAppName() {
        return appName;
    }

    public int getMaxOrdersPerCourier() {
        return maxOrdersPerCourier;
    }

    public double getBaseDeliveryCost() {
        return baseDeliveryCost;
    }

    /** Фиктивный тестовый секрет из переменной окружения (значение никогда не логируется). */
    public String getSecretToken() {
        return secretToken;
    }

    /** Точка входа для проверки конфигурации из Jenkins (этап Configuration Check). */
    public static void main(String[] args) {
        ApplicationConfig config = load();
        System.out.println("Configuration check passed: environment=" + config.getEnvironment()
                + ", maxOrdersPerCourier=" + config.getMaxOrdersPerCourier()
                + ", baseDeliveryCost=" + config.getBaseDeliveryCost());
        System.out.println("Secret provided: " + (config.getSecretToken() != null ? "yes" : "no"));
    }
}
