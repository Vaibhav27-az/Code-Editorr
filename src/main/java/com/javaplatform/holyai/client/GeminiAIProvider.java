package com.javaplatform.holyai.client;

import com.javaplatform.holyai.memory.Message;
import com.javaplatform.service.AIService;

import java.util.List;

/**
 * An AIProvider implementation that delegates to the Google Gemini API
 * via AIService. Used by HolyAI (AICodeAssistant) when a gemini.api.key
 * is present in config.properties.
 */
public class GeminiAIProvider implements AIProvider {

    public GeminiAIProvider(String apiKey) {
        // Push the key into AIService so it is live immediately,
        // even if the app was started before the key was saved.
        AIService.setApiKey(apiKey);
    }

    @Override
    public String generateResponse(List<Message> messages) {
        // Build a combined prompt from all non-system messages
        StringBuilder question = new StringBuilder();
        StringBuilder systemCtx = new StringBuilder();

        for (Message m : messages) {
            switch (m.getRole()) {
                case "system":
                    systemCtx.append(m.getContent()).append("\n");
                    break;
                case "user":
                    question.append(m.getContent()).append("\n");
                    break;
                default:
                    break;
            }
        }

        String q = question.toString().trim();
        if (q.isEmpty()) {
            q = "Hello";
        }

        // Pass system context as "code context" so Gemini has full background
        return AIService.ask(q, systemCtx.toString().trim());
    }
}
