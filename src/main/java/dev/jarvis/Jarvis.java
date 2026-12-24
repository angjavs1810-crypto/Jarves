package dev.jarvis;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Push-to-talk controller: hold the key, talk, release, get an answer in chat. */
public final class Jarvis {
    private static final MicRecorder MIC = new MicRecorder();
    private static final List<String[]> HISTORY = new ArrayList<>();
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "jarvis-net");
        t.setDaemon(true);
        return t;
    });

    private static JarvisConfig cfg = JarvisConfig.load();
    private static int ticks;
    private static boolean wasDown;
    private static boolean recording;
    private static volatile boolean busy;

    private Jarvis() {}

    public static void tick(MinecraftClient client) {
        if (client.player == null || client.getWindow() == null) return;

        if (++ticks % 100 == 0 && !recording) cfg = JarvisConfig.load(); // pick up edits to the config

        long window = client.getWindow().getHandle();
        boolean down = client.currentScreen == null
                && GLFW.glfwGetKey(window, cfg.pushToTalkKey) == GLFW.GLFW_PRESS;

        if (down && !wasDown) {
            start(client);
        } else if (!down && wasDown && recording) {
            stopAndSend(client);
        }
        wasDown = down;
    }

    private static void start(MinecraftClient client) {
        if (busy) {
            bar(client, "Jarvis is still thinking...");
            return;
        }
        cfg = JarvisConfig.load();
        if (!cfg.hasKey()) {
            chat(client, Text.literal("[Jarvis] Put your Gemini API key in config/jarvis.json (geminiApiKey), then try again.")
                    .formatted(Formatting.RED));
            return;
        }
        Speaker.stop();
        try {
            MIC.start(cfg.maxRecordSeconds);
            recording = true;
            bar(client, "Jarvis: listening... release to send");
        } catch (Exception e) {
            recording = false;
            chat(client, Text.literal("[Jarvis] Could not open the microphone: " + e.getMessage())
                    .formatted(Formatting.RED));
        }
    }

    private static void stopAndSend(MinecraftClient client) {
        recording = false;
        byte[] wav = MIC.stopAndGetWav();
        if (wav == null) {
            bar(client, "Jarvis: too short, hold the key while you talk");
            return;
        }
        final String context = cfg.sendGameContext ? gameContext(client) : "";
        final JarvisConfig config = cfg;
        busy = true;
        bar(client, "Jarvis: thinking...");

        POOL.submit(() -> {
            try {
                List<String[]> snapshot;
                synchronized (HISTORY) { snapshot = new ArrayList<>(HISTORY); }
                String reply = GeminiClient.ask(config, wav, context, snapshot);

                String heard = "";
                String answer = reply;
                if (reply.regionMatches(true, 0, "Heard:", 0, 6)) {
                    int nl = reply.indexOf('\n');
                    heard = (nl < 0 ? reply.substring(6) : reply.substring(6, nl)).trim();
                    answer = nl < 0 ? "" : reply.substring(nl + 1).trim();
                }
                answer = answer.replace("**", "").replace("*", "");
                if (answer.isEmpty()) answer = "I didn't catch that, try again.";

                synchronized (HISTORY) {
                    if (!heard.isEmpty()) {
                        HISTORY.add(new String[]{"user", heard});
                        HISTORY.add(new String[]{"model", answer});
                    }
                    while (HISTORY.size() > 12) HISTORY.remove(0);
                }

                final String h = heard;
                final String a = answer;
                client.execute(() -> {
                    if (!h.isEmpty()) {
                        chat(client, Text.literal("[You] " + h).formatted(Formatting.GRAY));
                    }
                    chat(client, Text.literal("[Jarvis] ").formatted(Formatting.AQUA)
                            .append(Text.literal(a).formatted(Formatting.WHITE)));
                });
                if (config.speakAnswers) Speaker.speak(a);
            } catch (Exception e) {
                final String msg = e.getMessage() == null ? e.toString() : e.getMessage();
                client.execute(() -> chat(client,
                        Text.literal("[Jarvis] " + msg).formatted(Formatting.RED)));
            } finally {
                busy = false;
            }
        });
    }

    private static String gameContext(MinecraftClient client) {
        try {
            ClientPlayerEntity p = client.player;
            BlockPos pos = p.getBlockPos();
            String dim = client.world.getRegistryKey().getValue().toString();
            return "[Game context: player " + p.getName().getString()
                    + " at " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ()
                    + " in " + dim
                    + ", health " + Math.round(p.getHealth())
                    + ", food " + p.getHungerManager().getFoodLevel()
                    + ", holding " + p.getMainHandStack().getName().getString()
                    + ", time of day " + (client.world.getTimeOfDay() % 24000) + "]";
        } catch (Exception e) {
            return "";
        }
    }

    private static void chat(MinecraftClient client, Text text) {
        if (client.player != null) client.player.sendMessage(text, false);
    }

    private static void bar(MinecraftClient client, String text) {
        if (client.player != null) client.player.sendMessage(Text.literal(text), true);
    }
}
