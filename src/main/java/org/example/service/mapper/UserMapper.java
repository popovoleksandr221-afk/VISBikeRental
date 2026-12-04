package org.example.service.mapper;

import org.example.models.User;

import java.sql.ResultSet;
import java.sql.SQLException;

public class UserMapper {

    public static User fromResultSet(ResultSet rs) throws SQLException {
        User user = new User(rs.getInt("id"));
        updateFromResultSet(user, rs);
        return user;
    }

    public static void updateFromResultSet(User user, ResultSet rs) throws SQLException {
        user.setName(rs.getString("name"));
        user.setEmail(rs.getString("email"));
        user.setRole(rs.getString("role"));

        var createdAt = rs.getTimestamp("created_at");
        user.setCreatedAt(createdAt == null ? null : createdAt.toLocalDateTime());
    }
}
