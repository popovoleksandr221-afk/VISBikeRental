package org.example.dao;

import org.example.connection.IdentityMap;
import org.example.models.User;
import org.example.service.mapper.UserMapper;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class UserSQLDao implements IUserDao {

    private final Connection connection;
    private final IdentityMap identityMap;

    public UserSQLDao(Connection connection) {
        this(connection, new IdentityMap());
    }

    public UserSQLDao(Connection connection, IdentityMap identityMap) {
        this.connection = connection;
        this.identityMap = identityMap;
    }

    @Override
    public List<User> getAll() {
        List<User> cached = identityMap.getAll(User.class);
        if (cached != null) {
            return cached;
        }
        String sql = "SELECT id, name, email, role, created_at FROM users ORDER BY id";
        List<User> users = new ArrayList<>();
        Set<Integer> ids = new HashSet<>();
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                int id = resultSet.getInt("id");
                User user = identityMap.get(User.class, id);
                if (user == null) {
                    user = identityMap.putIfAbsent(User.class, id,
                            UserMapper.fromResultSet(resultSet));
                } else {
                    UserMapper.updateFromResultSet(user, resultSet);
                }
                users.add(user);
                ids.add(id);
            }
            identityMap.retainOnly(User.class, ids);
            identityMap.putAll(User.class, users);
            return users;
        } catch (SQLException e) {
            identityMap.clear(User.class);
            throw new RuntimeException("Error while getting users", e);
        }
    }

    @Override
    public User getById(int id) {
        User cached = identityMap.get(User.class, id);
        if (cached != null) {
            return cached;
        }
        if (identityMap.hasCompleteList(User.class)) {
            return null;
        }
        String sql = "SELECT id, name, email, role, created_at FROM users WHERE id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next()
                        ? identityMap.putIfAbsent(User.class, id, UserMapper.fromResultSet(resultSet))
                        : null;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error while getting user", e);
        }
    }

    @Override
    public void create(User user) {
        if (user == null || user.getName() == null || user.getName().isBlank()
                || user.getEmail() == null || user.getEmail().isBlank()
                || user.getRole() == null || user.getRole().isBlank()) {
            throw new IllegalArgumentException("Jméno, e-mail a role uživatele jsou povinné.");
        }
        String sql = "INSERT INTO users (name, email, role, created_at) VALUES (?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, user.getName());
            statement.setString(2, user.getEmail());
            statement.setString(3, user.getRole());
            statement.setTimestamp(4, Timestamp.valueOf(user.getCreatedAt() == null
                    ? LocalDateTime.now() : user.getCreatedAt()));
            statement.executeUpdate();
            identityMap.clear(User.class);
        } catch (SQLException e) {
            throw new RuntimeException("Error while creating user", e);
        }
    }
}
