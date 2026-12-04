package org.example.service.mapper;

import org.example.models.Booking;

import java.sql.ResultSet;
import java.sql.SQLException;

public class BookingMapper {

    public static Booking fromResultSet(ResultSet rs) throws SQLException {
        Booking booking = new Booking(rs.getInt("id"));
        updateFromResultSet(booking, rs);
        return booking;
    }

    public static void updateFromResultSet(Booking booking, ResultSet rs) throws SQLException {
        booking.setUserId(rs.getInt("user_id"));
        booking.setStartDate(rs.getDate("start_date").toLocalDate());
        booking.setEndDate(rs.getDate("end_date").toLocalDate());
        booking.setStatus(rs.getString("status"));
        booking.setTotalPrice(rs.getBigDecimal("total_price"));

        var createdAt = rs.getTimestamp("created_at");
        booking.setCreatedAt(createdAt == null ? null : createdAt.toLocalDateTime());
    }
}
