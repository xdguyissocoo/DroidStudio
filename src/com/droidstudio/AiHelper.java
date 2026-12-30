package com.droidstudio;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * AI assistant client for DroidStudio.
 * Supports OpenAI-compatible APIs (OpenAI, OpenRouter, Groq, Ollama, ...) and
 * Google Gemini. API keys are stored only in private app SharedPreferences and
 * sent exclusively to the endpoint chosen by the user.
 */
public final class AiHelper {

    public static final int PROVIDER_OPENAI = 0;
    public static final int PROVIDER_GEMINI = 1;
    public static final int PROVIDER_OPENROUTER = 2;
    public static final int PROVIDER_GROQ = 3;

    private static final String PREFS = "droidstudio_ai";
    private static final Pattern FILE_BLOCK = Pattern.compile(
            "```(?:file:|filename:|path:|java:|xml:|dart:|html:|css:|js:)?\\s*([^\\n`]+\\.[a-zA-Z0-9]+)\\s*\\n([\\s\\S]*?)```",
            Pattern.CASE_INSENSITIVE);

    private AiHelper() {}

    /* ---------- Settings persistence ---------- */

    public static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String getKey(Context ctx) { return prefs(ctx).getString("key", ""); }
    public static String getBaseUrl(Context ctx) { return prefs(ctx).getString("url", ""); }
    public static String getModel(Context ctx) { return prefs(ctx).getString("model", ""); }
    public static int getProvider(Context ctx) { return prefs(ctx).getInt("provider", PROVIDER_OPENAI); }

    public static void saveSettings(Context ctx, int provider, String key, String url, String model) {
        prefs(ctx).edit()
                .putInt("provider", provider)
                .putString("key", key.trim())
                .putString("url", url.trim())
                .putString("model", model.trim())
                .apply();
    }

    public static String defaultUrl(int provider) {
        switch (provider) {
            case PROVIDER_OPENROUTER: return "https://openrouter.ai/api/v1";
            case PROVIDER_GROQ: return "https://api.groq.com/openai/v1";
            case PROVIDER_GEMINI: return "https://generativelanguage.googleapis.com/v1beta";
            default: return "https://api.openai.com/v1";
        }
    }

    public static String defaultModel(int provider) {
        switch (provider) {
            case PROVIDER_OPENROUTER: return "openai/gpt-4o-mini";
            case PROVIDER_GROQ: return "llama-3.3-70b-versatile";
            case PROVIDER_GEMINI: return "gemini-2.5-flash";
            default: return "gpt-4o-mini";
        }
    }

    /* ---------- API call ---------- */

    public static String callApi(int provider, String baseUrl, String apiKey, String model,
                                 String systemPrompt, String userPrompt) throws Exception {
        if (apiKey == null || apiKey.trim().isEmpty()) {
            throw new IllegalStateException("Add your API key in the AI tab first.");
        }
        String urlStr = (baseUrl == null || baseUrl.trim().isEmpty()) ? defaultUrl(provider) : baseUrl.trim();
        while (urlStr.endsWith("/")) urlStr = urlStr.substring(0, urlStr.length() - 1);
        String mdl = (model == null || model.trim().isEmpty()) ? defaultModel(provider) : model.trim();

        HttpURLConnection conn;
        String body;
        if (provider == PROVIDER_GEMINI) {
            String endpoint = urlStr + "/models/" + mdl + ":generateContent?key=" + encode(apiKey.trim());
            conn = (HttpURLConnection) new URL(endpoint).openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            JSONObject content = new JSONObject();
            content.put("role", "user");
            JSONArray parts = new JSONArray();
            parts.put(new JSONObject().put("text", systemPrompt + "\n\n" + userPrompt));
            content.put("parts", parts);
            JSONObject root = new JSONObject();
            root.put("contents", new JSONArray().put(content));
            root.put("generationConfig", new JSONObject().put("temperature", 0.2));
            body = root.toString();
        } else {
            String endpoint = urlStr.endsWith("/chat/completions") ? urlStr : urlStr + "/chat/completions";
            conn = (HttpURLConnection) new URL(endpoint).openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Authorization", "Bearer " + apiKey.trim());
            if (provider == PROVIDER_OPENROUTER) {
                conn.setRequestProperty("HTTP-Referer", "https://github.com/xdguyissocoo/DroidStudio");
                conn.setRequestProperty("X-Title", "DroidStudio");
            }
            JSONArray messages = new JSONArray();
            messages.put(new JSONObject().put("role", "system").put("content", systemPrompt));
            messages.put(new JSONObject().put("role", "user").put("content", userPrompt));
            JSONObject root = new JSONObject();
            root.put("model", mdl);
            root.put("messages", messages);
            root.put("temperature", 0.2);
            body = root.toString();
        }

        conn.setConnectTimeout(15000);
        conn.setReadTimeout(180000);
        conn.setDoOutput(true);
        OutputStream os = conn.getOutputStream();
        os.write(body.getBytes(StandardCharsets.UTF_8));
        os.close();

        int code = conn.getResponseCode();
        InputStream stream = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        String raw = stream == null ? "" : readAll(stream);
        conn.disconnect();

        if (code >= 400) {
            String detail = raw;
            try {
                JSONObject err = new JSONObject(raw);
                if (err.has("error")) {
                    Object e = err.get("error");
                    detail = e instanceof JSONObject ? ((JSONObject) e).optString("message", raw) : String.valueOf(e);
                }
            } catch (Exception ignored) {}
            if (detail.length() > 400) detail = detail.substring(0, 400);
            throw new IllegalStateException("HTTP " + code + ": " + detail);
        }

        JSONObject json = new JSONObject(raw);
        if (provider == PROVIDER_GEMINI) {
            JSONArray candidates = json.optJSONArray("candidates");
            if (candidates == null || candidates.length() == 0) throw new IllegalStateException("Empty Gemini response");
            JSONArray parts = candidates.getJSONObject(0).optJSONObject("content").optJSONArray("parts");
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < parts.length(); i++) sb.append(parts.getJSONObject(i).optString("text", ""));
            return sb.toString();
        }
        JSONArray choices = json.optJSONArray("choices");
        if (choices == null || choices.length() == 0) throw new IllegalStateException("Empty API response");
        return choices.getJSONObject(0).optJSONObject("message").optString("content", "");
    }

    /* ---------- Apply AI-generated project files ---------- */

    /** Writes every ```file:relative/path block found in the AI response. */
    public static List<String> applyFiles(File project, String response) throws Exception {
        List<String> written = new ArrayList<String>();
        if (response == null || project == null) return written;
        Matcher m = FILE_BLOCK.matcher(response);
        while (m.find()) {
            String rel = m.group(1).trim();
            String content = m.group(2);
            if (rel.startsWith("./")) rel = rel.substring(2);
            if (rel.startsWith("/") || rel.contains("..") || rel.contains("\\")) continue;
            if (rel.length() > 180) continue;
            File out = new File(project, rel);
            if (!out.getCanonicalPath().startsWith(project.getCanonicalPath() + File.separator)) continue;
            if (out.getParentFile() != null) out.getParentFile().mkdirs();
            FileOutputStream fos = new FileOutputStream(out);
            fos.write(content.replace("\r\n", "\n").getBytes(StandardCharsets.UTF_8));
            fos.close();
            written.add(rel);
        }
        return written;
    }

    /* ---------- Helpers ---------- */

    private static String encode(String s) throws Exception {
        return java.net.URLEncoder.encode(s, "UTF-8");
    }

    private static String readAll(InputStream in) throws Exception {
        BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line).append('\n');
        br.close();
        return sb.toString();
    }
}
