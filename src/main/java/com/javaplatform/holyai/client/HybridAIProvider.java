package com.javaplatform.holyai.client;

import com.javaplatform.holyai.memory.Message;
import java.util.List;

/**
 * Smart wrapper that manages both Online and Local AI providers.
 * Tries the primary (online) provider first; falls back to the secondary (local)
 * provider if the primary results in an error or is unavailable.
 */
public class HybridAIProvider implements AIProvider {
    private final AIProvider primary;
    private final AIProvider secondary;

    public HybridAIProvider(AIProvider primary, AIProvider secondary) {
        this.primary = primary;
        this.secondary = secondary;
    }

    @Override
    public String generateResponse(List<Message> messages) {
        String response = primary.generateResponse(messages);
        
        // If primary failed (started with [ERROR] or ⚠), use the built-in local fallback
        if (response == null || response.startsWith("[ERROR]") || response.startsWith("⚠")) {
            System.out.println("[HybridAI] Online failed, falling back to local...");
            String localResponse = secondary.generateResponse(messages);
            return "☁ (Online Offline) → 🏗 (Local Fallback):\n\n" + localResponse;
        }
        
        return response;
    }
}
