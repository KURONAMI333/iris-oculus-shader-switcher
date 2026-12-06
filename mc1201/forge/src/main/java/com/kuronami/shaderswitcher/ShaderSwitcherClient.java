package com.kuronami.shaderswitcher;

import com.kuronami.shaderswitcher.core.DimensionWatcher;
import com.kuronami.shaderswitcher.core.ThrottledLogger;
import com.kuronami.shaderswitcher.service.SwitcherService;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

@Mod.EventBusSubscriber(modid = Constants.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ShaderSwitcherClient {
    private static final Logger LOG = LoggerFactory.getLogger(Constants.MOD_NAME);
    private static final ThrottledLogger TICK_ERRORS = new ThrottledLogger(LOG::warn);
    private static final String CATEGORY = "key.categories.shaderswitcher";

    private static final KeyMapping KEY_NEXT = new KeyMapping(
            "key.shaderswitcher.next", GLFW.GLFW_KEY_I, CATEGORY);
    private static final KeyMapping KEY_SAVE = new KeyMapping(
            "key.shaderswitcher.save", GLFW.GLFW_KEY_UNKNOWN, CATEGORY);
    private static final KeyMapping KEY_BIND = new KeyMapping(
            "key.shaderswitcher.bind_dimension", GLFW.GLFW_KEY_UNKNOWN, CATEGORY);

    private static final DimensionWatcher WATCHER = new DimensionWatcher();
    private static SwitcherService service;

    private ShaderSwitcherClient() {
    }

    @SubscribeEvent
    public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
        event.register(KEY_NEXT);
        event.register(KEY_SAVE);
        event.register(KEY_BIND);
        initService();
    }

    @Mod.EventBusSubscriber(modid = Constants.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class GameEvents {
        private GameEvents() {
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END || service == null) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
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
                Optional<String> target = WATCHER.feed(dimension, mc.screen != null, loading,
                        service.dimensionRules(), service::currentProfileName);
                if (target.isPresent()) {
                    show(mc, service.applyByName(target.get()));
                }
            } catch (IOException | RuntimeException e) {
                TICK_ERRORS.warn("Shader profile file operation failed", e);
            }
        }
    }

    private static void initService() {
        try {
            // Older Iris/Oculus builds live in another package (net.coderbot.iris);
            // the class check keeps the mod inactive there instead of crashing.
            Class.forName("net.irisshaders.iris.Iris", false, ShaderSwitcherClient.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            LOG.warn("Iris/Oculus not found; shader profile switching is disabled");
            return;
        }
        Path configDir = FMLPaths.CONFIGDIR.get();
        service = new SwitcherService(new ForgeIrisBridge(),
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
