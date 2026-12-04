package org.example.dao;

import org.example.models.Category;

import java.util.List;

public interface ICategoryDao {

    List<Category> getAll();

    Category getById(int id);

    void create(Category category);
}