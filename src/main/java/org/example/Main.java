package org.example;

import org.example.connection.AppConfig;
import org.example.connection.SQLConnection;
import org.example.factory.DataConnectionFactory;
import org.example.dao.CredentialTextDao;
import org.example.models.Booking;
import org.example.models.BookingItem;
import org.example.models.Equipment;
import org.example.models.User;
import org.example.service.IBookingService;
import org.example.service.CartService;
import org.example.service.impl.BookingService;

import java.math.BigDecimal;
import java.io.Console;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Scanner;

public class Main {

    public static void main(String[] args) {
        try {
            AppConfig config = AppConfig.load();
            try (SQLConnection connection = DataConnectionFactory.createSql(config)) {
                CredentialTextDao credentials = DataConnectionFactory.createText(config)
                        .createCredentialDao();
                Scanner scanner = new Scanner(System.in);
                if (args.length == 1 && args[0].equals("--set-password")) {
                    setPassword(scanner, connection, credentials);
                    return;
                }
                if (args.length != 0) {
                    System.out.println("Použití: Main [--set-password]");
                    return;
                }
                User user = authenticationMenu(scanner, connection, credentials);
                if (user != null) {
                    IBookingService bookingService = new BookingService(connection.createBookingDao(), user);
                    if ("ADMIN".equalsIgnoreCase(user.getRole())) {
                        runAdminTerminal(connection, bookingService, scanner);
                    } else if ("USER".equalsIgnoreCase(user.getRole())) {
                        runUserTerminal(connection, bookingService, user, scanner);
                    } else {
                        System.out.println("Neznámá role uživatele. Přístup odepřen.");
                    }
                }
            }
        } catch (SQLException e) {
            System.err.println("Aplikaci nelze spustit: " + errorMessage(e));
        } catch (RuntimeException e) {
            System.err.println("Aplikaci nelze spustit: " + errorMessage(e));
        }
    }

    private static User authenticationMenu(Scanner scanner, SQLConnection connection,
                                            CredentialTextDao credentials) {
        if (!credentials.hasCredentials()) {
            System.out.println("První spuštění: nejprve nastavte heslo pro existujícího uživatele.");
            System.out.println("Správcovský klíč najdete v souboru app.properties za auth.admin.token.");
            setPassword(scanner, connection, credentials);
            if (!credentials.hasCredentials()) {
                return null;
            }
        }
        while (true) {
            System.out.println("\n1 — Přihlásit se");
            System.out.println("2 — Nastavit nebo změnit heslo");
            System.out.println("0 — Konec");
            String choice = prompt(scanner, "Vyberte akci: ");
            if (choice == null || choice.equals("0")) {
                return null;
            }
            if (choice.equals("1")) {
                User user = login(scanner, connection, credentials);
                if (user != null) {
                    return user;
                }
            } else if (choice.equals("2")) {
                System.out.println("Správcovský klíč najdete v souboru app.properties za auth.admin.token.");
                setPassword(scanner, connection, credentials);
            } else {
                System.out.println("Neplatná volba.");
            }
        }
    }

    private static User login(Scanner scanner, SQLConnection connection,
                              CredentialTextDao credentials) {
        for (int attempt = 0; attempt < 3; attempt++) {
            String email = prompt(scanner, "E-mail: ");
            if (email == null) {
                return null;
            }
            char[] password = readPassword(scanner, "Heslo: ");
            if (password == null) {
                return null;
            }
            try {
                User user = connection.createUserDao().getAll().stream()
                        .filter(item -> item.getEmail() != null
                                && item.getEmail().equalsIgnoreCase(email))
                        .findFirst().orElse(null);
                if (user != null && credentials.verify(user.getId(), password)) {
                    System.out.println("Přihlášen uživatel: " + user.getName());
                    return user;
                }
            } finally {
                Arrays.fill(password, '\0');
            }
            System.out.println("Nesprávný e-mail nebo heslo.");
        }
        System.out.println("Přihlášení se nezdařilo. Heslo můžete nastavit volbou 2 v úvodní nabídce.");
        return null;
    }

