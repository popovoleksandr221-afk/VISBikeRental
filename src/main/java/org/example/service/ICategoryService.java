package org.example.service;

import org.example.models.Category;

import java.util.List;

public interface ICategoryService {

    List<Category> getAllItems();

    Category getItemById(int id);

    void createItem(Category category);
}