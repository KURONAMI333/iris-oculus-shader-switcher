package com.kuronami.shaderswitcher.files;

import com.kuronami.shaderswitcher.profile.Profile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.stream.Stream;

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
     * or left by a pack the player switched away from by hand) is copied to
     * {@code profiles/_backup/} before it is deleted or overwritten, so it is
     * not lost. The exception is an option file already byte-identical to
     * some profile's snapshot (for example the file a custom profile left
     * behind when the player passed through OFF on the way back to a
     * default-settings profile): those bytes are already kept as that
     * snapshot, so backing them up again would only grow duplicates.
     */
    public static void restore(Path shaderpacksDir, Path profilesDir, Profile profile, boolean optionFileManaged) throws IOException {
        if (!isValidPackName(shaderpacksDir, profile.packName())) {
            return;
        }
        Path target = shaderpacksDir.resolve(profile.packName() + ".txt");
        if (!profile.hasOverrides()) {
            if (Files.isRegularFile(target)) {
                if (!optionFileManaged && !hasMatchingSnapshot(target, profilesDir)) {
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
        if (Files.isRegularFile(target) && !optionFileManaged && !hasMatchingSnapshot(target, profilesDir)) {
            backup(shaderpacksDir, profilesDir, profile.packName());
        }
        Files.createDirectories(shaderpacksDir);
        Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
    }

    /**
     * Moves the snapshot of {@code profileName} to {@code profiles/_backup/},
     * used when its pack no longer has an option file (Iris deleted it
     * because every value is back at the default). The snapshot is kept as a
     * backup instead of being deleted outright. A missing snapshot is not an
     * error and creates nothing.
     */
    public static void discardSnapshot(Path profilesDir, String profileName) throws IOException {
        Path source = profilesDir.resolve(fileName(profileName) + ".txt");
        if (!Files.isRegularFile(source)) {
            return;
        }
        Path backupDir = profilesDir.resolve(BACKUP_DIR);
        Files.createDirectories(backupDir);
        Files.move(source, uniqueBackupTarget(backupDir, source.getFileName().toString()));
    }

    /**
     * Copies the live option file to {@code profiles/_backup/<pack>.txt},
     * adding a timestamp to the file name when an older backup exists.
     */
    private static void backup(Path shaderpacksDir, Path profilesDir, String packName) throws IOException {
        backupFile(shaderpacksDir.resolve(packName + ".txt"), profilesDir, packName + ".txt");
    }

    private static void backupFile(Path source, Path profilesDir, String fileName) throws IOException {
        Path backupDir = profilesDir.resolve(BACKUP_DIR);
        Files.createDirectories(backupDir);
        Files.copy(source, uniqueBackupTarget(backupDir, fileName), StandardCopyOption.REPLACE_EXISTING);
    }

    /**
     * The path {@code fileName} would take under {@code backupDir}: the plain
     * name while it is free, otherwise a timestamped variant.
     */
    private static Path uniqueBackupTarget(Path backupDir, String fileName) {
        Path target = backupDir.resolve(fileName);
        if (!Files.exists(target)) {
            return target;
        }
        String stem = fileName.endsWith(".txt") ? fileName.substring(0, fileName.length() - 4) : fileName;
        String stamp = BACKUP_STAMP.format(LocalDateTime.now());
        target = backupDir.resolve(stem + "-" + stamp + ".txt");
        for (int n = 2; Files.exists(target); n++) {
            target = backupDir.resolve(stem + "-" + stamp + "-" + n + ".txt");
        }
        return target;
    }

    /**
     * Whether {@code target} is byte-identical to the snapshot of any profile
     * kept directly under {@code profilesDir}. Such an option file is already
     * preserved as that snapshot, wherever the player is in the rotation, so
     * it needs no backup of its own. Files under {@code _backup/} do not
     * count: they are no longer any profile's snapshot.
     */
    private static boolean hasMatchingSnapshot(Path target, Path profilesDir) throws IOException {
        if (!Files.isDirectory(profilesDir)) {
            return false;
        }
        try (Stream<Path> entries = Files.list(profilesDir)) {
            for (Path candidate : entries
                    .filter(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(".txt"))
                    .toList()) {
                if (Files.mismatch(target, candidate) == -1L) {
                    return true;
                }
            }
        }
        return false;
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
