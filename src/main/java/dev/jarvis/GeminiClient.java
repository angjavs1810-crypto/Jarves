package dev.jarvis;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Base64;
import java.util.List;

/** Sends your recorded audio to the Gemini API and returns the text answer. */
final class GeminiClient {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();

    private static final String SYSTEM_PROMPT =
        "You are JARVIS, a witty, concise voice assistant living inside the player's Minecraft game "
        + "(Java Edition 1.21.11). The user's message is an audio recording of them speaking. "
        + "Reply in the language they speak. Strict format: the first line is 'Heard: ' followed by a short "
        + "transcription of what they said. Then a blank line. Then your answer in plain text: no markdown, "
        + "no asterisks, no bullet symbols, no emoji. Keep answers to 1 to 4 short sentences unless they ask "
        + "for detail. Help with Minecraft and with any other topic. When asked for your opinion, give an "
        + "honest opinion of your own and make clear it is your view. If game context is provided, use it only "
        + "when it is relevant. If the audio is silent or unintelligible, reply 'Heard: (nothing)' and ask "
        + "them to repeat.";

    /** history entries are {"user" | "model", text}. */
    static String ask(JarvisConfig cfg, byte[] wav, String gameContext, List<String[]> history) throws Exception {
        JsonObject body = new JsonObject();

        JsonObject sys = new JsonObject();
        JsonArray sysParts = new JsonArray();
        sysParts.add(textPart(SYSTEM_PROMPT));
        sys.add("parts", sysParts);
        body.add("systemInstruction", sys);

        JsonArray contents = new JsonArray();
        for (String[] turn : history) {
            JsonObject c = new JsonObject();
            c.addProperty("role", turn[0]);
            JsonArray parts = new JsonArray();
            parts.add(textPart(turn[1]));
            c.add("parts", parts);
            contents.add(c);
        }

        JsonObject current = new JsonObject();
        current.addProperty("role", "user");
        JsonArray parts = new JsonArray();
        JsonObject inline = new JsonObject();
        inline.addProperty("mimeType", "audio/wav");
        inline.addProperty("data", Base64.getEncoder().encodeToString(wav));
        JsonObject audioPart = new JsonObject();
        audioPart.add("inlineData", inline);
        parts.add(audioPart);
        if (gameContext != null && !gameContext.isBlank()) parts.add(textPart(gameContext));
        current.add("parts", parts);
        contents.add(current);
        body.add("contents", contents);

        JsonObject gen = new JsonObject();
        gen.addProperty("maxOutputTokens", 2048);
        body.add("generationConfig", gen);

        String model = cfg.model.startsWith("models/") ? cfg.model.substring(7) : cfg.model;
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent"))
                .timeout(Duration.ofSeconds(45))
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", cfg.geminiApiKey.trim())
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();

        HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) {
            throw new IOException("Gemini error " + res.statusCode() + ": " + errorMessage(res.body()));
        }

        JsonObject root = JsonParser.parseString(res.body()).getAsJsonObject();
        JsonArray cands = root.getAsJsonArray("candidates");
        if (cands == null || cands.isEmpty()) {
            throw new IOException("Gemini returned no answer (it may have been blocked).");
        }
        JsonObject content = cands.get(0).getAsJsonObject().getAsJsonObject("content");
        StringBuilder sb = new StringBuilder();
        if (content != null && content.has("parts")) {
            for (JsonElement p : content.getAsJsonArray("parts")) {
                JsonObject po = p.getAsJsonObject();
                if (po.has("text")) sb.append(po.get("text").getAsString());
            }
        }
        String text = sb.toString().trim();
        if (text.isEmpty()) throw new IOException("Gemini returned an empty answer.");
        return text;
    }

    private static JsonObject textPart(String text) {
        JsonObject o = new JsonObject();
        o.addProperty("text", text);
        return o;
    }

    private static String errorMessage(String body) {
        try {
            JsonObject e = JsonParser.parseString(body).getAsJsonObject().getAsJsonObject("error");
            if (e != null && e.has("message")) return e.get("message").getAsString();
        } catch (Exception ignored) {}
        return body.length() > 200 ? body.substring(0, 200) : body;
    }
}
