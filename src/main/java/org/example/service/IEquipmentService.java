package org.example.service;

import org.example.models.Equipment;

import java.util.List;

public interface IEquipmentService {

    List<Equipment> getAllItems();

    Equipment getItemById(int id);

    void createItem(Equipment equipment);
}