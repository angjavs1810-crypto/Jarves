package dev.jarvis;

/** Reads answers out loud with Windows' built-in voice. Does nothing on other systems. */
final class Speaker {
    private static Process current;

    static synchronized void speak(String text) {
        if (!System.getProperty("os.name", "").toLowerCase().contains("win")) return;
        stop();
        final String t = text.length() > 700 ? text.substring(0, 700) : text;
        try {
            ProcessBuilder pb = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-Command",
                "Add-Type -AssemblyName System.Speech; "
                + "$s = New-Object System.Speech.Synthesis.SpeechSynthesizer; $s.Speak($env:JARVIS_TEXT)");
            pb.environment().put("JARVIS_TEXT", t); // passed via env var so the text can't run as a command
            pb.redirectErrorStream(true);
            pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            current = pb.start();
        } catch (Exception ignored) {
        }
    }

    static synchronized void stop() {
        if (current != null && current.isAlive()) current.destroyForcibly();
        current = null;
    }
}
