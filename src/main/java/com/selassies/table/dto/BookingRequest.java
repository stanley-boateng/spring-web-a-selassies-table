package com.selassies.table.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * A request to book a table. Guest name and phone are trimmed on arrival, so a stray space
 * from a form does not make a retry look like a different request.
 */
public record BookingRequest(
        @NotNull Long tableId,
        @NotNull LocalDate date,
        @NotNull @Schema(type = "string", example = "19:30") LocalTime time,
        @Min(1) int partySize,
        @NotBlank String guestName,
        @NotBlank String phone) {

    public BookingRequest {
        guestName = strip(guestName);
        phone = strip(phone);
    }

    private static String strip(String value) {
        return value == null ? null : value.strip();
    }
}
