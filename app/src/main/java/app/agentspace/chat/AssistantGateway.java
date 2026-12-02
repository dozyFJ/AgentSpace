package app.agentspace.chat;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.ArrayList;
import java.util.Collections;

import javax.net.ssl.HttpsURLConnection;

final class AssistantGateway {
    enum Provider {
        OPENROUTER("OpenRouter", "https://openrouter.ai/api/v1"),
        OPENAI("OpenAI", "https://api.openai.com/v1");

        final String label;
        final String base;

        Provider(String label, String base) {
            this.label = label;
            this.base = base;
        }

        String endpoint() {
            return base + "/chat/completions";
        }
    }
    static final String FREE_ROUTER = "openrouter/free";
    private static final int MAX_RESPONSE = 128 * 1024;
    private static final int MAX_TURNS = 12;

    static final class Message {
        final boolean outgoing;
        final String text;

        Message(boolean outgoing, String text) {
            this.outgoing = outgoing;
            this.text = text;
        }
    }

    private AssistantGateway() {}

    static URI endpoint(String value) {
        URI uri = URI.create(value.trim());
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                || uri.getUserInfo() != null || uri.getFragment() != null || uri.getRawQuery() != null) {
            throw new IllegalArgumentException("Expected an HTTPS endpoint without credentials or query");
        }
        return uri;
    }

    static JSONObject request(String model, List<Message> messages) throws JSONException {
        JSONArray conversation = new JSONArray();
        for (int i = Math.max(0, messages.size() - MAX_TURNS); i < messages.size(); i++) {
            Message message = messages.get(i);
            String text = message.text.substring(0, Math.min(message.text.length(), 4000));
            conversation.put(new JSONObject().put("role", message.outgoing ? "user" : "assistant")
                    .put("content", text));
        }
        return new JSONObject().put("model", model).put("messages", conversation).put("stream", false);
    }

    static List<String> freeModels() throws IOException, JSONException {
        HttpsURLConnection connection = (HttpsURLConnection) URI.create(
                Provider.OPENROUTER.base + "/models").toURL().openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(10000);
        connection.setRequestProperty("Accept", "application/json");
        try {
            if (connection.getResponseCode() != 200) throw new IOException("Catalog unavailable");
            try (InputStream input = connection.getInputStream()) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (bytes.size() + count > 2 * 1024 * 1024) throw new IOException("Catalog too large");
                    bytes.write(buffer, 0, count);
                }
                return parseFreeModels(new JSONObject(new String(bytes.toByteArray(), StandardCharsets.UTF_8)));
            }
        } finally {
            connection.disconnect();
        }
    }

    static List<String> parseFreeModels(JSONObject catalog) throws JSONException {
        List<String> models = new ArrayList<>();
        JSONArray data = catalog.getJSONArray("data");
        for (int i = 0; i < data.length(); i++) {
            JSONObject entry = data.getJSONObject(i);
            String id = entry.optString("id");
            if (id.endsWith(":free")) models.add(id);
        }
        Collections.sort(models);
        models.add(0, FREE_ROUTER);
        return models;
    }

    static String reply(String url, String model, String apiKey, List<Message> messages) throws IOException, JSONException {
        try {
            return requestReply(url, model, apiKey, messages);
        } catch (RateLimit error) {
            if (!error.canSwitchModel || !Provider.OPENROUTER.endpoint().equals(url)
                    || FREE_ROUTER.equals(model) || Thread.currentThread().isInterrupted()) throw error;
            return requestReply(url, FREE_ROUTER, apiKey, messages);
        }
    }

    private static final class RateLimit extends IOException {
        final boolean canSwitchModel;

        RateLimit(String message, boolean canSwitchModel) {
            super(message);
            this.canSwitchModel = canSwitchModel;
        }
    }

    private static RateLimit rateLimit(Provider provider, HttpsURLConnection connection) {
        String retryAfter = connection.getHeaderField("Retry-After");
        String prefix = provider.label + " ограничил частоту запросов.";
        if (retryAfter != null && !retryAfter.trim().isEmpty()) {
            String seconds = retryAfter.trim();
            String message = seconds.matches("[0-9]{1,6}")
                    ? prefix + " Повтори через " + seconds + " сек."
                    : prefix + " Подожди и повтори запрос.";
            return new RateLimit(message, false);
        }
        try (InputStream error = connection.getErrorStream()) {
            if (error != null) {
                ByteArrayOutputStream body = new ByteArrayOutputStream();
                byte[] chunk = new byte[1024];
                int count;
                while (body.size() < 8192 && (count = error.read(chunk)) != -1) body.write(chunk, 0, count);
                JSONObject result = new JSONObject(new String(body.toByteArray(), StandardCharsets.UTF_8));
                JSONObject detail = result.optJSONObject("error");
                if (detail != null) {
                    String message = detail.optString("message").toLowerCase(java.util.Locale.ROOT);
                    if (message.contains("per-day") || message.contains("per day") || message.contains("daily")
                            || message.contains("per-minute") || message.contains("per minute")
                            || message.contains("account")) {
                        return new RateLimit(prefix + " Достигнут лимит аккаунта.", false);
                    }
                }
            }
        } catch (IOException | JSONException ignored) {
            // HTTP status and Retry-After still determine whether the fallback is appropriate.
        }
        return new RateLimit(prefix + " Попробуй чуть позже.", true);
    }

    private static String requestReply(String url, String model, String apiKey, List<Message> messages)
            throws IOException, JSONException {
        Provider provider = null;
        if (!apiKey.isEmpty()) {
            for (Provider candidate : Provider.values()) {
                if (candidate.endpoint().equals(url)) provider = candidate;
            }
            if (provider == null) throw new IllegalArgumentException("Invalid provider endpoint");
        }
        HttpsURLConnection connection = (HttpsURLConnection) endpoint(url).toURL().openConnection();
        if (provider != null) connection.setRequestProperty("Authorization", "Bearer " + apiKey);
        connection.setRequestMethod("POST");
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(30000);
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        connection.setRequestProperty("Accept", "application/json");
        connection.setDoOutput(true);
        byte[] body = request(model, messages).toString().getBytes(StandardCharsets.UTF_8);
        connection.setFixedLengthStreamingMode(body.length);
        try {
            try (OutputStream output = connection.getOutputStream()) {
                output.write(body);
            }
            int status = connection.getResponseCode();
            if (status == 401 && provider != null) throw new IOException(provider.label + " отклонил API-ключ.");
            if (status == 429 && provider != null) throw rateLimit(provider, connection);
            if (status != 200) throw new IOException("Сервер вернул код " + status);
            try (InputStream input = connection.getInputStream()) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (bytes.size() + count > MAX_RESPONSE) throw new IOException("Ответ слишком большой");
                    bytes.write(buffer, 0, count);
                }
                JSONObject result = new JSONObject(new String(bytes.toByteArray(), StandardCharsets.UTF_8));
                String answer = result.getJSONArray("choices").getJSONObject(0)
                        .getJSONObject("message").getString("content").trim();
                if (answer.isEmpty()) throw new IOException("Сервер вернул пустой ответ");
                return answer;
            }
        } finally {
            connection.disconnect();
        }
    }
}
