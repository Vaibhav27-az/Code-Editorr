package com.javaplatform.holyai.client;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.Properties;

public class AIFactory {

    /**
     * Reads config.properties and returns the best available AIProvider.
     *
     * Priority:
     *  1. GeminiAIProvider  — when  gemini.api.key  is set (calls Google Gemini API)
     *  2. UniversalAIProvider — falls back to local Ollama / any OpenAI-compatible URL
     */
    public static AIProvider getConfiguredProvider() {
        Properties props = new Properties();
        try (FileInputStream in = new FileInputStream("config.properties")) {
            props.load(in);
        } catch (IOException e) {
            System.err.println("[AIFactory] Warning: config.properties not found. Using defaults.");
        }

        AIProvider primary;
        AIProvider secondary = new OfflineAIProvider();

        // 1. Try Gemini primary
        String geminiKey = props.getProperty("gemini.api.key", "").trim();
        if (!geminiKey.isEmpty() && !geminiKey.startsWith("YOUR")) {
            primary = new GeminiAIProvider(geminiKey);
        } else {
            // 2. Try Universal primary (Groq/Ollama)
            String url = props.getProperty("ai.url", "").trim();
            if (!url.isEmpty()) {
                String model          = props.getProperty("ai.model", "llama3").trim();
                String apiKey         = props.getProperty("ai.api_key", "").trim();
                String startupCommand = props.getProperty("ai.startup_command", "").trim();
                primary = new UniversalAIProvider(url, model, apiKey, startupCommand);
            } else {
                // No online configured, primary is secondary
                return secondary;
            }
        }

        // Return hybrid wrapper
        return new HybridAIProvider(primary, secondary);
    }
}
