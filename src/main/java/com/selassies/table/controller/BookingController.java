package com.selassies.table.controller;

import com.selassies.table.dto.BookingRequest;
import com.selassies.table.dto.BookingResponse;
import com.selassies.table.service.BookingCreation;
import com.selassies.table.service.BookingService;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
    static final String REPLAYED_HEADER = "Idempotent-Replayed";

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping
    public ResponseEntity<BookingResponse> create(
            @RequestHeader(IDEMPOTENCY_KEY_HEADER) String idempotencyKey,
            @RequestBody BookingRequest request) {
        BookingCreation creation = bookingService.create(idempotencyKey, request);
        BookingResponse booking = creation.booking();
        ResponseEntity.BodyBuilder response = ResponseEntity.created(locationOf(booking));
        if (creation.replayed()) {
            response.header(REPLAYED_HEADER, Boolean.TRUE.toString());
        }
        return response.body(booking);
    }

    private static URI locationOf(BookingResponse booking) {
        return ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(booking.id()).toUri();
    }
}
