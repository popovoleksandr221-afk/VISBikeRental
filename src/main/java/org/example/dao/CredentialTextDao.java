package org.example.dao;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.nio.file.attribute.PosixFilePermission;

public class CredentialTextDao {

    private static final int ITERATIONS = 210_000;
    private final Path path;
    private final String adminToken;

    public CredentialTextDao(Path path, String adminToken) {
        this.path = path;
        this.adminToken = adminToken;
    }

    public boolean hasCredentials() {
        return !read().isEmpty();
    }

    public boolean verify(int userId, char[] password) {
        String stored = read().get(userId);
        if (stored == null) {
            return false;
        }
        String[] parts = stored.split(":", -1);
        if (parts.length != 2) {
            throw new IllegalStateException("Poškozený soubor s přihlašovacími údaji.");
        }
        try {
            byte[] salt = Base64.getDecoder().decode(parts[0]);
            byte[] expected = Base64.getDecoder().decode(parts[1]);
            return MessageDigest.isEqual(expected, derive(password, salt));
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Poškozený soubor s přihlašovacími údaji.", e);
        }
    }

    public void setPassword(int userId, char[] password, char[] suppliedToken) {
        if (userId <= 0 || password.length < 8) {
            throw new IllegalArgumentException("Heslo musí mít alespoň 8 znaků.");
        }
        checkAdminToken(suppliedToken);
        Map<Integer, String> entries = read();
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        entries.put(userId, Base64.getEncoder().encodeToString(salt) + ":"
                + Base64.getEncoder().encodeToString(derive(password, salt)));
        write(entries);
    }

    public void checkAdminToken(char[] suppliedToken) {
        if (!MessageDigest.isEqual(adminToken.getBytes(StandardCharsets.UTF_8),
                new String(suppliedToken).getBytes(StandardCharsets.UTF_8))) {
            throw new IllegalArgumentException("Neplatný správcovský klíč.");
        }
    }

    private static byte[] derive(char[] password, byte[] salt) {
        PBEKeySpec spec = new PBEKeySpec(password, salt, ITERATIONS, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
        } catch (Exception e) {
            throw new IllegalStateException("Nelze zpracovat heslo.", e);
        } finally {
            spec.clearPassword();
        }
    }

    private Map<Integer, String> read() {
        Map<Integer, String> entries = new LinkedHashMap<>();
        if (!Files.exists(path)) {
            return entries;
        }
        try {
            for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                String[] parts = line.split("\\t", -1);
                if (parts.length != 2) {
                    throw new IllegalStateException("Poškozený soubor s přihlašovacími údaji.");
                }
                int id = Integer.parseInt(parts[0]);
                if (entries.putIfAbsent(id, parts[1]) != null) {
                    throw new IllegalStateException("Duplicitní uživatel v souboru hesel.");
                }
            }
            return entries;
        } catch (IOException | NumberFormatException e) {
            throw new IllegalStateException("Nelze číst soubor s přihlašovacími údaji.", e);
        }
    }

    private void write(Map<Integer, String> entries) {
        Path parent = path.toAbsolutePath().getParent();
        try {
            Files.createDirectories(parent);
            Path temporary = Files.createTempFile(parent, "credentials-", ".tmp");
            try {
                try {
                    Files.setPosixFilePermissions(temporary, Set.of(
                            PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE));
                } catch (UnsupportedOperationException ignored) {
                    // The file system does not support POSIX permissions.
                }
                List<String> lines = new ArrayList<>();
                lines.add("# userId<TAB>salt:passwordHash (PBKDF2-HMAC-SHA256)");
                entries.forEach((id, value) -> lines.add(id + "\t" + value));
                Files.write(temporary, lines, StandardCharsets.UTF_8);
                try {
                    Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE,
                            StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Nelze uložit soubor s přihlašovacími údaji.", e);
        }
    }
}
