package org.example.service.mapper;

import org.example.models.Category;

import java.sql.ResultSet;
import java.sql.SQLException;

public class CategoryMapper {

    public static Category fromResultSet(ResultSet rs) throws SQLException {
        Category category = new Category(rs.getInt("id"));
        updateFromResultSet(category, rs);
        return category;
    }

    public static void updateFromResultSet(Category category, ResultSet rs) throws SQLException {
        category.setName(rs.getString("name"));
        category.setDescription(rs.getString("description"));
    }
}
