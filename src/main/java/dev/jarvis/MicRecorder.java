package dev.jarvis;

import javax.sound.sampled.*;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

/** Records the default microphone (16 kHz, 16-bit, mono) while you hold the key. */
final class MicRecorder {
    private static final AudioFormat FORMAT = new AudioFormat(16000f, 16, 1, true, false);
    private static final int MIN_BYTES = 16000 * 2 * 4 / 10; // 0.4 seconds

    private TargetDataLine line;
    private Thread thread;
    private ByteArrayOutputStream buf;
    private volatile boolean running;

    void start(int maxSeconds) throws LineUnavailableException {
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, FORMAT);
        if (!AudioSystem.isLineSupported(info)) {
            throw new LineUnavailableException("no microphone found");
        }
        line = (TargetDataLine) AudioSystem.getLine(info);
        line.open(FORMAT);
        line.start();
        buf = new ByteArrayOutputStream();
        running = true;
        final TargetDataLine l = line;
        final ByteArrayOutputStream b = buf;
        final int maxBytes = Math.max(1, maxSeconds) * 32000;
        thread = new Thread(() -> {
            byte[] chunk = new byte[3200];
            while (running) {
                int n = l.read(chunk, 0, chunk.length);
                if (n > 0) {
                    synchronized (b) { b.write(chunk, 0, n); }
                    if (b.size() >= maxBytes) break;
                } else if (n < 0) {
                    break;
                }
            }
        }, "jarvis-mic");
        thread.setDaemon(true);
        thread.start();
    }

    /** Stops recording and returns a WAV file as bytes, or null if it was too short. */
    byte[] stopAndGetWav() {
        running = false;
        byte[] pcm;
        try {
            if (line != null) line.stop();
            if (thread != null) thread.join(500);
        } catch (InterruptedException ignored) {
        } finally {
            if (line != null) line.close();
            line = null;
        }
        if (buf == null) return null;
        synchronized (buf) { pcm = buf.toByteArray(); }
        buf = null;
        if (pcm.length < MIN_BYTES) return null;
        try (AudioInputStream ais = new AudioInputStream(new ByteArrayInputStream(pcm), FORMAT, pcm.length / 2)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            AudioSystem.write(ais, AudioFileFormat.Type.WAVE, out);
            return out.toByteArray();
        } catch (Exception e) {
            return null;
        }
    }
}
