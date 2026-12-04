package org.example.service.impl;

import org.example.dao.IUserDao;
import org.example.models.User;
import org.example.service.IUserService;

import java.util.List;

public class UserService implements IUserService {

    private final IUserDao userDao;

    public UserService(IUserDao userDao) {
        this.userDao = userDao;
    }

    @Override
    public List<User> getAllItems() {
        return userDao.getAll();
    }

    @Override
    public User getItemById(int id) {
        return userDao.getById(id);
    }

    @Override
    public void createItem(User user) {
        userDao.create(user);
    }
}