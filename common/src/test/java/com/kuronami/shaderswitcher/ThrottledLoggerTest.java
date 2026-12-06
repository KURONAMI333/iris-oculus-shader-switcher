package com.kuronami.shaderswitcher;

import com.kuronami.shaderswitcher.core.ThrottledLogger;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ThrottledLoggerTest {
    private final List<String> logged = new ArrayList<>();
    private final AtomicLong clock = new AtomicLong();

    private ThrottledLogger logger() {
        return new ThrottledLogger((message, error) -> logged.add(message), clock::get);
    }

    @Test
    void repeatedSameErrorIsLoggedOncePerInterval() {
        ThrottledLogger logger = logger();
        logger.warn("tick failed", new IllegalStateException("boom"));
        assertEquals(1, logged.size());

        clock.addAndGet(TimeUnit.SECONDS.toNanos(30));
        logger.warn("tick failed", new IllegalStateException("boom"));
        assertEquals(1, logged.size());

        clock.addAndGet(TimeUnit.SECONDS.toNanos(31));
        logger.warn("tick failed", new IllegalStateException("boom"));
        assertEquals(2, logged.size());
    }

    @Test
    void differentErrorIsLoggedImmediately() {
        ThrottledLogger logger = logger();
        logger.warn("tick failed", new IllegalStateException("boom"));
        logger.warn("tick failed", new IllegalStateException("other"));
        logger.warn("tick failed", new IllegalArgumentException("boom"));
        logger.warn("other message", new IllegalStateException("boom"));
        assertEquals(4, logged.size());
    }
}
