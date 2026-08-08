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

public class DiagnosticAI {
    private static final String GEMINI_URL = "https://generativelanguage.googleapis.com/v1/models/gemini-2.5-flash:generateContent?key=";

    public static void main(String[] args) {
        String key = loadKey();
        if (key == null || key.isBlank()) {
            System.out.println("No Gemini API key found in environment or config.properties.");
            System.exit(2);
        }
        System.out.println("Using Gemini key prefix: " + mask(key));
        if (args.length > 0 && "list".equalsIgnoreCase(args[0])) {
            // Call ListModels
            try {
                HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create("https://generativelanguage.googleapis.com/v1/models?key=" + key))
                        .timeout(Duration.ofSeconds(20))
                        .GET()
                        .build();
                HttpResponse<String> resp = client.send(req, BodyHandlers.ofString());
                System.out.println("HTTP " + resp.statusCode());
                System.out.println(resp.body());
            } catch (Exception e) {
                System.out.println("Exception: " + e.getClass().getSimpleName() + " - " + e.getMessage());
                e.printStackTrace(System.out);
            }
            return;
        }

        String prompt = "Test connectivity from DiagnosticAI: Say 'hello' briefly.";
        String body = "{\"contents\":[{\"parts\":[{\"text\":\"" + escapeJson(prompt) + "\"}]}]}";

        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(GEMINI_URL + key))
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(20))
                .POST(BodyPublishers.ofString(body))
                .build();
        try {
            HttpResponse<String> resp = client.send(req, BodyHandlers.ofString());
            System.out.println("HTTP " + resp.statusCode());
            System.out.println("Response body (truncated 200 chars):\n" + (resp.body() == null ? "" : resp.body().substring(0, Math.min(200, resp.body().length()))));
        } catch (Exception e) {
            System.out.println("Exception: " + e.getClass().getSimpleName() + " - " + e.getMessage());
            Throwable t = e;
            while (t != null) {
                String cname = t.getClass().getSimpleName();
                if (cname.contains("ConnectException") || cname.contains("ConnectTimeoutException")) {
                    System.out.println("Hint: Connection refused — check network/proxy/firewall.");
                    break;
                }
                if (cname.contains("UnknownHostException")) {
                    System.out.println("Hint: DNS lookup failed — check network/DNS.");
                    break;
                }
                if (cname.contains("SSLHandshakeException") || cname.contains("SSLException")) {
                    System.out.println("Hint: TLS handshake failed — check JVM truststore or proxy.");
                    break;
                }
                t = t.getCause();
            }
            e.printStackTrace(System.out);
        }
    }

    private static String loadKey() {
        try {
            String sys = System.getProperty("gemini.api.key");
            if (sys != null && !sys.isBlank()) return sys.trim();
        } catch (Exception ignored) {}
        try {
            String env = System.getenv("GEMINI_API_KEY");
            if (env != null && !env.isBlank()) return env.trim();
        } catch (Exception ignored) {}
        try {
            Path cfg = Paths.get("config.properties");
            if (Files.exists(cfg)) {
                Properties p = new Properties();
                p.load(Files.newBufferedReader(cfg));
                String k = p.getProperty("gemini.api.key", "");
                if (k != null && !k.isBlank()) return k.trim();
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static String mask(String k) {
        if (k == null) return "";
        if (k.length() <= 8) return "********";
        return k.substring(0,8) + "...";
    }

    private static String escapeJson(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
    }
}
