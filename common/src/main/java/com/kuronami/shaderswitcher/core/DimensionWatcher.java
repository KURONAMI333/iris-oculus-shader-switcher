package com.kuronami.shaderswitcher.core;

import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Detects a stable dimension change and decides whether an automatic
 * profile switch should happen.
 *
 * <p>Feed once per client tick. A switch is reported only after the same
 * dimension has been observed for {@link #STABLE_TICKS} eligible ticks
 * (no screen open, not loading), only for dimensions present in the rule
 * map, only once per dimension entry, and never when the rule target is
 * already the current profile.
 *
 * <p>The current profile name is a supplier so that the caller does not have
 * to read the live Iris settings on ticks that cannot switch anything.
 */
public final class DimensionWatcher {
    public static final int STABLE_TICKS = 20;

    private String pendingDimension;
    private int stableTicks;
    private String handledDimension;

    public Optional<String> feed(String dimensionId, boolean screenOpen, boolean loading,
                                 Map<String, String> dimensionRules, Supplier<String> currentProfileName) {
        if (dimensionId == null) {
            pendingDimension = null;
            stableTicks = 0;
            handledDimension = null;
            return Optional.empty();
        }
        if (dimensionId.equals(handledDimension)) {
            return Optional.empty();
        }
        if (!dimensionId.equals(pendingDimension)) {
            pendingDimension = dimensionId;
            stableTicks = 0;
        }
        if (screenOpen || loading) {
            stableTicks = 0;
            return Optional.empty();
        }
        stableTicks++;
        if (stableTicks < STABLE_TICKS) {
            return Optional.empty();
        }
        handledDimension = dimensionId;
        pendingDimension = null;
        stableTicks = 0;
        String target = dimensionRules.get(dimensionId);
        if (target == null || target.equals(currentProfileName.get())) {
            return Optional.empty();
        }
        return Optional.of(target);
    }
}