    private static void setPassword(Scanner scanner, SQLConnection connection,
                                    CredentialTextDao credentials) {
        char[] adminToken = readPassword(scanner, "Správcovský klíč z app.properties: ");
        if (adminToken == null) {
            return;
        }
        try {
            credentials.checkAdminToken(adminToken);
            List<User> users = connection.createUserDao().getAll();
            if (users.stream().noneMatch(item -> item.getEmail() != null
                    && !item.getEmail().isBlank())) {
                System.out.println("V MySQL není žádný uživatel s e-mailem.");
                return;
            }
            System.out.println("\nDostupné účty v MySQL:");
            for (User item : users) {
                if (item.getEmail() != null && !item.getEmail().isBlank()) {
                    System.out.println("- " + item.getName() + " <" + item.getEmail() + ">");
                }
            }
            String email = prompt(scanner, "E-mail existujícího uživatele: ");
            if (email == null) {
                return;
            }
            User user = users.stream()
                    .filter(item -> item.getEmail() != null
                            && item.getEmail().equalsIgnoreCase(email))
                    .findFirst().orElse(null);
            if (user == null) {
                System.out.println("Uživatel s tímto e-mailem nebyl nalezen.");
                return;
            }
            char[] password = readPassword(scanner, "Nové heslo (alespoň 8 znaků): ");
            if (password == null) {
                return;
            }
            try {
                char[] confirmation = readPassword(scanner, "Zopakujte nové heslo: ");
                if (confirmation == null) {
                    return;
                }
                try {
                    if (!Arrays.equals(password, confirmation)) {
                        System.out.println("Hesla se neshodují.");
                        return;
                    }
                    credentials.setPassword(user.getId(), password, adminToken);
                    System.out.println("Heslo bylo nastaveno.");
                } finally {
                    Arrays.fill(confirmation, '\0');
                }
            } finally {
                Arrays.fill(password, '\0');
            }
        } finally {
            Arrays.fill(adminToken, '\0');
        }
    }

    private static char[] readPassword(Scanner scanner, String label) {
        Console console = System.console();
        if (console != null) {
            return console.readPassword("%s", label);
        }
        String value = prompt(scanner, label);
        return value == null ? null : value.toCharArray();
    }

    private static void runAdminTerminal(SQLConnection connection, IBookingService bookingService,
                                         Scanner scanner) {
        System.out.println("Administrace půjčovny kol.");
        while (true) {
            System.out.println("\n1 — Zobrazit všechny rezervace");
            System.out.println("2 — Nabídka vybavení");
            System.out.println("3 — Potvrdit rezervaci");
            System.out.println("0 — Konec");
            String choice = prompt(scanner, "Vyberte akci: ");
            if (choice == null || choice.equals("0")) {
                System.out.println("Na shledanou!");
                return;
            }
            try {
                connection.clearIdentityMap();
                switch (choice) {
                    case "1" -> printBookings("Všechny rezervace",
                            bookingService.getVisibleBookings());
                    case "2" -> showEquipment(connection);
                    case "3" -> confirmBooking(scanner, bookingService);
                    default -> System.out.println("Neplatná volba.");
                }
            } catch (RuntimeException e) {
                System.out.println("Operaci se nepodařilo dokončit: " + errorMessage(e));
            }
        }
    }

    private static void confirmBooking(Scanner scanner, IBookingService bookingService) {
        Integer id = readPositiveInt(scanner, "ID rezervace k potvrzení: ");
        if (id == null) {
            return;
        }
        if (bookingService.confirm(id)) {
            System.out.println("Rezervace #" + id + " byla potvrzena.");
        } else if (bookingService.getItemById(id) == null) {
            System.out.println("Rezervace nebyla nalezena.");
        } else {
            System.out.println("Potvrdit lze pouze rezervaci čekající na potvrzení.");
        }
    }

    private static void runUserTerminal(SQLConnection connection, IBookingService bookingService,
                                        User user, Scanner scanner) {
        CartService cart = new CartService();
        System.out.println("Půjčovna kol. Košík se uchovává do ukončení programu.");

        while (true) {
            System.out.println("\n1 — Nabídka vybavení");
            System.out.println("2 — Přidat do košíku");
            System.out.println("3 — Zobrazit košík");
            System.out.println("4 — Odebrat z košíku");
            System.out.println("5 — Odeslat rezervaci ke schválení");
            System.out.println("6 — Moje rezervace");
            System.out.println("7 — Vyprázdnit košík");
            System.out.println("0 — Konec");
            String choice = prompt(scanner, "Vyberte akci: ");
            if (choice == null || choice.equals("0")) {
                System.out.println("Na shledanou!");
                return;
            }

            try {
                connection.clearIdentityMap();
                switch (choice) {
                    case "1" -> showEquipment(connection);
                    case "2" -> addToCart(scanner, connection, cart);
                    case "3" -> printCart(cart.items());
                    case "4" -> removeFromCart(scanner, cart);
                    case "5" -> checkout(scanner, connection, bookingService, user, cart);
                    case "6" -> printBookings("Moje rezervace",
                            bookingService.getVisibleBookings());
                    case "7" -> {
                        cart.clear();
                        System.out.println("Košík byl vyprázdněn.");
                    }
                    default -> System.out.println("Neplatná volba.");
                }
            } catch (RuntimeException e) {
                System.out.println("Operaci se nepodařilo dokončit: " + errorMessage(e));
            }
        }
    }

