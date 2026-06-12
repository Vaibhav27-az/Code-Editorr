package com.javaplatform.holyai.client;

import com.javaplatform.holyai.memory.Message;
import java.util.List;

/**
 * Smart wrapper that tries the primary (online) provider first,
 * then automatically falls back to the secondary (local/offline) provider
 * if the primary is unavailable or returns an error.
 *
 * This enables Holy AI to work BOTH online (Gemini/Groq) AND locally (Ollama).
 */
public class HybridAIProvider implements AIProvider {

    private final AIProvider primary;    // Online: Gemini or Groq
    private final AIProvider secondary;  // Local: Ollama or built-in offline engine

    public HybridAIProvider(AIProvider primary, AIProvider secondary) {
        this.primary = primary;
        this.secondary = secondary;
    }

    @Override
    public String generateResponse(List<Message> messages) {
        System.out.println("[HybridAI] Attempting online provider...");
        String response = primary.generateResponse(messages);

        // If primary failed (error prefix or empty), use the local fallback
        if (response == null || response.isBlank()
                || response.startsWith("[ERROR]")
                || response.startsWith("⚠")) {
            System.out.println("[HybridAI] Online provider failed. Switching to local/offline fallback...");
            String localResponse = secondary.generateResponse(messages);
            return "⚠ Online AI unavailable — using local fallback:\n\n" + localResponse;
        }

        System.out.println("[HybridAI] Online provider responded successfully.");
        return response;
    }
}
