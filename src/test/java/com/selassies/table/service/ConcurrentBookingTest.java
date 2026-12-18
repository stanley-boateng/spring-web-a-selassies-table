package com.selassies.table.service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.selassies.table.TestClocks;
import com.selassies.table.dto.BookingRequest;
import com.selassies.table.dto.ReservationRequest;
import com.selassies.table.exception.RequestInProgressException;
import com.selassies.table.exception.SlotTakenException;
import com.selassies.table.model.IdempotencyKey;
import com.selassies.table.repository.BookingRepository;
import com.selassies.table.repository.ReservationRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.convention.TestBean;

/**
 * Two requests released at the same instant, repeated on a fresh date each round, so that a race
 * that slips through only now and then still shows up.
 */
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ConcurrentBookingTest {

    private static final int ROUNDS = 50;
    private static final LocalDate FIRST_DATE = LocalDate.of(2027, 1, 1);
    private static final long TABLE = 3L;
    private static final LocalTime TIME = LocalTime.of(19, 30);

    @Autowired
    private BookingService bookingService;

    @Autowired
    private ReservationService reservationService;

    @Autowired
    private BookingRepository bookings;

    @Autowired
    private ReservationRepository reservations;

    @TestBean(name = TestClocks.BEAN_NAME, methodName = TestClocks.FACTORY_METHOD)
    private Clock restaurantClock;

    @Test
    void storesOneBooking_WhenTwoThreadsSendSameKeyAndBody() throws Exception {
        List<Integer> storedPerRound = new ArrayList<>();
        List<Object> outcomes = new ArrayList<>();
        for (int round = 0; round < ROUNDS; round++) {
            LocalDate date = FIRST_DATE.plusDays(round);
            IdempotencyKey key = newKey();
            outcomes.addAll(runTogether(
                    () -> bookingService.create(key, bookingOn(date)),
                    () -> bookingService.create(key, bookingOn(date))));
            storedPerRound.add(bookings.findConfirmedByDate(date).size());
        }

        Set<Class<?>> allowed = Set.of(BookingCreation.class, RequestInProgressException.class);
        assertAll(
                () -> assertEquals(Collections.nCopies(ROUNDS, 1), storedPerRound),
                () -> assertTrue(outcomes.stream().allMatch(o -> allowed.contains(o.getClass())),
                        "unexpected outcome in " + outcomes));
    }

    @Test
    void givesOneCreatedAndOneSlotTaken_WhenTwoKeysRaceForOneSlot() throws Exception {
        List<Integer> storedPerRound = new ArrayList<>();
        List<List<String>> outcomesPerRound = new ArrayList<>();
        for (int round = 0; round < ROUNDS; round++) {
            LocalDate date = FIRST_DATE.plusDays(round);
            outcomesPerRound.add(namesOf(runTogether(
                    () -> bookingService.create(newKey(), bookingOn(date)),
                    () -> bookingService.create(newKey(), bookingOn(date)))));
            storedPerRound.add(bookings.findConfirmedByDate(date).size());
        }

        List<String> oneOfEach = List.of("BookingCreation", "SlotTakenException");
        assertAll(
                () -> assertEquals(Collections.nCopies(ROUNDS, 1), storedPerRound),
                () -> assertEquals(Collections.nCopies(ROUNDS, oneOfEach), outcomesPerRound));
    }

    @Test
    void keepsSlotSingleBooked_WhenLegacyReservationRacesNewBooking() throws Exception {
        List<Integer> heldPerRound = new ArrayList<>();
        List<Long> refusedPerRound = new ArrayList<>();
        for (int round = 0; round < ROUNDS; round++) {
            LocalDate date = FIRST_DATE.plusDays(round);
            List<Object> outcomes = runTogether(
                    () -> bookingService.create(newKey(), bookingOn(date)),
                    () -> reservationService.create(reservationOn(date)));
            heldPerRound.add(bookings.findConfirmedByDate(date).size()
                    + reservations.findByDate(date).size());
            refusedPerRound.add(outcomes.stream().filter(SlotTakenException.class::isInstance)
                    .count());
        }

        assertAll(
                () -> assertEquals(Collections.nCopies(ROUNDS, 1), heldPerRound),
                () -> assertEquals(Collections.nCopies(ROUNDS, 1L), refusedPerRound));
    }

    /** Starts both tasks on their own threads, releases them together, and collects outcomes. */
    private static List<Object> runTogether(Callable<?> first, Callable<?> second)
            throws InterruptedException {
        CountDownLatch startingGun = new CountDownLatch(1);
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> futures = List.of(
                    executor.submit(afterSignal(startingGun, first)),
                    executor.submit(afterSignal(startingGun, second)));
            startingGun.countDown();
            List<Object> outcomes = new ArrayList<>();
            for (Future<?> future : futures) {
                outcomes.add(outcomeOf(future));
            }
            return outcomes;
        }
    }

    private static Callable<Object> afterSignal(CountDownLatch startingGun, Callable<?> task) {
        return () -> {
            startingGun.await();
            return task.call();
        };
    }

    /** The task's result, or the exception it ended with: both are outcomes under test. */
    private static Object outcomeOf(Future<?> future) throws InterruptedException {
        try {
            return future.get();
        } catch (ExecutionException e) {
            return e.getCause();
        }
    }

    private static List<String> namesOf(List<Object> outcomes) {
        return outcomes.stream().map(o -> o.getClass().getSimpleName()).sorted().toList();
    }

    private static IdempotencyKey newKey() {
        return new IdempotencyKey(UUID.randomUUID().toString());
    }

    private static BookingRequest bookingOn(LocalDate date) {
        return new BookingRequest(TABLE, date, TIME, 3, "Yaa Boateng", "0209988776");
    }

    private static ReservationRequest reservationOn(LocalDate date) {
        return new ReservationRequest(TABLE, date, TIME, 2, "Kofi Mensah", "0201234567");
    }
}
