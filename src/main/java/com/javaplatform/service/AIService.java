package com.javaplatform.service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.Properties;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Calls Google Gemini 1.5 Flash API to answer Java coding questions.
 * Falls back to offline rule-based hints if no API key is configured.
 *
 * Config: place a file named  config.properties  in the working directory:
 *   gemini.api.key=YOUR_KEY_HERE
 */
public class AIService {

        private static final String GEMINI_URL =
            "https://generativelanguage.googleapis.com/v1/models/" +
            "gemini-2.5-flash:generateContent?key=";

    private static final String SYSTEM_PROMPT =
            "You are a friendly Java programming tutor for beginners. " +
            "When given a question or Java code with an error, provide:\n" +
            "1. A clear explanation of what is wrong or what is being asked\n" +
            "2. A corrected/improved code snippet if relevant\n" +
            "3. Tips to avoid this mistake in future\n" +
            "Keep answers concise (under 300 words). Format code in plain text.";

    private static String apiKey = null;

    static {
        loadApiKey();
    }

    private static void loadApiKey() {
        // Priority: system property -> environment variable -> config.properties file
        try {
            String sys = System.getProperty("gemini.api.key");
            if (sys != null && !sys.isBlank()) {
                apiKey = sys.trim();
                System.out.println("[AIService] Gemini API key loaded from system property.");
                return;
            }
        } catch (SecurityException ignored) {
        }

        try {
            String env = System.getenv("GEMINI_API_KEY");
            if (env != null && !env.isBlank()) {
                apiKey = env.trim();
                System.out.println("[AIService] Gemini API key loaded from environment variable.");
                return;
            }
        } catch (SecurityException ignored) {
        }

        // Fallback: Try config.properties in working directory
        try {
            Path cfg = Paths.get("config.properties");
            if (Files.exists(cfg)) {
                Properties p = new Properties();
                p.load(Files.newBufferedReader(cfg));
                String k = p.getProperty("gemini.api.key", "").trim();
                if (!k.isBlank() && !k.startsWith("YOUR")) {
                    apiKey = k;
                    System.out.println("[AIService] Gemini API key loaded from config.properties.");
                }
            }
        } catch (Exception e) {
            System.out.println("[AIService] No config.properties found; using offline mode.");
        }
    }

    /**
     * Ask the AI a question, optionally with code context.
     * @param question The user's question
     * @param codeContext Optional Java code (may be empty)
     * @return AI answer or offline fallback
     */
    public static String ask(String question, String codeContext) {
        // Normalize inputs to avoid NullPointerExceptions
        String q = question == null ? "" : question;
        String code = codeContext == null ? "" : codeContext;

        if (apiKey == null || apiKey.isBlank()) {
            return offlineAnswer(q, code);
        }

        try {
            return callGemini(q, code);
        } catch (Exception e) {
            // Try one quick retry for transient network issues
            try {
                return callGemini(q, code);
            } catch (Exception retryEx) {
                String hint = describeNetworkError(retryEx);
                return "⚠ Could not reach AI: " + retryEx.getMessage() +
                       "\n" + hint +
                       "\n\n" + offlineAnswer(q, code);
            }
        }
    }

    private static String describeNetworkError(Exception e) {
        Throwable t = e;
        while (t != null) {
            String cname = t.getClass().getSimpleName();
            if (cname.contains("ConnectException") || cname.contains("ConnectTimeoutException")) {
                return "Hint: Connection refused — check your network, proxy, or firewall settings.";
            }
            if (cname.contains("UnknownHostException")) {
                return "Hint: DNS lookup failed — check your internet connection or DNS settings.";
            }
            if (cname.contains("SSLHandshakeException") || cname.contains("SSLException")) {
                return "Hint: TLS/SSL handshake failed — check JVM truststore or proxy performing TLS interception.";
            }
            t = t.getCause();
        }
        return "Hint: Check your internet connection, API key validity, and whether the Generative Language API is enabled for the key.";
    }

    // ── Gemini API call ──────────────────────────────────────────────────────

