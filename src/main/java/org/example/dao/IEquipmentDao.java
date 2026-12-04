package org.example.dao;

import org.example.models.Equipment;

import java.util.List;

public interface IEquipmentDao {

    List<Equipment> getAll();

    Equipment getById(int id);

    void create(Equipment equipment);
}