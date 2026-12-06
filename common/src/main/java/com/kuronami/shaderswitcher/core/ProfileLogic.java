package com.kuronami.shaderswitcher.core;

import java.util.Collection;
import java.util.List;

/**
 * Pure rotation and naming logic for shader profiles.
 *
 * <p>The rotation sequence is the saved profiles in order followed by OFF.
 * An unknown or unlisted current name starts the sequence from the first
 * profile.
 */
public final class ProfileLogic {
    public static final String OFF_NAME = "OFF";

    private ProfileLogic() {
    }

    /**
     * Returns the next profile name in the rotation, or {@code "OFF"} after
     * the last profile.
     */
    public static String nextInRotation(List<String> orderedNames, String currentName) {
        if (orderedNames.isEmpty()) {
            return OFF_NAME;
        }
        if (currentName == null || OFF_NAME.equals(currentName) || !orderedNames.contains(currentName)) {
            return orderedNames.get(0);
        }
        int index = orderedNames.indexOf(currentName);
        if (index >= orderedNames.size() - 1) {
            return OFF_NAME;
        }
        return orderedNames.get(index + 1);
    }

    /**
     * Returns {@code base} when unused, otherwise {@code base (2)},
     * {@code base (3)}, and so on.
     */
    public static String uniqueName(String base, Collection<String> existing) {
        if (base == null || base.isBlank()) {
            base = "Profile";
        }
        if (!existing.contains(base)) {
            return base;
        }
        int n = 2;
        String candidate;
        do {
            candidate = base + " (" + n + ")";
            n++;
        } while (existing.contains(candidate));
        return candidate;
    }
}
