package com.javaplatform.holyai.client;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.util.List;
import com.javaplatform.holyai.memory.Message;

public class UniversalAIProvider implements AIProvider {
    private String urlStr;
    private String model;
    private String apiKey;
    private String startupCommand;

    public UniversalAIProvider(String url, String model, String apiKey, String startupCommand) {
        this.urlStr = url;
        this.model = model;
        this.apiKey = apiKey;
        this.startupCommand = startupCommand;
    }

    @Override
    public String generateResponse(List<Message> messages) {
        try {
            return sendHttpRequest(messages);
        } catch (ConnectException e) {
            if (startupCommand != null && !startupCommand.trim().isEmpty()) {
                System.out.println("Connection failed. Attempting to start local AI provider using: " + startupCommand);
                try {
                    ProcessBuilder pb = new ProcessBuilder(startupCommand.split(" "));
                    pb.start();
                    System.out.println("Waiting 5 seconds for the AI provider to start up...");
                    Thread.sleep(5000);
                    
                    return sendHttpRequest(messages);
                } catch (Exception retryException) {
                    return "[ERROR] Failed to auto-start the local AI provider: " + retryException.getMessage();
                }
            } else {
                return "[ERROR] Connection refused. The AI provider is unreachable.";
            }
        } catch (Exception e) {
            return "[ERROR] " + e.getMessage();
        }
    }

    private String sendHttpRequest(List<Message> messages) throws Exception {
        URL url = new URI(urlStr).toURL();
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/json");
        
        if (apiKey != null && !apiKey.trim().isEmpty()) {
            conn.setRequestProperty("Authorization", "Bearer " + apiKey);
        }
        
        conn.setDoOutput(true);

        // Build request body using org.json to guarantee correct escaping
        org.json.JSONArray msgArray = new org.json.JSONArray();
        for (Message m : messages) {
            org.json.JSONObject msgObj = new org.json.JSONObject();
            msgObj.put("role", m.getRole());
            msgObj.put("content", m.getContent());
            msgArray.put(msgObj);
        }
        org.json.JSONObject requestBody = new org.json.JSONObject();
        requestBody.put("model", model);
        requestBody.put("messages", msgArray);

        OutputStream os = conn.getOutputStream();
        os.write(requestBody.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        os.flush();

        int statusCode = conn.getResponseCode();
        if (statusCode != 200) {
            // Read error body for proper diagnosis
            java.io.InputStream errStream = conn.getErrorStream();
            if (errStream != null) {
                BufferedReader errReader = new BufferedReader(new InputStreamReader(errStream));
                StringBuilder errBody = new StringBuilder();
                String errLine;
                while ((errLine = errReader.readLine()) != null) errBody.append(errLine);
                return "[ERROR] HTTP " + statusCode + ": " + errBody;
            }
            return "[ERROR] HTTP " + statusCode;
        }

        BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
        StringBuilder response = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) {
            response.append(line).append("\n");
        }

        // Parse OpenAI-compatible response format
        try {
            org.json.JSONObject responseJson = new org.json.JSONObject(response.toString().trim());
            return responseJson.getJSONArray("choices")
                       .getJSONObject(0)
                       .getJSONObject("message")
                       .getString("content");
        } catch (Exception parseEx) {
            // Fallback: return raw response if parsing fails
            return response.toString();
        }
    }
}
