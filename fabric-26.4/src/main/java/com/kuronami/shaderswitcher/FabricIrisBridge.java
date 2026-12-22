package com.kuronami.shaderswitcher;

import com.kuronami.shaderswitcher.iris.IrisBridge;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.api.v0.IrisApi;

import java.nio.file.Path;

/**
 * Iris/Oculus access for Fabric. Only loaded after the Iris class was
 * found on the classpath.
 */
final class FabricIrisBridge implements IrisBridge {
    @Override
    public String currentPackName() {
        String name = Iris.getIrisConfig().getShaderPackName().orElse(null);
        if (name == null || name.isEmpty() || "(internal)".equals(name)) {
            return null;
        }
        return name;
    }

    @Override
    public boolean shadersEnabled() {
        return Iris.getIrisConfig().areShadersEnabled();
    }

    @Override
    public Path shaderpacksDirectory() {
        return Iris.getShaderpacksDirectory();
    }

    @Override
    public void apply(String packName, boolean enabled) {
        Iris.clearShaderPackOptionQueue();
        Iris.getIrisConfig().setShaderPackName(packName);
        IrisApi.getInstance().getConfig().setShadersEnabledAndApply(enabled);
    }

    @Override
    public void applyOff() {
        Iris.clearShaderPackOptionQueue();
        IrisApi.getInstance().getConfig().setShadersEnabledAndApply(false);
    }
}
