package org.example.dao;

import org.example.models.Booking;

import java.util.List;

public interface IBookingDao {

    List<Booking> getAll();

    List<Booking> getByUserId(int userId);

    Booking getById(int id);

    int create(Booking booking);

    boolean confirmPending(int id);
}
