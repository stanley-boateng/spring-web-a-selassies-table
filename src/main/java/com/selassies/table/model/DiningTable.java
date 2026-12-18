package com.selassies.table.model;

/** A table in the restaurant, with its label, number of seats and area. */
public class DiningTable {
    private final Long id;
    private final String label;
    private final int seats;
    private final String area;

    public DiningTable(Long id, String label, int seats, String area) {
        this.id = id;
        this.label = label;
        this.seats = seats;
        this.area = area;
    }

    public Long getId() {
        return id;
    }

    public String getLabel() {
        return label;
    }

    public int getSeats() {
        return seats;
    }

    public String getArea() {
        return area;
    }

    public boolean canSeat(int partySize) {
        return partySize <= seats;
    }
}
