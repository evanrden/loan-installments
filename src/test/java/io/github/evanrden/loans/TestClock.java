package io.github.evanrden.loans;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * A clock the tests can move. It runs on real time until a test calls {@link #setToday},
 * and every test class shares one instance (see TestDatabase), which is reset after each test.
 */
public final class TestClock extends Clock {

    public static final ZoneId JAKARTA = ZoneId.of("Asia/Jakarta");

    private volatile Instant fixed;

    /** Freezes "now" at noon Jakarta time on the given day. */
    public void setToday(LocalDate day) {
        fixed = day.atTime(12, 0).atZone(JAKARTA).toInstant();
    }

    public void useRealTime() {
        fixed = null;
    }

    @Override
    public ZoneId getZone() {
        return JAKARTA;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        throw new UnsupportedOperationException("the test clock always uses Jakarta time");
    }

    @Override
    public Instant instant() {
        Instant f = fixed;
        return f != null ? f : Instant.now();
    }
}
