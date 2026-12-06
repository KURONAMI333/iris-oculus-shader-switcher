package com.kuronami.shaderswitcher;

import com.kuronami.shaderswitcher.core.DimensionWatcher;
import com.kuronami.shaderswitcher.core.ThrottledLogger;
import com.kuronami.shaderswitcher.service.SwitcherService;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

public class ShaderSwitcher implements ClientModInitializer {
    private static final Logger LOG = LoggerFactory.getLogger(Constants.MOD_NAME);
    private static final ThrottledLogger TICK_ERRORS = new ThrottledLogger(LOG::warn);
    private static final String CATEGORY = "key.categories.shaderswitcher";

    private static final KeyMapping KEY_NEXT = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.shaderswitcher.next", GLFW.GLFW_KEY_I, CATEGORY));
    private static final KeyMapping KEY_SAVE = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.shaderswitcher.save", GLFW.GLFW_KEY_UNKNOWN, CATEGORY));
    private static final KeyMapping KEY_BIND = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.shaderswitcher.bind_dimension", GLFW.GLFW_KEY_UNKNOWN, CATEGORY));

    private final DimensionWatcher watcher = new DimensionWatcher();
    private SwitcherService service;

    @Override
    public void onInitializeClient() {
        initService();
        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
    }

    private void onClientTick(Minecraft mc) {
        if (service == null) {
            return;
        }
        try {
            while (KEY_NEXT.consumeClick()) {
                show(mc, service.pressNext());
            }
            while (KEY_SAVE.consumeClick()) {
                show(mc, service.pressSave());
            }
            while (KEY_BIND.consumeClick()) {
                String dimension = currentDimension(mc);
                if (dimension != null) {
                    show(mc, service.pressBindToDimension(dimension));
                }
            }
            String dimension = currentDimension(mc);
            boolean loading = mc.level == null || mc.getOverlay() != null;
            Optional<String> target = watcher.feed(dimension, mc.screen != null, loading,
                    service.dimensionRules(), service::currentProfileName);
            if (target.isPresent()) {
                show(mc, service.applyByName(target.get()));
            }
        } catch (IOException | RuntimeException e) {
            TICK_ERRORS.warn("Shader profile file operation failed", e);
        }
    }

    private void initService() {
        try {
            // Older Iris/Oculus builds live in another package (net.coderbot.iris);
            // the class check keeps the mod inactive there instead of crashing.
            Class.forName("net.irisshaders.iris.Iris", false, ShaderSwitcher.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            LOG.warn("Iris/Oculus not found; shader profile switching is disabled");
            return;
        }
        Path configDir = FabricLoader.getInstance().getConfigDir();
        service = new SwitcherService(new FabricIrisBridge(),
                configDir.resolve("shaderswitcher.json"),
                configDir.resolve("shaderswitcher").resolve("profiles"));
        try {
            service.load();
        } catch (IOException e) {
            LOG.warn("Failed to load shader switcher config", e);
        }
    }

    private static String currentDimension(Minecraft mc) {
        return mc.level == null ? null : mc.level.dimension().location().toString();
    }

    private static void show(Minecraft mc, SwitcherService.Label label) {
        if (mc.player == null) {
            return;
        }
        Component text = label.translatable()
                ? Component.translatable(label.text(), label.args().toArray())
                : Component.literal(label.text());
        mc.player.displayClientMessage(text, true);
    }
}
