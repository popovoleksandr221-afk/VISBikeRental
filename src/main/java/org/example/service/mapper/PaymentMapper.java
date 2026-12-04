package org.example.service.mapper;

import org.example.models.Payment;

import java.sql.ResultSet;
import java.sql.SQLException;

public class PaymentMapper {

    public static Payment fromResultSet(ResultSet rs) throws SQLException {
        Payment payment = new Payment(rs.getInt("id"));

        payment.setBookingId(rs.getInt("booking_id"));
        payment.setAmount(rs.getBigDecimal("amount"));
        payment.setPaymentMethod(rs.getString("payment_method"));
        payment.setStatus(rs.getString("status"));

        if (rs.getTimestamp("paid_at") != null) {
            payment.setPaidAt(
                    rs.getTimestamp("paid_at").toLocalDateTime()
            );
        }

        return payment;
    }
}