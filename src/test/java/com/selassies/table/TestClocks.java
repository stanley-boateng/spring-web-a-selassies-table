package com.selassies.table;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

/** A fixed restaurant clock, so tests do not depend on the day they run. */
public final class TestClocks {

    /** For {@code @TestBean(name = BEAN_NAME, methodName = FACTORY_METHOD)}. */
    public static final String BEAN_NAME = "restaurantClock";
    public static final String FACTORY_METHOD = "com.selassies.table.TestClocks#restaurantClock";

    /** 2026-12-20 at 12:00 in Accra, which is UTC all year. */
    public static final Instant NOW = Instant.parse("2026-12-20T12:00:00Z");

    private TestClocks() {
    }

    public static Clock restaurantClock() {
        return Clock.fixed(NOW, ZoneId.of("Africa/Accra"));
    }
}
