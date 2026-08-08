package com.javaplatform.holyai.client;

import com.javaplatform.holyai.memory.Message;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.List;

/**
 * AIProvider that calls the Google Gemini API (gemini-2.0-flash-lite).
 * Used by HolyAI when a gemini.api.key is present in config.properties
 * or in the Spring application.yml environment.
 *
 * Falls back gracefully: returns [ERROR] prefix so HybridAIProvider can
 * detect failure and switch to local/offline mode automatically.
 */
public class GeminiAIProvider implements AIProvider {

    private static final String GEMINI_URL =
            "https://generativelanguage.googleapis.com/v1beta/models/" +
            "gemini-2.0-flash-lite:generateContent?key=";

    private final String apiKey;

    public GeminiAIProvider(String apiKey) {
        this.apiKey = apiKey;
        System.out.println("[HolyAI] Online mode: Google Gemini API (gemini-2.0-flash-lite)");
    }

    @Override
    public String generateResponse(List<Message> messages) {
        try {
            return callGemini(messages);
        } catch (Exception e) {
            System.err.println("[GeminiAIProvider] Error: " + e.getMessage());
            return "[ERROR] Gemini unreachable: " + e.getMessage();
        }
    }

    private String callGemini(List<Message> messages) throws Exception {
        // Build a combined prompt from the conversation history
        StringBuilder systemCtx = new StringBuilder();
        StringBuilder conversation = new StringBuilder();

        for (Message m : messages) {
            switch (m.getRole()) {
                case "system":
                    systemCtx.append(m.getContent()).append("\n");
                    break;
                case "user":
                    conversation.append("User: ").append(m.getContent()).append("\n");
                    break;
                case "assistant":
                    conversation.append("Assistant: ").append(m.getContent()).append("\n");
                    break;
                default:
                    break;
            }
        }

        String fullPrompt = systemCtx.toString().trim();
        String conv = conversation.toString().trim();
        if (!conv.isEmpty()) {
            fullPrompt += (fullPrompt.isEmpty() ? "" : "\n\n") + conv;
        }
        if (fullPrompt.isEmpty()) {
            fullPrompt = "Hello";
        }

        // Build JSON body manually (no external JSON lib needed in v2 backend)
        // Escape the prompt for JSON safety
        String escapedPrompt = escapeJson(fullPrompt);
        String jsonBody = "{\"contents\":[{\"parts\":[{\"text\":\"" + escapedPrompt + "\"}]}]}";

        URL url = new URI(GEMINI_URL + apiKey).toURL();
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setDoOutput(true);

        // Retry up to 3 times on 429 rate-limit
        int[] retryDelays = {5000, 15000, 30000};
        for (int attempt = 0; attempt <= retryDelays.length; attempt++) {
            try (OutputStream os = conn.getOutputStream()) {
                os.write(jsonBody.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                os.flush();
            }

            int status = conn.getResponseCode();

            if (status == 200) {
                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                return extractGeminiText(sb.toString());

            } else if (status == 429 && attempt < retryDelays.length) {
                System.out.println("[GeminiAIProvider] Rate limited (429). Retrying in " + (retryDelays[attempt] / 1000) + "s...");
                Thread.sleep(retryDelays[attempt]);
                // Re-open connection for retry
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("POST");
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(30000);
                conn.setDoOutput(true);

            } else {
                BufferedReader errReader = new BufferedReader(new InputStreamReader(
                        conn.getErrorStream() != null ? conn.getErrorStream() : conn.getInputStream()));
                StringBuilder errBody = new StringBuilder();
                String errLine;
                while ((errLine = errReader.readLine()) != null) errBody.append(errLine);
                return "[ERROR] Gemini API HTTP " + status + ": " + errBody;
            }
        }
        return "[ERROR] Gemini rate limit exceeded after retries.";
    }

    /**
     * Extracts the text from a Gemini API JSON response.
     * Parses: candidates[0].content.parts[0].text
     */
    private String extractGeminiText(String json) {
        try {
            // Find "text":"<value>"
            String search = "\"text\":\"";
            int start = json.indexOf(search);
            if (start == -1) return "[ERROR] Unexpected Gemini response format";
            start += search.length();
            // Find the closing quote (not escaped)
            StringBuilder result = new StringBuilder();
            for (int i = start; i < json.length(); i++) {
                char c = json.charAt(i);
                if (c == '"' && json.charAt(i - 1) != '\\') break;
                if (c == '\\' && i + 1 < json.length()) {
                    char next = json.charAt(i + 1);
                    if (next == 'n') { result.append('\n'); i++; continue; }
                    if (next == 't') { result.append('\t'); i++; continue; }
                    if (next == '"') { result.append('"'); i++; continue; }
                    if (next == '\\') { result.append('\\'); i++; continue; }
                }
                result.append(c);
            }
            return result.toString();
        } catch (Exception e) {
            return json; // Return raw response as fallback
        }
    }

    /** Minimal JSON string escaping for the prompt. */
    private String escapeJson(String text) {
        return text
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }
}
