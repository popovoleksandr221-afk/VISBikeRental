package org.example.service;

import org.example.connection.SQLConnection;
import org.example.models.Booking;
import org.example.models.BookingItem;
import org.example.models.Equipment;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/** A cart belongs to one signed-in user or one terminal session. */
public class CartService {
    private final List<BookingItem> items = new ArrayList<>();

    public synchronized List<BookingItem> items() {
        List<BookingItem> result = new ArrayList<>();
        for (BookingItem item : items) {
            result.add(copy(item));
        }
        return result;
    }

    public synchronized boolean isEmpty() {
        return items.isEmpty();
    }

    public synchronized BigDecimal dailyTotal() {
        BigDecimal total = BigDecimal.ZERO;
        for (BookingItem item : items) {
            total = total.add(item.getPricePerDay().multiply(BigDecimal.valueOf(item.getQuantity())));
        }
        return total;
    }

    public synchronized void add(SQLConnection connection, int equipmentId, int quantity) {
        if (equipmentId <= 0 || quantity <= 0) {
            throw new IllegalArgumentException("ID vybavení a počet kusů musí být kladná čísla.");
        }
        connection.clearIdentityMap();
        Equipment equipment = connection.createEquipmentDao().getById(equipmentId);
        if (equipment == null || !equipment.isAvailable()) {
            throw new IllegalArgumentException("Vybavení nebylo nalezeno nebo není dostupné.");
        }
        if (equipment.getPricePerDay() == null || equipment.getPricePerDay().signum() < 0) {
            throw new IllegalArgumentException("U tohoto vybavení není uvedena platná cena.");
        }
        BookingItem existing = items.stream()
                .filter(item -> item.getEquipmentId() == equipmentId)
                .findFirst().orElse(null);
        if (existing == null) {
            BookingItem item = new BookingItem();
            item.setEquipmentId(equipmentId);
            item.setQuantity(quantity);
            item.setPricePerDay(equipment.getPricePerDay());
            item.setEquipmentName(equipment.getName());
            items.add(item);
        } else {
            try {
                existing.setQuantity(Math.addExact(existing.getQuantity(), quantity));
            } catch (ArithmeticException e) {
                throw new IllegalArgumentException("Příliš vysoký počet kusů.");
            }
            existing.setPricePerDay(equipment.getPricePerDay());
            existing.setEquipmentName(equipment.getName());
        }
    }

    public synchronized boolean remove(int equipmentId) {
        return items.removeIf(item -> item.getEquipmentId() == equipmentId);
    }

    public synchronized void setQuantity(SQLConnection connection, int equipmentId, int quantity) {
        if (equipmentId <= 0 || quantity < 0) {
            throw new IllegalArgumentException("Zadejte platný počet kusů.");
        }
        BookingItem existing = items.stream()
                .filter(item -> item.getEquipmentId() == equipmentId)
                .findFirst().orElse(null);
        if (existing == null) {
            throw new IllegalArgumentException("Toto vybavení není v košíku.");
        }
        if (quantity == 0) {
            items.remove(existing);
            return;
        }
        connection.clearIdentityMap();
        Equipment equipment = connection.createEquipmentDao().getById(equipmentId);
        if (equipment == null || !equipment.isAvailable() || equipment.getPricePerDay() == null
                || equipment.getPricePerDay().signum() < 0) {
            throw new IllegalArgumentException("Vybavení již není dostupné nebo nemá platnou cenu.");
        }
        existing.setQuantity(quantity);
        existing.setPricePerDay(equipment.getPricePerDay());
        existing.setEquipmentName(equipment.getName());
    }

    public synchronized void clear() {
        items.clear();
    }

    public synchronized Booking prepare(SQLConnection connection, int userId,
                                        LocalDate startDate, LocalDate endDate) {
        if (items.isEmpty()) {
            throw new IllegalArgumentException("Nejprve přidejte vybavení do košíku.");
        }
        if (startDate == null || endDate == null || startDate.isBefore(LocalDate.now())
                || !endDate.isAfter(startDate)) {
            throw new IllegalArgumentException(
                    "Datum začátku nesmí být v minulosti a datum konce musí být později.");
        }
        connection.clearIdentityMap();
        long days = ChronoUnit.DAYS.between(startDate, endDate);
        List<BookingItem> currentItems = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (BookingItem cartItem : items) {
            Equipment equipment = connection.createEquipmentDao().getById(cartItem.getEquipmentId());
            if (equipment == null || !equipment.isAvailable()
                    || equipment.getPricePerDay() == null
                    || equipment.getPricePerDay().signum() < 0) {
                throw new IllegalStateException("Vybavení #" + cartItem.getEquipmentId()
                        + " již není dostupné nebo nemá platnou cenu.");
            }
            BookingItem item = new BookingItem();
            item.setEquipmentId(equipment.getId());
            item.setQuantity(cartItem.getQuantity());
            item.setPricePerDay(equipment.getPricePerDay());
            item.setEquipmentName(equipment.getName());
            currentItems.add(item);
            total = total.add(equipment.getPricePerDay()
                    .multiply(BigDecimal.valueOf(cartItem.getQuantity()))
                    .multiply(BigDecimal.valueOf(days)));
        }
        Booking booking = new Booking();
        booking.setUserId(userId);
        booking.setStartDate(startDate);
        booking.setEndDate(endDate);
        booking.setStatus("pending");
        booking.setTotalPrice(total);
        booking.setItems(currentItems);
        return booking;
    }

    public synchronized int save(SQLConnection connection, IBookingService bookingService,
                                 Booking booking) {
        if (booking == null || items.isEmpty()) {
            throw new IllegalArgumentException("Košík je prázdný.");
        }
        int bookingId = connection.inTransaction(() -> {
            for (BookingItem item : booking.getItems()) {
                Equipment current = connection.createEquipmentDao().getById(item.getEquipmentId());
                if (current == null || !current.isAvailable()
                        || current.getPricePerDay() == null
                        || current.getPricePerDay().compareTo(item.getPricePerDay()) != 0) {
                    throw new IllegalStateException(
                            "Dostupnost nebo cena vybavení se změnila. Zkuste rezervaci znovu.");
                }
            }
            return bookingService.create(booking);
        });
        items.clear();
        return bookingId;
    }

    private static BookingItem copy(BookingItem item) {
        BookingItem result = new BookingItem(item.getId());
        result.setEquipmentId(item.getEquipmentId());
        result.setEquipmentName(item.getEquipmentName());
        result.setQuantity(item.getQuantity());
        result.setPricePerDay(item.getPricePerDay());
        return result;
    }
}
