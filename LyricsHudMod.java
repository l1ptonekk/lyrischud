package pl.lyricshud;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import pl.lyricshud.core.Config;
import pl.lyricshud.core.LyricsClient;
import pl.lyricshud.core.MusicService;

import java.nio.file.Path;

public final class LyricsHudMod implements ClientModInitializer {
    public static Config config;
    public static MusicService music;
    public static KeyBinding menuKey;
    private static Path configFile;

    @Override
    public void onInitializeClient() {
        Path dir = FabricLoader.getInstance().getConfigDir();
        configFile = dir.resolve("lyricshud.json");
        config = Config.load(configFile);
        music = new MusicService(dir.resolve("lyricshud-media.ps1"), new LyricsClient());
        music.start();

        menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.lyricshud.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, "category.lyricshud"));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (menuKey.wasPressed()) {
                if (client.currentScreen == null) client.setScreen(new ConfigScreen());
            }
        });

        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (!config.enabled || client.options.hudHidden || client.getDebugHud().shouldShowDebugHud()) return;
            if (client.currentScreen instanceof ConfigScreen) return; // ekran rysuje własny podgląd
            HudRenderer.render(context, false);
        });

        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            saveConfig();
            music.stop();
        });
    }

    public static void saveConfig() {
        config.save(configFile);
    }
}