    private static void showEquipment(SQLConnection connection) {
        List<Equipment> equipment = connection.createEquipmentDao().getAll();
        System.out.println("\n=== Nabídka vybavení ===");
        if (equipment.isEmpty()) {
            System.out.println("Zatím není k dispozici žádné vybavení.");
        }
        for (Equipment item : equipment) {
            System.out.println("#" + item.getId() + " " + item.getName()
                    + " | " + item.getPricePerDay() + " za den"
                    + " | " + (item.isAvailable() ? "dostupné" : "nedostupné"));
        }
    }

    private static void addToCart(Scanner scanner, SQLConnection connection,
                                  CartService cart) {
        showEquipment(connection);
        Integer equipmentId = readPositiveInt(scanner, "ID vybavení: ");
        if (equipmentId == null) {
            return;
        }
        Equipment equipment = connection.createEquipmentDao().getById(equipmentId);
        if (equipment == null || !equipment.isAvailable()) {
            System.out.println("Vybavení nebylo nalezeno nebo není dostupné.");
            return;
        }
        if (equipment.getPricePerDay() == null || equipment.getPricePerDay().signum() < 0) {
            System.out.println("U tohoto vybavení není uvedena platná cena.");
            return;
        }
        Integer quantity = readPositiveInt(scanner, "Počet kusů: ");
        if (quantity == null) {
            return;
        }
        try {
            cart.add(connection, equipmentId, quantity);
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
            return;
        }
        System.out.println("Přidáno do košíku.");
    }

    private static void printCart(List<BookingItem> cart) {
        System.out.println("\n=== Košík ===");
        if (cart.isEmpty()) {
            System.out.println("Košík je prázdný.");
            return;
        }
        BigDecimal perDay = BigDecimal.ZERO;
        for (BookingItem item : cart) {
            BigDecimal linePrice = item.getPricePerDay()
                    .multiply(BigDecimal.valueOf(item.getQuantity()));
            perDay = perDay.add(linePrice);
            System.out.println("#" + item.getEquipmentId() + " " + item.getEquipmentName()
                    + " | počet kusů: " + item.getQuantity()
                    + " | cena/den: " + item.getPricePerDay()
                    + " | za den: " + linePrice);
        }
        System.out.println("Celkem za den: " + perDay);
    }

    private static void removeFromCart(Scanner scanner, CartService cart) {
        printCart(cart.items());
        if (cart.isEmpty()) {
            return;
        }
        Integer equipmentId = readPositiveInt(scanner, "ID vybavení k odebrání: ");
        if (equipmentId == null) {
            return;
        }
        if (cart.remove(equipmentId)) {
            System.out.println("Odebráno z košíku.");
        } else {
            System.out.println("Toto vybavení není v košíku.");
        }
    }

    private static void checkout(Scanner scanner, SQLConnection connection,
                                 IBookingService bookingService, User user,
                                 CartService cart) {
        if (cart.isEmpty()) {
            System.out.println("Nejprve přidejte vybavení do košíku.");
            return;
        }

        LocalDate startDate = readDate(scanner, "Datum začátku (RRRR-MM-DD): ");
        if (startDate == null) {
            return;
        }
        LocalDate endDate = readDate(scanner, "Datum konce (RRRR-MM-DD): ");
        if (endDate == null) {
            return;
        }
        long days = ChronoUnit.DAYS.between(startDate, endDate);
        Booking booking;
        try {
            booking = cart.prepare(connection, user.getId(), startDate, endDate);
        } catch (IllegalArgumentException | IllegalStateException e) {
            System.out.println(e.getMessage());
            return;
        }

        System.out.println("\n=== Odeslání rezervace ke schválení ===");
        System.out.println("Pronájem: " + startDate + " — " + endDate + " (" + days + " dní)");
        printCart(booking.getItems());
        System.out.println("Celková cena za celé období: " + booking.getTotalPrice());
        String confirmation = prompt(scanner, "Uložit rezervaci do databáze? (ano/ne): ");
        if (confirmation == null || !(confirmation.equalsIgnoreCase("ano")
                || confirmation.equalsIgnoreCase("a"))) {
            System.out.println("Rezervace byla zrušena. Obsah košíku zůstal zachován.");
            return;
        }

        List<Booking> before = bookingService.getVisibleBookings();
        printBookings("Rezervace před uložením", before);
        int bookingId = cart.save(connection, bookingService, booking);
        System.out.println("Rezervace #" + bookingId
                + " byla uložena do databáze. Stav: čeká na potvrzení.");
        List<Booking> after = bookingService.getVisibleBookings();
        printBookings("Rezervace po uložení", after);
    }

