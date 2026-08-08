package com.javaplatform.holyai.client;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.Properties;

public class AIFactory {

    /**
     * Reads the config file and returns the universal AIProvider.
     */
    public static AIProvider getConfiguredProvider() {
        Properties props = new Properties();
        try (FileInputStream in = new FileInputStream("config.properties")) {
            props.load(in);
        } catch (IOException e) {
            System.err.println("Warning: config.properties not found. Using defaults.");
        }
        // If a Gemini key is present (env or config), prefer the Gemini provider
        String geminiKey = System.getenv("GEMINI_API_KEY");
        if (geminiKey == null || geminiKey.isBlank()) {
            geminiKey = props.getProperty("gemini.api.key", "").trim();
        }
        if (geminiKey != null && !geminiKey.isBlank()) {
            System.out.println("[AIFactory] Using GeminiAIProvider (key from env/config).");
            return new GeminiAIProvider(geminiKey);
        }

        String url = props.getProperty("ai.url", "http://localhost:11434/api/chat");
        String model = props.getProperty("ai.model", "phi3");
        String apiKey = props.getProperty("ai.api_key", "");
        String startupCommand = props.getProperty("ai.startup_command", "");

        return new UniversalAIProvider(url, model, apiKey, startupCommand);
    }
}
