package org.example.service.mapper;

import org.example.models.Equipment;

import java.sql.ResultSet;
import java.sql.SQLException;

public class EquipmentMapper {

    public static Equipment fromResultSet(ResultSet rs) throws SQLException {
        Equipment equipment = new Equipment(rs.getInt("id"));
        updateFromResultSet(equipment, rs);
        return equipment;
    }

    public static void updateFromResultSet(Equipment equipment, ResultSet rs) throws SQLException {
        equipment.setName(rs.getString("name"));
        equipment.setDescription(rs.getString("description"));
        equipment.setPricePerDay(rs.getBigDecimal("price_per_day"));
        equipment.setAvailable(rs.getBoolean("available"));
        equipment.setCategoryId(rs.getInt("category_id"));
    }
}
