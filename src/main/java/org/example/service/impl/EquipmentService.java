package org.example.service.impl;

import org.example.dao.IEquipmentDao;
import org.example.models.Equipment;
import org.example.service.IEquipmentService;

import java.util.List;

public class EquipmentService implements IEquipmentService {

    private final IEquipmentDao equipmentDao;

    public EquipmentService(IEquipmentDao equipmentDao) {
        this.equipmentDao = equipmentDao;
    }

    @Override
    public List<Equipment> getAllItems() {
        return equipmentDao.getAll();
    }

    @Override
    public Equipment getItemById(int id) {
        return equipmentDao.getById(id);
    }

    @Override
    public void createItem(Equipment equipment) {
        equipmentDao.create(equipment);
    }
}