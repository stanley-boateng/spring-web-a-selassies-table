package com.selassies.table.service;

import com.selassies.table.dto.ReservationRequest;
import com.selassies.table.dto.ReservationResponse;
import com.selassies.table.exception.NotFoundException;
import com.selassies.table.model.Reservation;
import com.selassies.table.repository.DiningTableRepository;
import com.selassies.table.repository.ReservationRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

@Service
public class ReservationService {

    private final ReservationRepository reservations;
    private final DiningTableRepository tables;
    private final SlotGuard slotGuard;

    public ReservationService(ReservationRepository reservations, DiningTableRepository tables,
                              SlotGuard slotGuard) {
        this.reservations = reservations;
        this.tables = tables;
        this.slotGuard = slotGuard;
    }

    public List<ReservationResponse> list(LocalDate date) {
        List<Reservation> found = date == null ? reservations.findAll() : reservations.findByDate(date);
        return found.stream().map(ReservationService::toResponse).toList();
    }

    public ReservationResponse get(Long id) { return toResponse(find(id)); }

    /**
     * Creates a reservation, sharing the booking lock so it cannot double-book a slot.
     *
     * @throws com.selassies.table.exception.SlotTakenException if the seating overlaps another
     */
    public ReservationResponse create(ReservationRequest request) {
        requireTable(request.tableId());
        Reservation reservation = toReservation(null, request);
        Reservation saved = slotGuard.saveIfFree(SlotGuard.seatingOf(reservation),
                () -> reservations.save(reservation));
        return toResponse(saved);
    }

    /**
     * Replaces a reservation, sharing the booking lock; it never clashes with its own old seating.
     *
     * @throws com.selassies.table.exception.SlotTakenException if the seating overlaps another
     */
    public ReservationResponse update(Long id, ReservationRequest request) {
        find(id);
        requireTable(request.tableId());
        Reservation reservation = toReservation(id, request);
        Reservation saved = slotGuard.moveIfFree(id, SlotGuard.seatingOf(reservation),
                () -> reservations.save(reservation));
        return toResponse(saved);
    }

    public void delete(Long id) {
        find(id);
        reservations.deleteById(id);
    }

    private Reservation find(Long id) {
        return reservations.findById(id).orElseThrow(() -> new NotFoundException("Reservation " + id + " not found"));
    }

    private void requireTable(Long tableId) {
        if (!tables.existsById(tableId)) {
            throw new NotFoundException("Table " + tableId + " not found");
        }
    }

    private static Reservation toReservation(Long id, ReservationRequest request) {
        return new Reservation(id, request.tableId(), request.date(), request.time(),
                request.partySize(), request.guestName(), request.phone());
    }

    static ReservationResponse toResponse(Reservation r) {
        return new ReservationResponse(r.getId(), r.getTableId(), r.getDate(), r.getTime(),
                r.getPartySize(), r.getGuestName(), r.getPhone());
    }
}
