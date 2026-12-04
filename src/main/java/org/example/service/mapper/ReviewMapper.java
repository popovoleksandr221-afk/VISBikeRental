package org.example.service.mapper;

import org.example.models.Review;

import java.sql.ResultSet;
import java.sql.SQLException;

public class ReviewMapper {

    public static Review fromResultSet(ResultSet rs) throws SQLException {
        Review review = new Review(rs.getInt("id"));

        review.setUserId(rs.getInt("user_id"));
        review.setEquipmentId(rs.getInt("equipment_id"));
        review.setRating(rs.getInt("rating"));
        review.setComment(rs.getString("comment"));

        if (rs.getTimestamp("created_at") != null) {
            review.setCreatedAt(
                    rs.getTimestamp("created_at").toLocalDateTime()
            );
        }

        return review;
    }
}