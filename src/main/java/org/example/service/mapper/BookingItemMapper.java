package org.example.service.mapper;

import org.example.models.BookingItem;

import java.sql.ResultSet;
import java.sql.SQLException;

public class BookingItemMapper {

    public static BookingItem fromResultSet(ResultSet rs) throws SQLException {
        BookingItem item = new BookingItem(rs.getInt("id"));

        item.setBookingId(rs.getInt("booking_id"));
        item.setEquipmentId(rs.getInt("equipment_id"));
        item.setQuantity(rs.getInt("quantity"));
        item.setPricePerDay(rs.getBigDecimal("price_per_day"));

        return item;
    }
}