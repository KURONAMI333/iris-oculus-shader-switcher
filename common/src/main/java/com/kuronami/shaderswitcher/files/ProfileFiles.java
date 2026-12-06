package com.kuronami.shaderswitcher.files;

import com.kuronami.shaderswitcher.profile.Profile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Copies a pack option file ({@code <shaderpacks>/<pack>.txt}) into and out
 * of the profile snapshot directory ({@code config/shaderswitcher/profiles/}).
 */
public final class ProfileFiles {
    private static final String BACKUP_DIR = "_backup";
    private static final DateTimeFormatter BACKUP_STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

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
     * Makes the option file of {@code profile.packName()} match the profile.
     *
     * <p>A profile with overrides gets its snapshot copied back. A profile
     * saved as the pack's default settings ({@code hasOverrides == false}) has
     * no snapshot, and Iris/Oculus only falls back to every default value when
     * {@code <pack>.txt} is absent, so the live option file is deleted.
     *
     * <p>An option file that no profile owns ({@code optionFileManaged ==
     * false}: settings made without ever applying that pack through this mod,
     * or left by a pack the player switched away from by hand) is moved to
     * {@code profiles/_backup/} before it is deleted, so it is not lost.
     */
    public static void restore(Path shaderpacksDir, Path profilesDir, Profile profile, boolean optionFileManaged) throws IOException {
        if (!isValidPackName(shaderpacksDir, profile.packName())) {
            return;
        }
        Path target = shaderpacksDir.resolve(profile.packName() + ".txt");
        if (!profile.hasOverrides()) {
            if (Files.isRegularFile(target)) {
                if (!optionFileManaged) {
                    backup(shaderpacksDir, profilesDir, profile.packName());
                }
                Files.delete(target);
            }
            return;
        }
        Path source = profilesDir.resolve(fileName(profile.name()) + ".txt");
        if (!Files.isRegularFile(source)) {
            return;
        }
        Files.createDirectories(shaderpacksDir);
        Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
    }

    /**
     * Removes the snapshot of {@code profileName}, used when its pack no longer
     * has an option file (Iris deleted it because every value is back at the
     * default). A missing snapshot is not an error.
     */
    public static void discardSnapshot(Path profilesDir, String profileName) throws IOException {
        Files.deleteIfExists(profilesDir.resolve(fileName(profileName) + ".txt"));
    }

    /**
     * Copies the live option file to {@code profiles/_backup/<pack>.txt},
     * adding a timestamp to the file name when an older backup exists.
     */
    private static void backup(Path shaderpacksDir, Path profilesDir, String packName) throws IOException {
        Path source = shaderpacksDir.resolve(packName + ".txt");
        Path backupDir = profilesDir.resolve(BACKUP_DIR);
        Files.createDirectories(backupDir);
        Path target = backupDir.resolve(packName + ".txt");
        if (Files.exists(target)) {
            String stamp = BACKUP_STAMP.format(LocalDateTime.now());
            target = backupDir.resolve(packName + "-" + stamp + ".txt");
            for (int n = 2; Files.exists(target); n++) {
                target = backupDir.resolve(packName + "-" + stamp + "-" + n + ".txt");
            }
        }
        Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
    }

    /**
     * The snapshot file name for a profile. Characters that Windows forbids in
     * file names, and a trailing dot or space, become {@code _}: a hand-edited
     * profile named {@code Nether: Dark} must not throw on Windows.
     */
    public static String fileName(String profileName) {
        String cleaned = profileName.replaceAll("[<>:\"/\\\\|?*]", "_").replaceAll("[. ]+$", "_");
        return cleaned.isBlank() ? "_" : cleaned;
    }
}
