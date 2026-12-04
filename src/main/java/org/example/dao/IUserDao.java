package org.example.dao;

import org.example.models.User;

import java.util.List;

public interface IUserDao {

    List<User> getAll();

    User getById(int id);

    void create(User user);
}