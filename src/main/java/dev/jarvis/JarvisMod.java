package dev.jarvis;

import net.fabricmc.api.ClientModInitializer;

public class JarvisMod implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        // Creates config/jarvis.json on first launch so you can paste your key into it.
        JarvisConfig.load();
    }
}
