package org.example;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.example.connection.AppConfig;
import org.example.connection.SQLConnection;
import org.example.dao.CredentialTextDao;
import org.example.factory.DataConnectionFactory;
import org.example.models.Booking;
import org.example.models.BookingItem;
import org.example.models.Equipment;
import org.example.models.User;
import org.example.service.CartService;
import org.example.service.impl.BookingService;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Small local web adapter; business rules stay in the existing services. */
public final class WebMain {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final AppConfig config = AppConfig.load();
    private final CredentialTextDao credentials = DataConnectionFactory.createText(config).createCredentialDao();
    private final String template;
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final int port;

    private static final class Session {
        final int userId;
        final CartService cart = new CartService();
        Session(int userId) { this.userId = userId; }
    }

    private WebMain(int port) throws IOException {
        this.port = port;
        template = Files.readString(Path.of("frontend", "index.html"));
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 0) throw new IllegalArgumentException("WebMain nepřijímá argumenty.");
        int port = Integer.getInteger("web.port", 8080);
        if (port < 1 || port > 65535) throw new IllegalArgumentException("Neplatný port.");
        WebMain app = new WebMain(port);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.createContext("/", app::handle);
        server.start();
        System.out.println("Web: http://127.0.0.1:" + port);
    }

    private void handle(HttpExchange exchange) throws IOException {
        try {
            String path = exchange.getRequestURI().getPath();
            if (exchange.getRequestMethod().equals("GET") && path.equals("/")) {
                render(exchange, null);
                return;
            }
            if (!exchange.getRequestMethod().equals("POST")) {
                send(exchange, 404, "Stránka nebyla nalezena.");
                return;
            }
            checkOrigin(exchange);
            Map<String, String> form = form(exchange);
            if (path.equals("/login")) login(exchange, form);
            else if (path.equals("/password")) setPassword(form);
            else if (path.equals("/quote")) {
                quote(exchange, form);
                return;
            }
            else if (path.equals("/logout")) {
                sessions.remove(token(exchange));
                exchange.getResponseHeaders().add("Set-Cookie",
                        "bike_session=; Path=/; HttpOnly; SameSite=Strict; Max-Age=0");
            } else action(exchange, path, form);
            redirect(exchange);
        } catch (IllegalArgumentException | SecurityException e) {
            render(exchange, e.getMessage());
        } catch (SQLException | RuntimeException e) {
            System.err.println("Web request failed: " + e.getClass().getSimpleName());
            render(exchange, "Operaci se nepodařilo dokončit. Zkontrolujte MySQL.");
        } finally {
            exchange.close();
        }
    }

    private void login(HttpExchange exchange, Map<String, String> form) throws SQLException {
        String email = required(form, "email");
        char[] password = required(form, "password").toCharArray();
        try (SQLConnection connection = DataConnectionFactory.createSql(config)) {
            User user = connection.createUserDao().getAll().stream()
                    .filter(u -> u.getEmail() != null && u.getEmail().equalsIgnoreCase(email))
                    .findFirst().orElse(null);
            if (user == null || !credentials.verify(user.getId(), password)
                    || !("USER".equalsIgnoreCase(user.getRole())
                    || "ADMIN".equalsIgnoreCase(user.getRole()))) {
                throw new IllegalArgumentException("Nesprávný e-mail nebo heslo.");
            }
            byte[] random = new byte[32];
            RANDOM.nextBytes(random);
            String token = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
            sessions.put(token, new Session(user.getId()));
            exchange.getResponseHeaders().add("Set-Cookie",
                    "bike_session=" + token + "; Path=/; HttpOnly; SameSite=Strict");
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    private void setPassword(Map<String, String> form) throws SQLException {
        char[] adminToken = required(form, "adminToken").toCharArray();
        char[] password = required(form, "password").toCharArray();
        try {
            synchronized (credentials) {
                credentials.checkAdminToken(adminToken);
                try (SQLConnection connection = DataConnectionFactory.createSql(config)) {
                    String email = required(form, "email");
                    User user = connection.createUserDao().getAll().stream()
                            .filter(u -> u.getEmail() != null && u.getEmail().equalsIgnoreCase(email))
                            .findFirst().orElse(null);
                    if (user == null) throw new IllegalArgumentException("Uživatel nebyl nalezen.");
                    credentials.setPassword(user.getId(), password, adminToken);
                    sessions.entrySet().removeIf(entry -> entry.getValue().userId == user.getId());
                }
            }
        } finally {
            Arrays.fill(adminToken, '\0');
            Arrays.fill(password, '\0');
        }
    }

    private void action(HttpExchange exchange, String path, Map<String, String> form) throws SQLException {
        Session session = sessions.get(token(exchange));
        if (session == null) throw new SecurityException("Nejprve se přihlaste.");
        try (SQLConnection connection = DataConnectionFactory.createSql(config)) {
            User user = connection.createUserDao().getById(session.userId);
            if (user == null) throw new SecurityException("Účet není dostupný.");
            BookingService bookings = new BookingService(connection.createBookingDao(), user);
            if (path.equals("/confirm")) {
                if (!bookings.confirm(positive(form, "id")))
                    throw new IllegalArgumentException("Potvrdit lze jen čekající rezervaci.");
                return;
            }
            if (!"USER".equalsIgnoreCase(user.getRole()))
                throw new SecurityException("Košík je dostupný jen běžnému uživateli.");
            switch (path) {
                case "/cart/add" -> session.cart.add(connection, positive(form, "id"), positive(form, "quantity"));
                case "/cart/remove" -> session.cart.remove(positive(form, "id"));
                case "/cart/clear" -> session.cart.clear();
                case "/checkout" -> {
                    Booking booking = session.cart.prepare(connection, user.getId(),
                            date(form, "start"), date(form, "end"));
                    BigDecimal quoted;
                    try { quoted = new BigDecimal(required(form, "total")); }
                    catch (NumberFormatException e) { throw new IllegalArgumentException("Neplatná cena."); }
                    if (booking.getTotalPrice().compareTo(quoted) != 0)
                        throw new IllegalArgumentException("Cena se změnila. Zkontrolujte košík znovu.");
                    session.cart.save(connection, bookings, booking);
                }
                default -> throw new IllegalArgumentException("Neznámá akce.");
            }
        }
    }

    private void quote(HttpExchange exchange, Map<String, String> form) throws IOException, SQLException {
        Session session = sessions.get(token(exchange));
        if (session == null) throw new SecurityException("Nejprve se přihlaste.");
        try (SQLConnection connection = DataConnectionFactory.createSql(config)) {
            User user = connection.createUserDao().getById(session.userId);
            if (user == null || !"USER".equalsIgnoreCase(user.getRole()))
                throw new SecurityException("Rezervaci může vytvořit jen běžný uživatel.");
            LocalDate start = date(form, "start"), end = date(form, "end");
            Booking booking = session.cart.prepare(connection, user.getId(), start, end);
            String confirm = "<section><h2>Potvrzení rezervace</h2><p>" + start + " – " + end
                    + " | Celkem: " + h(booking.getTotalPrice())
                    + "</p><form method=post action=/checkout>"
                    + "<input type=hidden name=start value=" + start + ">"
                    + "<input type=hidden name=end value=" + end + ">"
                    + "<input type=hidden name=total value=" + h(booking.getTotalPrice()) + ">"
                    + "<button>Potvrdit a uložit</button></form></section>";
            send(exchange, 200, template.replace("{{CONTENT}}", confirm + home(connection, user, session)));
        }
    }

    private void render(HttpExchange exchange, String message) throws IOException {
        String content;
        Session session = sessions.get(token(exchange));
        try (SQLConnection connection = session == null ? null : DataConnectionFactory.createSql(config)) {
            User user = session == null ? null : connection.createUserDao().getById(session.userId);
            content = user == null ? guest() : home(connection, user, session);
        } catch (SQLException | RuntimeException e) {
            content = guest();
            message = "Nelze načíst údaje z MySQL.";
        }
        if (message != null) content = "<p class=message>" + h(message) + "</p>" + content;
        send(exchange, 200, template.replace("{{CONTENT}}", content));
    }

    private static String guest() {
        return "<section><h2>Přihlášení</h2><form method=post action=/login>"
                + "<input name=email type=email placeholder=E-mail required>"
                + "<input name=password type=password placeholder=Heslo required>"
                + "<button>Přihlásit se</button></form></section>"
                + "<section><h2>Nastavit heslo</h2><p class=muted>Pro existující účet a se správcovským klíčem.</p>"
                + "<form method=post action=/password><input name=email type=email placeholder=E-mail required>"
                + "<input name=password type=password minlength=8 placeholder='Nové heslo' required>"
                + "<input name=adminToken type=password placeholder='Správcovský klíč' required>"
                + "<button>Uložit heslo</button></form></section>";
    }

    private static String home(SQLConnection connection, User user, Session session) {
        boolean admin = "ADMIN".equalsIgnoreCase(user.getRole());
        List<Booking> bookings = new BookingService(connection.createBookingDao(), user).getVisibleBookings();
        StringBuilder out = new StringBuilder("<p>Přihlášen: ").append(h(user.getName()))
                .append(" (" + h(user.getRole()) + ") <form method=post action=/logout>"
                        + "<button>Odhlásit se</button></form></p>");
        if (admin) {
            out.append("<section><h2>Rezervace ke schválení</h2>");
            int pending = 0;
            for (Booking booking : bookings) if ("pending".equalsIgnoreCase(booking.getStatus())) {
                pending++;
                out.append("<div>#").append(booking.getId()).append(" — ")
                        .append(h(booking.getUserName() == null
                                ? "Uživatel #" + booking.getUserId() : booking.getUserName())).append(" — ")
                        .append(h(booking.getStartDate())).append(" až ").append(h(booking.getEndDate()))
                        .append(" — ").append(h(booking.getTotalPrice()))
                        .append(" <form method=post action=/confirm><input type=hidden name=id value=")
                        .append(booking.getId()).append("><button>Potvrdit v databázi</button></form></div>");
            }
            if (pending == 0) out.append("<p class=muted>Žádné rezervace nečekají na potvrzení.</p>");
            out.append("</section>");
        }
        out.append("<section><h2>Vybavení</h2><table><tr><th>Název</th><th>Cena/den</th><th>Stav</th><th></th></tr>");
        for (Equipment item : connection.createEquipmentDao().getAll()) {
            out.append("<tr><td>").append(h(item.getName())).append("</td><td>")
                    .append(h(item.getPricePerDay())).append("</td><td>")
                    .append(item.isAvailable() ? "Dostupné" : "Nedostupné").append("</td><td>");
            if (!admin && item.isAvailable()) out.append("<form method=post action=/cart/add>"
                    + "<input type=hidden name=id value=").append(item.getId())
                    .append("><input type=number name=quantity min=1 value=1 required>"
                            + "<button>Přidat</button></form>");
            out.append("</td></tr>");
        }
        out.append("</table></section>");
        if (!admin) {
            out.append("<section><h2>Košík</h2><table><tr><th>Vybavení</th><th>Počet</th><th>Cena/den</th><th></th></tr>");
            for (BookingItem item : session.cart.items()) out.append("<tr><td>")
                    .append(h(item.getEquipmentName())).append("</td><td>")
                    .append(item.getQuantity()).append("</td><td>")
                    .append(h(item.getPricePerDay())).append("</td><td>")
                    .append("<form method=post action=/cart/remove><input type=hidden name=id value=")
                    .append(item.getEquipmentId()).append("><button>Odebrat</button></form></td></tr>");
            out.append("</table><p>Celkem za den: ").append(h(session.cart.dailyTotal()))
                    .append("</p><form method=post action=/cart/clear><button>Vyprázdnit</button></form>")
                    .append("<form method=post action=/quote>Od <input type=date name=start min=")
                    .append(LocalDate.now()).append(" required> do <input type=date name=end required>")
                    .append("<button>Spočítat cenu</button></form></section>");
        }
        out.append("<section><h2>").append(admin ? "Všechny rezervace" : "Moje rezervace")
                .append("</h2><table><tr><th>ID</th><th>Termín</th><th>Stav</th><th>Celkem</th></tr>");
        for (Booking booking : bookings) {
            String status = booking.getStatus() == null ? "" : booking.getStatus().toLowerCase(Locale.ROOT);
            String color = switch (status) {
                case "confirmed", "completed" -> "ok";
                case "cancelled", "canceled" -> "bad";
                case "pending" -> "wait";
                default -> "";
            };
            out.append("<tr><td>#").append(booking.getId()).append("</td><td>")
                    .append(h(booking.getStartDate())).append(" – ").append(h(booking.getEndDate()))
                    .append("</td><td><span class=").append(color).append(">").append(h(status)).append("</span>")
                    .append("</td><td>").append(h(booking.getTotalPrice()))
                    .append("</td></tr><tr><td colspan=4 class=muted>");
            if (admin) out.append(h(booking.getUserName())).append(": ");
            for (BookingItem item : booking.getItems()) out.append(h(item.getEquipmentName()))
                    .append(" × ").append(item.getQuantity()).append("; ");
            out.append("</td></tr>");
        }
        return out.append("</table></section>").toString();
    }

    private void checkOrigin(HttpExchange exchange) {
        String origin = exchange.getRequestHeaders().getFirst("Origin");
        if (origin != null && !origin.equals("http://127.0.0.1:" + port)
                && !origin.equals("http://localhost:" + port))
            throw new SecurityException("Nepovolený požadavek.");
    }

    private static Map<String, String> form(HttpExchange exchange) throws IOException {
        byte[] bytes = exchange.getRequestBody().readNBytes(16_385);
        if (bytes.length > 16_384) throw new IllegalArgumentException("Příliš dlouhý formulář.");
        Map<String, String> values = new java.util.HashMap<>();
        for (String field : new String(bytes, StandardCharsets.UTF_8).split("&")) {
            String[] pair = field.split("=", 2);
            if (pair.length == 2) values.put(URLDecoder.decode(pair[0], StandardCharsets.UTF_8),
                    URLDecoder.decode(pair[1], StandardCharsets.UTF_8));
        }
        return values;
    }

    private static String required(Map<String, String> form, String key) {
        String value = form.get(key);
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Vyplňte všechna pole.");
        return value.trim();
    }

    private static int positive(Map<String, String> form, String key) {
        try {
            int value = Integer.parseInt(required(form, key));
            if (value > 0) return value;
        } catch (NumberFormatException ignored) { }
        throw new IllegalArgumentException("Zadejte kladné celé číslo.");
    }

    private static LocalDate date(Map<String, String> form, String key) {
        try { return LocalDate.parse(required(form, key)); }
        catch (DateTimeParseException e) { throw new IllegalArgumentException("Neplatné datum."); }
    }

    private static String token(HttpExchange exchange) {
        String cookie = exchange.getRequestHeaders().getFirst("Cookie");
        if (cookie != null) for (String part : cookie.split(";")) {
            String value = part.trim();
            if (value.startsWith("bike_session=")) return value.substring(13);
        }
        return "";
    }

    private static String h(Object value) {
        return (value == null ? "" : value.toString()).replace("&", "&amp;")
                .replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static void redirect(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().set("Location", "/");
        exchange.sendResponseHeaders(303, -1);
    }

    private static void send(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
    }
}
