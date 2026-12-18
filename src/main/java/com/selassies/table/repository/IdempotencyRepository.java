package com.selassies.table.repository;

import com.selassies.table.model.IdempotencyRecord;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Repository;

/** Keeps one record per Idempotency-Key in memory; contents are lost on restart. */
@Repository
public class IdempotencyRepository {

    private final Map<String, IdempotencyRecord> store = new ConcurrentHashMap<>();

    /**
     * Stores the record unless its key is already known, as one atomic step.
     *
     * @return the record already held for the key, or empty if this record was stored
     */
    public Optional<IdempotencyRecord> saveIfAbsent(IdempotencyRecord idempotencyRecord) {
        return Optional.ofNullable(store.putIfAbsent(idempotencyRecord.key(), idempotencyRecord));
    }

    /**
     * Swaps the record for its replacement only if the stored one is still {@code expected}, as
     * one atomic step.
     *
     * @return whether the swap happened
     */
    public boolean replace(IdempotencyRecord expected, IdempotencyRecord replacement) {
        return store.replace(expected.key(), expected, replacement);
    }

    /** Stores the record, replacing whatever was held for its key. */
    public void save(IdempotencyRecord idempotencyRecord) {
        store.put(idempotencyRecord.key(), idempotencyRecord);
    }
}
