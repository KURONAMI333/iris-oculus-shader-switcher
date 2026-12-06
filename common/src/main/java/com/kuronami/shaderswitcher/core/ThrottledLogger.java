package com.kuronami.shaderswitcher.core;

import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.LongSupplier;

/**
 * Rate-limits repeated logging of the same error from a per-tick callback.
 *
 * <p>The first occurrence is logged with its throwable. Repeats of the same
 * message and exception (class and message) are dropped until
 * {@link #REPEAT_INTERVAL_NANOS} has passed, so a broken tick cannot write a
 * stack trace 20 times a second into the log.
 */
public final class ThrottledLogger {
    static final long REPEAT_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(60);

    private final BiConsumer<String, Throwable> sink;
    private final LongSupplier clock;
    private String lastKey;
    private long lastLogNanos;

    /** A logger that keeps time with {@link System#nanoTime()}. */
    public ThrottledLogger(BiConsumer<String, Throwable> sink) {
        this(sink, System::nanoTime);
    }

    /** A logger with an explicit clock, for tests. */
    public ThrottledLogger(BiConsumer<String, Throwable> sink, LongSupplier clock) {
        this.sink = sink;
        this.clock = clock;
    }

    /**
     * Logs {@code message} with {@code error} unless the same message and
     * exception were logged less than a minute ago.
     */
    public void warn(String message, Throwable error) {
        String key = message + '\u0000' + error.getClass().getName() + '\u0000' + error.getMessage();
        long now = clock.getAsLong();
        if (key.equals(lastKey) && now - lastLogNanos < REPEAT_INTERVAL_NANOS) {
            return;
        }
        lastKey = key;
        lastLogNanos = now;
        sink.accept(message, error);
    }
}
