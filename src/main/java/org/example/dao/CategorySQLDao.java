package org.example.dao;

import org.example.connection.IdentityMap;
import org.example.models.Category;
import org.example.service.mapper.CategoryMapper;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class CategorySQLDao implements ICategoryDao {

    private final Connection connection;
    private final IdentityMap identityMap;

    public CategorySQLDao(Connection connection) {
        this(connection, new IdentityMap());
    }

    public CategorySQLDao(Connection connection, IdentityMap identityMap) {
        this.connection = connection;
        this.identityMap = identityMap;
    }

    @Override
    public List<Category> getAll() {
        List<Category> cached = identityMap.getAll(Category.class);
        if (cached != null) {
            return cached;
        }
        String sql = """
                SELECT id, name, description
                FROM categories
                """;

        List<Category> categories = new ArrayList<>();
        Set<Integer> ids = new HashSet<>();

        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {

            while (resultSet.next()) {
                int id = resultSet.getInt("id");
                Category category = identityMap.get(Category.class, id);
                if (category == null) {
                    category = identityMap.putIfAbsent(Category.class, id,
                            CategoryMapper.fromResultSet(resultSet));
                } else {
                    CategoryMapper.updateFromResultSet(category, resultSet);
                }
                categories.add(category);
                ids.add(id);
            }

            identityMap.retainOnly(Category.class, ids);
            identityMap.putAll(Category.class, categories);

        } catch (SQLException e) {
            identityMap.clear(Category.class);
            throw new RuntimeException("Error while getting categories", e);
        }

        return categories;
    }

    @Override
    public Category getById(int id) {
        Category cached = identityMap.get(Category.class, id);
        if (cached != null) {
            return cached;
        }
        if (identityMap.hasCompleteList(Category.class)) {
            return null;
        }

        String sql = """
                SELECT id, name, description
                FROM categories
                WHERE id = ?
                """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, id);

            try (ResultSet resultSet = statement.executeQuery()) {

                if (resultSet.next()) {
                    return identityMap.putIfAbsent(Category.class, id,
                            CategoryMapper.fromResultSet(resultSet));
                }
            }

        } catch (SQLException e) {
            throw new RuntimeException(
                    "Error while getting category with id " + id, e
            );
        }

        return null;
    }

    @Override
    public void create(Category category) {

        String sql = """
                INSERT INTO categories (name, description)
                VALUES (?, ?)
                """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, category.getName());
            statement.setString(2, category.getDescription());

            statement.executeUpdate();
            identityMap.clear(Category.class);

        } catch (SQLException e) {
            throw new RuntimeException("Error while creating category", e);
        }
    }
}
