package org.example.service.impl;

import org.example.dao.IBookingDao;
import org.example.models.Booking;
import org.example.models.BookingItem;
import org.example.models.User;
import org.example.service.IBookingService;

import java.time.LocalDate;
import java.util.List;

public class BookingService implements IBookingService {

    private final IBookingDao bookingDao;
    private final User currentUser;

    public BookingService(IBookingDao bookingDao, User currentUser) {
        this.bookingDao = bookingDao;
        this.currentUser = java.util.Objects.requireNonNull(currentUser);
    }

    @Override
    public List<Booking> getVisibleBookings() {
        if ("ADMIN".equalsIgnoreCase(currentUser.getRole())) {
            return bookingDao.getAll();
        }
        if ("USER".equalsIgnoreCase(currentUser.getRole())) {
            return bookingDao.getByUserId(currentUser.getId());
        }
        throw new SecurityException("Neznámá role uživatele.");
    }

    @Override
    public Booking getItemById(int id) {
        Booking booking = bookingDao.getById(id);
        if (booking != null && !"ADMIN".equalsIgnoreCase(currentUser.getRole())
                && !("USER".equalsIgnoreCase(currentUser.getRole())
                && booking.getUserId() == currentUser.getId())) {
            throw new SecurityException("K této rezervaci nemáte přístup.");
        }
        return booking;
    }

    @Override
    public int create(Booking booking) {
        validate(booking);
        if (!"ADMIN".equalsIgnoreCase(currentUser.getRole())
                && !("USER".equalsIgnoreCase(currentUser.getRole())
                && booking.getUserId() == currentUser.getId())) {
            throw new SecurityException("Rezervaci lze vytvořit pouze pro vlastní účet.");
        }
        return bookingDao.create(booking);
    }

    @Override
    public boolean confirm(int id) {
        if (!"ADMIN".equalsIgnoreCase(currentUser.getRole())) {
            throw new SecurityException("Rezervaci může potvrdit pouze administrátor.");
        }
        if (id <= 0) {
            throw new IllegalArgumentException("ID rezervace musí být kladné číslo.");
        }
        return bookingDao.confirmPending(id);
    }

    private void validate(Booking booking) {
        if (booking == null) {
            throw new IllegalArgumentException("Rezervace je povinná.");
        }
        if (booking.getUserId() <= 0) {
            throw new IllegalArgumentException("ID uživatele musí být kladné číslo.");
        }
        if (booking.getStartDate() == null || booking.getEndDate() == null) {
            throw new IllegalArgumentException("Datum začátku a konce jsou povinná.");
        }
        if (booking.getStartDate().isBefore(LocalDate.now())
                || !booking.getEndDate().isAfter(booking.getStartDate())) {
            throw new IllegalArgumentException(
                    "Datum začátku nesmí být v minulosti a datum konce musí být později.");
        }
        if (booking.getStatus() == null || booking.getStatus().isBlank()) {
            throw new IllegalArgumentException("Stav rezervace je povinný.");
        }
        if (booking.getTotalPrice() == null || booking.getTotalPrice().signum() < 0) {
            throw new IllegalArgumentException("Celková cena musí být uvedena a nesmí být záporná.");
        }
        if (booking.getItems() == null || booking.getItems().isEmpty()) {
            throw new IllegalArgumentException("Rezervace musí obsahovat alespoň jednu položku.");
        }
        for (BookingItem item : booking.getItems()) {
            if (item == null || item.getEquipmentId() <= 0 || item.getQuantity() <= 0) {
                throw new IllegalArgumentException("ID vybavení a počet kusů musí být kladná čísla.");
            }
            if (item.getPricePerDay() == null || item.getPricePerDay().signum() < 0) {
                throw new IllegalArgumentException("Cena za den musí být uvedena a nesmí být záporná.");
            }
        }
    }
}
