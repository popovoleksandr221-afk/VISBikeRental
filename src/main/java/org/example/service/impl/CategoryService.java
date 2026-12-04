package org.example.service.impl;

import org.example.dao.ICategoryDao;
import org.example.models.Category;
import org.example.service.ICategoryService;

import java.util.List;

public class CategoryService implements ICategoryService {

    private final ICategoryDao categoryDao;

    public CategoryService(ICategoryDao categoryDao) {
        this.categoryDao = categoryDao;
    }

    @Override
    public List<Category> getAllItems() {
        return categoryDao.getAll();
    }

    @Override
    public Category getItemById(int id) {
        return categoryDao.getById(id);
    }

    @Override
    public void createItem(Category category) {
        categoryDao.create(category);
    }
}