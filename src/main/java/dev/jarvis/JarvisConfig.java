package dev.jarvis;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Lives in .minecraft/config/jarvis.json. Your API key stays on your computer only. */
public final class JarvisConfig {
    public static final String PLACEHOLDER = "PASTE_YOUR_KEY_HERE";

    public String geminiApiKey = PLACEHOLDER;
    public String model = "gemini-3.8-flash";
    /** GLFW key code. 59 = the key right of L on a US layout = Ñ on a Spanish keyboard. */
    public int pushToTalkKey = 59;
    public boolean speakAnswers = true;      // Windows only (built-in voice)
    public boolean sendGameContext = true;   // position, health, held item, etc.
    public int maxRecordSeconds = 30;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("jarvis.json");
    }

    public boolean hasKey() {
        return geminiApiKey != null && !geminiApiKey.isBlank() && !PLACEHOLDER.equals(geminiApiKey.trim());
    }

    public static JarvisConfig load() {
        Path p = path();
        try {
            if (Files.exists(p)) {
                JarvisConfig c = GSON.fromJson(Files.readString(p, StandardCharsets.UTF_8), JarvisConfig.class);
                if (c != null) {
                    if (c.model == null || c.model.isBlank()) c.model = "gemini-3.8-flash";
                    return c;
                }
            }
        } catch (Exception e) {
            System.err.println("[Jarvis] Could not read config, using defaults: " + e);
            return new JarvisConfig();
        }
        JarvisConfig fresh = new JarvisConfig();
        try {
            Files.createDirectories(p.getParent());
            Files.writeString(p, GSON.toJson(fresh), StandardCharsets.UTF_8);
        } catch (Exception e) {
            System.err.println("[Jarvis] Could not write default config: " + e);
        }
        return fresh;
    }
}
