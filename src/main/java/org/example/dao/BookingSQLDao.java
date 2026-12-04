package org.example.dao;

import org.example.connection.IdentityMap;
import org.example.models.Booking;
import org.example.models.BookingItem;
import org.example.service.mapper.BookingMapper;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class BookingSQLDao implements IBookingDao {

    private final Connection connection;
    private final IdentityMap identityMap;

    public BookingSQLDao(Connection connection) {
        this(connection, new IdentityMap());
    }

    public BookingSQLDao(Connection connection, IdentityMap identityMap) {
        this.connection = connection;
        this.identityMap = identityMap;
    }

    private static final String INSERT_BOOKING = """
            INSERT INTO bookings (user_id, start_date, end_date, status, total_price, created_at)
            VALUES (?, ?, ?, ?, ?, ?)
            """;
    private static final String INSERT_ITEM = """
            INSERT INTO booking_items (booking_id, equipment_id, quantity, price_per_day)
            VALUES (?, ?, ?, ?)
            """;

    private static final String SELECT_BOOKINGS = """
            SELECT b.id, b.user_id, b.start_date, b.end_date, b.status,
                   b.total_price, b.created_at, u.name AS user_name,
                   u.email AS user_email, bi.id AS item_id,
                   bi.equipment_id, bi.quantity,
                   bi.price_per_day AS item_price_per_day,
                   e.name AS equipment_name
            FROM bookings b
            LEFT JOIN users u ON u.id = b.user_id
            LEFT JOIN booking_items bi ON bi.booking_id = b.id
            LEFT JOIN equipment e ON e.id = bi.equipment_id
            """;

    @Override
    public List<Booking> getAll() {
        List<Booking> cached = identityMap.getAll(Booking.class);
        if (cached != null) {
            return cached;
        }
        String sql = SELECT_BOOKINGS + "ORDER BY b.id, bi.id";

        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            List<Booking> bookings = readBookings(resultSet);
            Set<Integer> ids = new HashSet<>();
            for (Booking booking : bookings) {
                ids.add(booking.getId());
            }
            identityMap.retainOnly(Booking.class, ids);
            identityMap.putAll(Booking.class, bookings);
            return bookings;
        } catch (SQLException e) {
            identityMap.clear(Booking.class);
            throw new RuntimeException("Error while getting bookings", e);
        }
    }

    @Override
    public List<Booking> getByUserId(int userId) {
        String sql = SELECT_BOOKINGS + "WHERE b.user_id = ? ORDER BY b.id, bi.id";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, userId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return readBookings(resultSet);
            }
        } catch (SQLException e) {
            identityMap.clear(Booking.class);
            throw new RuntimeException("Error while getting user's bookings", e);
        }
    }

    @Override
    public Booking getById(int id) {
        Booking cached = identityMap.get(Booking.class, id);
        if (cached != null) {
            return cached;
        }
        if (identityMap.hasCompleteList(Booking.class)) {
            return null;
        }
        String sql = SELECT_BOOKINGS + "WHERE b.id = ? ORDER BY bi.id";

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, id);

            try (ResultSet resultSet = statement.executeQuery()) {
                List<Booking> bookings = readBookings(resultSet);
                return bookings.isEmpty() ? null : bookings.getFirst();
            }
        } catch (SQLException e) {
            identityMap.clear(Booking.class);
            throw new RuntimeException("Error while getting booking with id " + id, e);
        }
    }

    @Override
    public int create(Booking booking) {
        try {
            if (connection.getAutoCommit()) {
                throw new IllegalStateException("Vytvoření rezervace vyžaduje transakci.");
            }
                int bookingId;
                try (PreparedStatement statement = connection.prepareStatement(
                        INSERT_BOOKING, Statement.RETURN_GENERATED_KEYS)) {
                    statement.setInt(1, booking.getUserId());
                    statement.setDate(2, java.sql.Date.valueOf(booking.getStartDate()));
                    statement.setDate(3, java.sql.Date.valueOf(booking.getEndDate()));
                    statement.setString(4, booking.getStatus().toLowerCase(Locale.ROOT));
                    statement.setBigDecimal(5, booking.getTotalPrice());
                    statement.setTimestamp(6, Timestamp.valueOf(LocalDateTime.now()));
                    statement.executeUpdate();

                    try (ResultSet keys = statement.getGeneratedKeys()) {
                        if (!keys.next()) {
                            throw new SQLException("Database did not return a booking id");
                        }
                        bookingId = keys.getInt(1);
                    }
                }

                try (PreparedStatement statement = connection.prepareStatement(INSERT_ITEM)) {
                    for (BookingItem item : booking.getItems()) {
                        statement.setInt(1, bookingId);
                        statement.setInt(2, item.getEquipmentId());
                        statement.setInt(3, item.getQuantity());
                        statement.setBigDecimal(4, item.getPricePerDay());
                        statement.executeUpdate();
                    }
                }
                identityMap.clear(Booking.class);
                return bookingId;
        } catch (SQLException e) {
            throw new RuntimeException("Error while creating booking", e);
        }
    }

    @Override
    public boolean confirmPending(int id) {
        String sql = "UPDATE bookings SET status = 'confirmed' WHERE id = ? AND LOWER(status) = 'pending'";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, id);
            boolean confirmed = statement.executeUpdate() == 1;
            if (confirmed) {
                identityMap.clear(Booking.class);
            }
            return confirmed;
        } catch (SQLException e) {
            identityMap.clear(Booking.class);
            throw new RuntimeException("Error while confirming booking " + id, e);
        }
    }

    private List<Booking> readBookings(ResultSet resultSet) throws SQLException {
        Map<Integer, Booking> bookings = new LinkedHashMap<>();
        Map<Integer, Map<Integer, BookingItem>> previousItems = new HashMap<>();

        while (resultSet.next()) {
            int bookingId = resultSet.getInt("id");
            Booking booking = bookings.get(bookingId);

            if (booking == null) {
                booking = identityMap.get(Booking.class, bookingId);
                if (booking == null) {
                    booking = identityMap.putIfAbsent(Booking.class, bookingId,
                            BookingMapper.fromResultSet(resultSet));
                } else {
                    BookingMapper.updateFromResultSet(booking, resultSet);
                }
                booking.setUserName(resultSet.getString("user_name"));
                booking.setUserEmail(resultSet.getString("user_email"));
                Map<Integer, BookingItem> byId = new HashMap<>();
                for (BookingItem item : booking.getItems()) {
                    byId.put(item.getId(), item);
                }
                previousItems.put(bookingId, byId);
                booking.getItems().clear();
                bookings.put(bookingId, booking);
            }

            int itemId = resultSet.getInt("item_id");
            if (!resultSet.wasNull()) {
                BookingItem item = previousItems.get(bookingId).get(itemId);
                if (item == null) {
                    item = new BookingItem(itemId);
                }
                item.setBookingId(bookingId);
                item.setEquipmentId(resultSet.getInt("equipment_id"));
                item.setEquipmentName(resultSet.getString("equipment_name"));
                item.setQuantity(resultSet.getInt("quantity"));
                item.setPricePerDay(resultSet.getBigDecimal("item_price_per_day"));
                booking.getItems().add(item);
            }
        }

        return new ArrayList<>(bookings.values());
    }
}
