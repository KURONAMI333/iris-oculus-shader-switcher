package com.kuronami.shaderswitcher.iris;

import java.nio.file.Path;

/**
 * The small surface this mod needs from Iris/Oculus, implemented per loader
 * in a class that is only loaded when Iris/Oculus is present.
 */
public interface IrisBridge {
    /** The configured shader pack name, or {@code null} when none is selected. */
    String currentPackName();

    boolean shadersEnabled();

    Path shaderpacksDirectory();

    /** Applies a pack through the public Iris procedure. */
    void apply(String packName, boolean enabled);

    /** Disables shaders while keeping the configured pack name. */
    void applyOff();
}