    private static String callGemini(String question, String code) throws Exception {
        String prompt = SYSTEM_PROMPT + "\n\nUser question: " + (question == null ? "" : question);
        if (code != null && !code.isBlank()) {
            prompt += "\n\nCode context:\n" + code;
        }

        JSONObject part    = new JSONObject().put("text", prompt);
        JSONObject content = new JSONObject().put("parts", new JSONArray().put(part));
        JSONObject body    = new JSONObject().put("contents", new JSONArray().put(content));

        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(GEMINI_URL + apiKey))
                .header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString(body.toString()))
                .timeout(Duration.ofSeconds(30))
                .build();

        HttpResponse<String> response = client.send(request, BodyHandlers.ofString());

        if (response.statusCode() == 200) {
            JSONObject json = new JSONObject(response.body());
            return json.getJSONArray("candidates")
                       .getJSONObject(0)
                       .getJSONObject("content")
                       .getJSONArray("parts")
                       .getJSONObject(0)
                       .getString("text");
        } else {
            return "API Error " + response.statusCode() + ": " + response.body();
        }
    }

    // ── Offline fallback ─────────────────────────────────────────────────────

    private static String offlineAnswer(String question, String code) {
        String q = question == null ? "" : question.toLowerCase();
        StringBuilder sb = new StringBuilder();
        sb.append("🤖 Offline Mode — Gemini API key not configured.\n");
        sb.append("(Add your key to config.properties to enable full AI)\n\n");

        // Error-based hints
        if (code != null && !code.isBlank()) {
            String hint = ErrorAnalyser.analyse(code);
            if (hint != null && !hint.isBlank()) {
                sb.append("Code Analysis:\n").append(hint).append("\n\n");
            }
        }

        // Keyword-based tips
        if (q.contains("null") || q.contains("npe")) {
            sb.append(ErrorAnalyser.analyse("NullPointerException"));
        } else if (q.contains("array") || q.contains("index")) {
            sb.append(ErrorAnalyser.analyse("ArrayIndexOutOfBoundsException"));
        } else if (q.contains("loop") || q.contains("for") || q.contains("while")) {
            sb.append("💡 Loop Tips:\n" +
                      "• for (int i = 0; i < arr.length; i++) — classic\n" +
                      "• for (String s : list) — enhanced for-each\n" +
                      "• while (condition) { ... break; } — add a break or progress to avoid infinite loops");
        } else if (q.contains("class") || q.contains("object")) {
            sb.append("💡 OOP Tips:\n" +
                      "• A class is a blueprint; an object is an instance\n" +
                      "• Constructor: public ClassName(params) { ... }\n" +
                      "• Use  this.field = field;  to avoid shadowing");
        } else if (q.contains("exception") || q.contains("error") || q.contains("catch")) {
            sb.append("💡 Exception Handling:\n" +
                      "• try { } catch (ExceptionType e) { } finally { }\n" +
                      "• Print details: e.getMessage() or e.printStackTrace()\n" +
                      "• Specific exceptions before general ones");
        } else {
            sb.append("💡 General Java Tip:\n" +
                      "• Read the error line number carefully\n" +
                      "• Add System.out.println() to trace values\n" +
                      "• Break the problem into smaller methods\n" +
                      "• Configure your Gemini API key for full AI-powered help!");
        }
        return sb.toString();
    }

    /** Allow runtime key update from the UI settings panel. */
    public static void setApiKey(String key) {
        apiKey = key;
    }

    /**
     * Lightweight health check: lists available models to verify key/connectivity.
     * Returns a short human-friendly status.
     */
    public static String ping() {
        if (apiKey == null || apiKey.isBlank()) return "No API key configured.";
        try {
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create("https://generativelanguage.googleapis.com/v1/models?key=" + apiKey))
                    .timeout(Duration.ofSeconds(15))
                    .GET()
                    .build();
            HttpResponse<String> resp = client.send(req, BodyHandlers.ofString());
            if (resp.statusCode() == 200) {
                JSONObject json = new JSONObject(resp.body());
                int count = json.has("models") ? json.getJSONArray("models").length() : 0;
                return "OK — reachable. Available models: " + count;
            } else {
                return "API Error " + resp.statusCode() + ": " + resp.body();
            }
        } catch (Exception e) {
            return "Exception: " + e.getClass().getSimpleName() + " - " + e.getMessage();
        }
    }

    public static boolean hasApiKey() { return apiKey != null && !apiKey.isBlank(); }
}
