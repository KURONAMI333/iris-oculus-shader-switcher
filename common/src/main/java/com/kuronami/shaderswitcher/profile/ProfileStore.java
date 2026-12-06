package com.kuronami.shaderswitcher.profile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The saved shader switcher state: profiles in rotation order and
 * dimension-to-profile rules, persisted as JSON.
 */
public final class ProfileStore {
    private final List<Profile> profiles = new ArrayList<>();
    private final Map<String, String> dimensionRules = new LinkedHashMap<>();
    private String lastAppliedProfileName;

    public List<Profile> profiles() {
        return List.copyOf(profiles);
    }

    public Map<String, String> dimensionRules() {
        return Map.copyOf(dimensionRules);
    }

    public List<String> profileNamesInOrder() {
        List<String> names = new ArrayList<>(profiles.size());
        for (Profile profile : profiles) {
            names.add(profile.name());
        }
        return names;
    }

    public Optional<Profile> profileByName(String name) {
        for (Profile profile : profiles) {
            if (profile.name().equals(name)) {
                return Optional.of(profile);
            }
        }
        return Optional.empty();
    }

    /** Adds a profile, replacing an existing one with the same name in place. */
    public void addProfile(Profile profile) {
        for (int i = 0; i < profiles.size(); i++) {
            if (profiles.get(i).name().equals(profile.name())) {
                profiles.set(i, profile);
                return;
            }
        }
        profiles.add(profile);
    }

    /** Registers or overwrites the rule for one dimension. */
    public void putRule(String dimensionId, String profileName) {
        dimensionRules.put(dimensionId, profileName);
    }

    public Optional<String> ruleFor(String dimensionId) {
        return Optional.ofNullable(dimensionRules.get(dimensionId));
    }

    /**
     * The profile applied most recently, persisted so that several profiles
     * sharing one pack stay distinguishable across restarts.
     */
    public String lastAppliedProfileName() {
        return lastAppliedProfileName;
    }

    public void setLastAppliedProfileName(String name) {
        this.lastAppliedProfileName = name;
    }

    public static ProfileStore load(Path file) throws IOException {
        ProfileStore store = new ProfileStore();
        if (!Files.isRegularFile(file)) {
            return store;
        }
        String text = Files.readString(file, StandardCharsets.UTF_8);
        if (text.isBlank()) {
            return store;
        }
        Object root;
        try {
            root = JsonCodec.parse(text);
        } catch (RuntimeException e) {
            // A hand-edited or truncated file must not stop startup: move it
            // aside as a .bak (overwriting any older backup) and continue empty.
            backupCorrupt(file);
            return store;
        }
        if (!(root instanceof Map<?, ?> map)) {
            // A syntactically valid but wrong root ("[]", "hello") is still a
            // hand-edit mistake: keep it as a .bak instead of overwriting it.
            backupCorrupt(file);
            return store;
        }
        Object profileList = map.get("profiles");
        if (profileList instanceof List<?> list) {
            for (Object entry : list) {
                if (entry instanceof Map<?, ?> p) {
                    String name = asString(p.get("name"));
                    String packName = asString(p.get("packName"));
                    if (name != null && packName != null) {
                        boolean enabled = asBoolean(p.get("enabled"), true);
                        boolean hasOverrides = asBoolean(p.get("hasOverrides"), false);
                        store.profiles.add(new Profile(name, packName, enabled, hasOverrides));
                    }
                }
            }
        }
        Object rules = map.get("dimensionRules");
        if (rules instanceof Map<?, ?> ruleMap) {
            for (Map.Entry<?, ?> rule : ruleMap.entrySet()) {
                String key = asString(rule.getKey());
                String value = asString(rule.getValue());
                if (key != null && value != null) {
                    store.dimensionRules.put(key, value);
                }
            }
        }
        store.lastAppliedProfileName = asString(map.get("lastAppliedProfileName"));
        return store;
    }

    private static void backupCorrupt(Path file) {
        Path backup = file.resolveSibling(file.getFileName() + ".bak");
        try {
            Files.move(file, backup, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException ignored) {
            // Best effort only; loading continues with an empty store either way.
        }
    }

    public void save(Path file) throws IOException {
        Path absolute = file.toAbsolutePath();
        Path parent = absolute.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temp = parent == null ? absolute : parent.resolve(absolute.getFileName() + ".tmp");
        Files.writeString(temp, JsonCodec.writeStore(this), StandardCharsets.UTF_8);
        try {
            Files.move(temp, absolute, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, absolute, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    List<Profile> rawProfiles() {
        return profiles;
    }

    Map<String, String> rawRules() {
        return dimensionRules;
    }

    private static String asString(Object value) {
        return value instanceof String s ? s : null;
    }

    private static boolean asBoolean(Object value, boolean fallback) {
        return value instanceof Boolean b ? b : fallback;
    }
}
