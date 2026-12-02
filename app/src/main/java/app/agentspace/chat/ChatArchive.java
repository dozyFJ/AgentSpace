package app.agentspace.chat;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

final class ChatArchive {
    private static final String STORAGE_KEY = "chat_archive";
    private static final int MAX_CHATS = 20;
    private static final int MAX_LINES = 40;

    record Line(String text, boolean outgoing, String url) {}

    static final class Chat {
        final String title;
        final List<Line> lines = new ArrayList<>();
        final List<AssistantGateway.Message> context = new ArrayList<>();
        String route = "";

        Chat(String title) {
            this.title = title;
        }
    }

    private final SharedPreferences storage;
    private final List<Chat> chats = new ArrayList<>();

    ChatArchive(SharedPreferences storage) {
        this.storage = storage;
        try {
            JSONArray saved = new JSONArray(storage.getString(STORAGE_KEY, "[]"));
            for (int i = 0; i < Math.min(saved.length(), MAX_CHATS); i++) {
                JSONObject item = saved.optJSONObject(i);
                if (item == null) continue;
                Chat chat = new Chat(item.optString("title"));
                chat.route = item.optString("route");
                JSONArray lines = item.optJSONArray("lines");
                if (lines != null) {
                    for (int j = Math.max(0, lines.length() - MAX_LINES); j < lines.length(); j++) {
                        JSONObject line = lines.optJSONObject(j);
                        if (line != null) chat.lines.add(new Line(line.optString("text"),
                                line.optBoolean("outgoing"), line.optString("url")));
                    }
                }
                JSONArray context = item.optJSONArray("context");
                if (context != null) {
                    for (int j = Math.max(0, context.length() - 12); j < context.length(); j++) {
                        JSONObject message = context.optJSONObject(j);
                        if (message != null) chat.context.add(new AssistantGateway.Message(
                                message.optBoolean("outgoing"), message.optString("text")));
                    }
                }
                if (!chat.lines.isEmpty()) chats.add(chat);
            }
        } catch (JSONException ignored) {
            // An unreadable archive does not prevent starting a conversation.
        }
    }

    List<Chat> chats() {
        return chats;
    }

    void append(Chat chat, Line line) {
        chat.lines.add(new Line(limit(line.text, 8000), line.outgoing, line.url));
        if (chat.lines.size() > MAX_LINES) chat.lines.remove(0);
        chats.remove(chat);
        chats.add(0, chat);
        if (chats.size() > MAX_CHATS) chats.remove(chats.size() - 1);
        save();
    }

    static String title(String prompt) {
        return limit(prompt.replaceAll("\\s+", " "), 60);
    }

    private void save() {
        try {
            JSONArray saved = new JSONArray();
            for (Chat chat : chats) {
                JSONArray lines = new JSONArray();
                for (Line line : chat.lines) {
                    lines.put(new JSONObject().put("text", line.text).put("outgoing", line.outgoing)
                            .put("url", line.url));
                }
                JSONArray context = new JSONArray();
                for (AssistantGateway.Message message : chat.context) {
                    context.put(new JSONObject().put("text", limit(message.text, 4000))
                            .put("outgoing", message.outgoing));
                }
                saved.put(new JSONObject().put("title", chat.title).put("route", chat.route)
                        .put("lines", lines).put("context", context));
            }
            storage.edit().putString(STORAGE_KEY, saved.toString()).apply();
        } catch (JSONException ignored) {
            // The live conversation remains available if persistence fails.
        }
    }

    private static String limit(String value, int maximum) {
        if (value.length() <= maximum) return value;
        int end = Character.isHighSurrogate(value.charAt(maximum - 1)) ? maximum - 1 : maximum;
        return value.substring(0, end) + "…";
    }
}
