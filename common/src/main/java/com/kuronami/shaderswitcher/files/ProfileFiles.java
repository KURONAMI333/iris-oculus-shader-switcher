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
     * Snapshots the current option file of {@code packName} under the profile
     * name. Returns whether an option file existed and was copied.
     */
    public static boolean snapshot(Path shaderpacksDir, String packName, Path profilesDir, String profileName) throws IOException {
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
     * A profile saved without an option file removes the pack option file, so
     * the pack falls back to its default options.
     */
    public static void restore(Path shaderpacksDir, Path profilesDir, Profile profile) throws IOException {
        Path target = shaderpacksDir.resolve(profile.packName() + ".txt");
        if (!profile.hasOverrides()) {
            Files.deleteIfExists(target);
            return;
        }
        Path source = profilesDir.resolve(fileName(profile.name()) + ".txt");
        if (!Files.isRegularFile(source)) {
            return;
        }
        Files.createDirectories(shaderpacksDir);
        Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
    }

    static String fileName(String profileName) {
        String cleaned = profileName.replace('/', '_').replace('\\', '_');
        return cleaned.isBlank() ? "_" : cleaned;
    }
}
