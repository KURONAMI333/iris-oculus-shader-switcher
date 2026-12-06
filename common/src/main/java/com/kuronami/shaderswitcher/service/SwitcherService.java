package com.kuronami.shaderswitcher.service;

import com.kuronami.shaderswitcher.core.ProfileLogic;
import com.kuronami.shaderswitcher.files.ProfileFiles;
import com.kuronami.shaderswitcher.iris.IrisBridge;
import com.kuronami.shaderswitcher.profile.Profile;
import com.kuronami.shaderswitcher.profile.ProfileStore;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;

/**
 * Orchestrates profile rotation, saving, dimension binding, and applying.
 * Loader code feeds it key presses and dimension observations and shows the
 * returned short label on the action bar.
 */
public final class SwitcherService {
    public static final String KEY_OFF = "message.shaderswitcher.off";
    public static final String KEY_NO_PACK = "message.shaderswitcher.no_pack";

    /** A short action-bar label: either a translation key or a literal name. */
    public record Label(boolean translatable, String text) {
        public static Label translation(String key) {
            return new Label(true, key);
        }

        public static Label literal(String text) {
            return new Label(false, text);
        }
    }

    private final IrisBridge bridge;
    private final Path storeFile;
    private final Path profilesDir;
    private ProfileStore store;
    private String lastAppliedProfileName;

    public SwitcherService(IrisBridge bridge, Path storeFile, Path profilesDir) {
        this.bridge = bridge;
        this.storeFile = storeFile;
        this.profilesDir = profilesDir;
        this.store = new ProfileStore();
    }

    public void load() throws IOException {
        store = ProfileStore.load(storeFile);
    }

    public ProfileStore store() {
        return store;
    }

    public Map<String, String> dimensionRules() {
        return store.dimensionRules();
    }

    /**
     * The profile name that appears to be applied right now: {@code "OFF"}
     * when shaders are disabled, the last profile this service applied when
     * it still matches the live pack, else the first profile using the live
     * pack, else {@code null}.
     */
    public String currentProfileName() {
        if (!bridge.shadersEnabled()) {
            return ProfileLogic.OFF_NAME;
        }
        String pack = bridge.currentPackName();
        if (pack == null) {
            return null;
        }
        if (lastAppliedProfileName != null && !ProfileLogic.OFF_NAME.equals(lastAppliedProfileName)) {
            Optional<Profile> last = store.profileByName(lastAppliedProfileName);
            if (last.isPresent() && last.get().packName().equals(pack) && last.get().enabled()) {
                return lastAppliedProfileName;
            }
        }
        for (Profile profile : store.profiles()) {
            if (profile.enabled() && profile.packName().equals(pack)) {
                return profile.name();
            }
        }
        return null;
    }

    /** Next key: rotate through saved profiles plus OFF, or toggle the live pack when none are saved. */
    public Label pressNext() throws IOException {
        if (store.profiles().isEmpty()) {
            return toggleCurrent();
        }
        String next = ProfileLogic.nextInRotation(store.profileNamesInOrder(), currentProfileName());
        return applyByName(next);
    }

    /** Save key: snapshot the live pack and its option file as a new profile. */
    public Label pressSave() throws IOException {
        String pack = bridge.currentPackName();
        if (pack == null || pack.isBlank()) {
            return Label.translation(KEY_NO_PACK);
        }
        String name = ProfileLogic.uniqueName(pack, store.profileNamesInOrder());
        boolean hasOverrides = ProfileFiles.snapshot(bridge.shaderpacksDirectory(), pack, profilesDir, name);
        store.addProfile(new Profile(name, pack, true, hasOverrides));
        store.save(storeFile);
        return Label.literal(name);
    }

    /** Bind key: register the current profile (OFF included) for the given dimension. */
    public Label pressBindToDimension(String dimensionId) throws IOException {
        String current = currentProfileName();
        if (current == null) {
            // Enabled with a pack that is not a saved profile: save it first so the rule has a target.
            current = pressSave().text();
            if (KEY_NO_PACK.equals(current)) {
                return Label.translation(KEY_NO_PACK);
            }
        }
        store.putRule(dimensionId, current);
        store.save(storeFile);
        return ProfileLogic.OFF_NAME.equals(current) ? Label.translation(KEY_OFF) : Label.literal(current);
    }

    /** Applies a profile by name, or OFF when the name is {@code "OFF"}. */
    public Label applyByName(String name) throws IOException {
        if (ProfileLogic.OFF_NAME.equals(name)) {
            bridge.applyOff();
            lastAppliedProfileName = ProfileLogic.OFF_NAME;
            return Label.translation(KEY_OFF);
        }
        Optional<Profile> profile = store.profileByName(name);
        if (profile.isEmpty()) {
            return Label.translation(KEY_NO_PACK);
        }
        ProfileFiles.restore(bridge.shaderpacksDirectory(), profilesDir, profile.get());
        bridge.apply(profile.get().packName(), profile.get().enabled());
        lastAppliedProfileName = name;
        return Label.literal(name);
    }

    private Label toggleCurrent() {
        if (bridge.shadersEnabled()) {
            bridge.applyOff();
            lastAppliedProfileName = ProfileLogic.OFF_NAME;
            return Label.translation(KEY_OFF);
        }
        String pack = bridge.currentPackName();
        if (pack == null || pack.isBlank()) {
            return Label.translation(KEY_NO_PACK);
        }
        bridge.apply(pack, true);
        lastAppliedProfileName = null;
        return Label.literal(pack);
    }
}
