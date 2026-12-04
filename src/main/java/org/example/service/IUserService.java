package org.example.service;

import org.example.models.User;

import java.util.List;

public interface IUserService {

    List<User> getAllItems();

    User getItemById(int id);

    void createItem(User user);
}