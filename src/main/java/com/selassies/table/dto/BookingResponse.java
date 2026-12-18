package com.selassies.table.dto;

import com.selassies.table.model.Booking;
import com.selassies.table.model.BookingStatus;
import java.time.LocalDate;
import java.time.LocalTime;

public record BookingResponse(
        Long id,
        Long tableId,
        LocalDate date,
        LocalTime time,
        int partySize,
        String guestName,
        String phone,
        BookingStatus status) {

    public static BookingResponse from(Booking booking) {
        return new BookingResponse(booking.id(), booking.tableId(), booking.date(),
                booking.time(), booking.partySize(), booking.guestName(), booking.phone(),
                booking.status());
    }
}
