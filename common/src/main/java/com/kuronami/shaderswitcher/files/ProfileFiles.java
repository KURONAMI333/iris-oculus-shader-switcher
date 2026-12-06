package com.kuronami.shaderswitcher.files;

import com.kuronami.shaderswitcher.profile.Profile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Copies a pack option file ({@code <shaderpacks>/<pack>.txt}) into and out
 * of the profile snapshot directory ({@code config/shaderswitcher/profiles/}).
 */
public final class ProfileFiles {
    private ProfileFiles() {
    }

    /**
     * Whether {@code packName} is a plain pack name that stays inside the
     * shaderpacks directory. Names containing a path separator or {@code ..},
     * blank names, and names resolving outside {@code shaderpacksDir} (for
     * example a hand-edited {@code ../x} or a drive-relative name) are refused,
     * so a corrupt profile can never read or write outside that directory.
     */
    public static boolean isValidPackName(Path shaderpacksDir, String packName) {
        if (packName == null || packName.isBlank()) {
            return false;
        }
        if (packName.contains("/") || packName.contains("\\") || packName.contains("..")) {
            return false;
        }
        try {
            Path base = shaderpacksDir.toAbsolutePath().normalize();
            Path target = base.resolve(packName + ".txt").normalize();
            return base.equals(target.getParent());
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Snapshots the current option file of {@code packName} under the profile
     * name. Returns whether an option file existed and was copied.
     */
    public static boolean snapshot(Path shaderpacksDir, String packName, Path profilesDir, String profileName) throws IOException {
        if (!isValidPackName(shaderpacksDir, packName)) {
            return false;
        }
        Path source = shaderpacksDir.resolve(packName + ".txt");
        if (!Files.isRegularFile(source)) {
            return false;
        }
        Files.createDirectories(profilesDir);
        Files.copy(source, profilesDir.resolve(fileName(profileName) + ".txt"), StandardCopyOption.REPLACE_EXISTING);
        return true;
    }

    /**
     * Writes the profile snapshot back to {@code <shaderpacks>/<pack>.txt}.
     * A profile saved without an option file leaves the current option file
     * untouched, so switching never silently discards the player's settings.
     */
    public static void restore(Path shaderpacksDir, Path profilesDir, Profile profile) throws IOException {
        if (!isValidPackName(shaderpacksDir, profile.packName())) {
            return;
        }
        if (!profile.hasOverrides()) {
            return;
        }
        Path source = profilesDir.resolve(fileName(profile.name()) + ".txt");
        if (!Files.isRegularFile(source)) {
            return;
        }
        Path target = shaderpacksDir.resolve(profile.packName() + ".txt");
        Files.createDirectories(shaderpacksDir);
        Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
    }

    static String fileName(String profileName) {
        String cleaned = profileName.replace('/', '_').replace('\\', '_');
        return cleaned.isBlank() ? "_" : cleaned;
    }
}
