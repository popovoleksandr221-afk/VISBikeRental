package org.example.connection;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public record AppConfig(String dbUrl, String dbUser, String dbPassword,
                        Path credentialsPath, String adminToken) {

    public static AppConfig load() {
        Path configPath = Path.of(System.getProperty("app.config", "app.properties"))
                .toAbsolutePath().normalize();
        Properties values = new Properties();
        try (InputStream input = Files.newInputStream(configPath)) {
            values.load(input);
        } catch (IOException e) {
            throw new IllegalStateException("Nelze načíst konfigurační soubor: " + configPath, e);
        }
        Path credentialsPath = Path.of(required(values, "text.credentials.path"));
        if (!credentialsPath.isAbsolute()) {
            credentialsPath = configPath.getParent().resolve(credentialsPath);
        }
        String adminToken = required(values, "auth.admin.token");
        if (adminToken.length() < 24 || adminToken.equals("CHOOSE_A_LONG_RANDOM_SECRET")) {
            throw new IllegalStateException("Správcovský klíč v konfiguraci musí mít alespoň 24 znaků.");
        }
        return new AppConfig(required(values, "db.url"), required(values, "db.user"),
                required(values, "db.password"), credentialsPath.normalize(), adminToken);
    }

    private static String required(Properties values, String key) {
        String value = values.getProperty(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("V konfiguraci chybí hodnota: " + key);
        }
        return value.trim();
    }
}
