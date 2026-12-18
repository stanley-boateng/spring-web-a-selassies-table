package com.selassies.table.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.time.LocalTime;

/** A request to make or change a reservation through the existing /api/reservations routes. */
public record ReservationRequest(
        @NotNull Long tableId,
        @NotNull LocalDate date,
        @NotNull LocalTime time,
        @Min(1) int partySize,
        @NotBlank String guestName,
        @NotBlank String phone) {
}
