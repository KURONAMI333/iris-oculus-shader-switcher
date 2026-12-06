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
     * when shaders are disabled, the last applied profile recorded in the
     * store (persisted across restarts) when it still matches the live pack,
     * else the first profile using the live pack, else {@code null}.
     */
    public String currentProfileName() {
        if (!bridge.shadersEnabled()) {
            return ProfileLogic.OFF_NAME;
        }
        String pack = bridge.currentPackName();
        if (pack == null) {
            return null;
        }
        String lastApplied = store.lastAppliedProfileName();
        if (lastApplied != null && !ProfileLogic.OFF_NAME.equals(lastApplied)) {
            Optional<Profile> last = store.profileByName(lastApplied);
            if (last.isPresent() && last.get().packName().equals(pack) && last.get().enabled()) {
                return lastApplied;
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
        // The just-saved profile is the applied one now; recording it keeps a
        // following Bind from picking an older profile of the same pack.
        store.setLastAppliedProfileName(name);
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
        writeBackCurrentProfile();
        if (ProfileLogic.OFF_NAME.equals(name)) {
            bridge.applyOff();
            store.setLastAppliedProfileName(ProfileLogic.OFF_NAME);
            store.save(storeFile);
            return Label.translation(KEY_OFF);
        }
        Optional<Profile> profile = store.profileByName(name);
        if (profile.isEmpty()) {
            return Label.translation(KEY_NO_PACK);
        }
        if (!ProfileFiles.isValidPackName(bridge.shaderpacksDirectory(), profile.get().packName())) {
            return Label.translation(KEY_NO_PACK);
        }
        ProfileFiles.restore(bridge.shaderpacksDirectory(), profilesDir, profile.get());
        bridge.apply(profile.get().packName(), profile.get().enabled());
        store.setLastAppliedProfileName(name);
        store.save(storeFile);
        return Label.literal(name);
    }

    /**
     * Before leaving the applied profile, snapshots the live option file back
     * into that profile, so changes made on the Iris screen survive the switch.
     * Switching from OFF writes nothing back: there is no profile to return to.
     */
    private void writeBackCurrentProfile() throws IOException {
        String current = currentProfileName();
        if (current == null || ProfileLogic.OFF_NAME.equals(current)) {
            return;
        }
        Optional<Profile> applied = store.profileByName(current);
        if (applied.isEmpty()) {
            return;
        }
        String livePack = bridge.currentPackName();
        if (livePack == null || !applied.get().packName().equals(livePack)) {
            return;
        }
        ProfileFiles.snapshot(bridge.shaderpacksDirectory(), livePack, profilesDir, current);
    }

    private Label toggleCurrent() throws IOException {
        if (bridge.shadersEnabled()) {
            bridge.applyOff();
            store.setLastAppliedProfileName(ProfileLogic.OFF_NAME);
            store.save(storeFile);
            return Label.translation(KEY_OFF);
        }
        String pack = bridge.currentPackName();
        if (pack == null || pack.isBlank()) {
            return Label.translation(KEY_NO_PACK);
        }
        bridge.apply(pack, true);
        store.setLastAppliedProfileName(null);
        store.save(storeFile);
        return Label.literal(pack);
    }
}
