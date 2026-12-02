package app.agentspace.chat;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class OfflineAssistant {
    static final String HELP = "Для обычного чата выбери модель. Офлайн можно сократить вставленный текст: «Кратко: текст».";

    private OfflineAssistant() {}

    static boolean wantsPage(String prompt) {
        String normalized = prompt.trim().toLowerCase(Locale.ROOT);
        return isFind(normalized) || isSummary(normalized);
    }

    static String reply(String prompt, String pageText) {
        String normalized = prompt.trim().toLowerCase(Locale.ROOT);
        if (!wantsPage(normalized)) return HELP;
        String text = pageText.replaceAll("\\s+", " ").trim();
        if (text.isEmpty()) return "Добавь текст после «Кратко:».";
        if (isFind(normalized)) {
            String term = normalized.substring(normalized.indexOf(' ') + 1).trim();
            Matcher match = Pattern.compile(Pattern.quote(term), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE)
                    .matcher(text);
            if (!match.find()) return "Не нашёл это в тексте.";
            int start = Math.max(0, match.start() - 85);
            int end = Math.min(text.length(), match.end() + 130);
            return (start > 0 ? "…" : "") + text.substring(start, end).trim()
                    + (end < text.length() ? "…" : "");
        }

        BreakIterator sentences = BreakIterator.getSentenceInstance(Locale.getDefault());
        sentences.setText(text);
        List<String> summary = new ArrayList<>();
        int start = sentences.first();
        for (int end = sentences.next(); end != BreakIterator.DONE && summary.size() < 3;
                start = end, end = sentences.next()) {
            String sentence = text.substring(start, end).trim();
            if (sentence.length() >= 30 && sentence.length() <= 300) summary.add(sentence);
        }
        if (summary.isEmpty()) return text.length() > 320 ? text.substring(0, 320).trim() + "…" : text;
        return String.join("\n\n", summary);
    }

    private static boolean isFind(String prompt) {
        return prompt.startsWith("найди ") || prompt.startsWith("find ");
    }

    private static boolean isSummary(String prompt) {
        return prompt.contains("кратко") || prompt.contains("резюме")
                || prompt.contains("суть") || prompt.contains("summar");
    }
}
