package org.example.service;

import org.example.models.Booking;

import java.util.List;

public interface IBookingService {

    List<Booking> getVisibleBookings();

    Booking getItemById(int id);

    int create(Booking booking);

    boolean confirm(int id);
}
