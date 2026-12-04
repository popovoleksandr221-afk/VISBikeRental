package org.example.dao;

import org.example.connection.IdentityMap;
import org.example.service.mapper.EquipmentMapper;
import org.example.models.Equipment;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;


public class EquipmentSQLDao implements IEquipmentDao {

    private final Connection connection;
    private final IdentityMap identityMap;

    public EquipmentSQLDao(Connection connection) {
        this(connection, new IdentityMap());
    }

    public EquipmentSQLDao(Connection connection, IdentityMap identityMap) {
        this.connection = connection;
        this.identityMap = identityMap;
    }

    @Override
    public List<Equipment> getAll() {
        List<Equipment> cached = identityMap.getAll(Equipment.class);
        if (cached != null) {
            return cached;
        }
        String sql = """
                SELECT id, name, description, price_per_day, available, category_id
                FROM equipment
                """;

        List<Equipment> equipmentList = new ArrayList<>();
        Set<Integer> ids = new HashSet<>();

        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rs = statement.executeQuery()) {

            while (rs.next()) {
                int id = rs.getInt("id");
                Equipment equipment = identityMap.get(Equipment.class, id);
                if (equipment == null) {
                    equipment = identityMap.putIfAbsent(Equipment.class, id,
                            EquipmentMapper.fromResultSet(rs));
                } else {
                    EquipmentMapper.updateFromResultSet(equipment, rs);
                }
                equipmentList.add(equipment);
                ids.add(id);
            }

            identityMap.retainOnly(Equipment.class, ids);
            identityMap.putAll(Equipment.class, equipmentList);

        } catch (SQLException e) {
            identityMap.clear(Equipment.class);
            throw new RuntimeException("Error while getting equipment", e);
        }

        return equipmentList;
    }

    @Override
    public Equipment getById(int id) {
        Equipment cached = identityMap.get(Equipment.class, id);
        if (cached != null) {
            return cached;
        }
        if (identityMap.hasCompleteList(Equipment.class)) {
            return null;
        }

        String sql = """
                SELECT id, name, description, price_per_day, available, category_id
                FROM equipment
                WHERE id = ?
                """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, id);

            try (ResultSet rs = statement.executeQuery()) {

                if (rs.next()) {
                    return identityMap.putIfAbsent(Equipment.class, id,
                            EquipmentMapper.fromResultSet(rs));
                }
            }

        } catch (SQLException e) {
            throw new RuntimeException("Error while getting equipment with id " + id, e);
        }

        return null;
    }

    @Override
    public void create(Equipment equipment) {

        String sql = """
                INSERT INTO equipment
                (name, description, price_per_day, available, category_id)
                VALUES (?, ?, ?, ?, ?)
                """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, equipment.getName());
            statement.setString(2, equipment.getDescription());
            statement.setBigDecimal(3, equipment.getPricePerDay());
            statement.setBoolean(4, equipment.isAvailable());
            statement.setInt(5, equipment.getCategoryId());

            statement.executeUpdate();
            identityMap.clear(Equipment.class);

        } catch (SQLException e) {
            throw new RuntimeException("Error while creating equipment", e);
        }
    }
}