    private static String prompt(Scanner scanner, String label) {
        System.out.print(label);
        if (!scanner.hasNextLine()) {
            return null;
        }
        return scanner.nextLine().trim();
    }

    private static Integer readPositiveInt(Scanner scanner, String label) {
        String value = prompt(scanner, label);
        if (value == null) {
            return null;
        }
        try {
            int number = Integer.parseInt(value);
            if (number > 0) {
                return number;
            }
        } catch (NumberFormatException ignored) {
            // Zpráva níže platí také pro vstup, který není číslem.
        }
        System.out.println("Zadejte kladné celé číslo.");
        return null;
    }

    private static LocalDate readDate(Scanner scanner, String label) {
        String value = prompt(scanner, label);
        if (value == null) {
            return null;
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            System.out.println("Neplatné datum. Použijte formát RRRR-MM-DD.");
            return null;
        }
    }

    private static String errorMessage(Throwable error) {
        Throwable cause = error;
        String fallback = null;
        while (cause != null) {
            if (cause instanceof SQLException sql && sql.getSQLState() != null
                    && sql.getSQLState().startsWith("08")) {
                return "Nelze se připojit k MySQL. Zkontrolujte server localhost:3306 a nastavení Database.java.";
            }
            if (cause instanceof SQLException sql) {
                return "Chyba databáze (kód SQL " + sql.getSQLState() + ").";
            }
            if (cause instanceof IllegalArgumentException) {
                return cause.getMessage();
            }
            if (cause instanceof IllegalStateException && fallback == null) {
                fallback = cause.getMessage();
            }
            cause = cause.getCause();
        }
        return fallback == null ? "Neočekávaná chyba." : fallback;
    }

    private static String displayStatus(String status) {
        if (status == null) {
            return "neuveden";
        }
        return switch (status.toLowerCase(Locale.ROOT)) {
            case "pending" -> "čeká na potvrzení";
            case "confirmed" -> "potvrzena";
            case "completed" -> "dokončena";
            case "cancelled", "canceled" -> "zrušena";
            case "active" -> "aktivní";
            case "paid" -> "zaplacena";
            default -> status;
        };
    }

    private static void printBookings(String heading, List<Booking> bookings) {
        System.out.println("=== " + heading + " (" + bookings.size() + ") ===");
        if (bookings.isEmpty()) {
            System.out.println("Zatím nejsou žádné rezervace.");
        }
        for (Booking booking : bookings) {
            printBooking(booking);
        }
    }

    private static void printBooking(Booking booking) {
        String user = booking.getUserName() == null
                ? "uživatel #" + booking.getUserId()
                : booking.getUserName();
        if (booking.getUserEmail() != null) {
            user += " <" + booking.getUserEmail() + ">";
        }
        System.out.println("Rezervace #" + booking.getId()
                + " | uživatel #" + booking.getUserId() + ": " + user
                + " | " + booking.getStartDate() + " - " + booking.getEndDate()
                + " | stav: " + displayStatus(booking.getStatus())
                + " | celkem: " + booking.getTotalPrice()
                + " | vytvořeno: " + booking.getCreatedAt());

        for (BookingItem item : booking.getItems()) {
            String equipment = item.getEquipmentName() == null
                    ? "vybavení #" + item.getEquipmentId()
                    : item.getEquipmentName();
            System.out.println("  vybavení #" + item.getEquipmentId() + ": " + equipment
                    + " | počet kusů: " + item.getQuantity()
                    + " | cena/den: " + item.getPricePerDay());
        }
    }
}
