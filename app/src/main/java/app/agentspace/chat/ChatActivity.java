package app.agentspace.chat;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONException;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ChatActivity extends Activity {
    private static final int BACKGROUND = 0xff101318;
    private static final int SURFACE = 0xff20252d;
    private static final int TEXT = 0xfff0f3f6;
    private static final int MUTED = 0xffaeb9c7;
    private static final int ACCENT = 0xff8bcaff;
    private static final int MAX_TURNS = 12;

    private enum Screen {
        HOME("Главная"), CHATS("Чаты"), SETTINGS("Настройки"), PROFILE("Профиль"), CHAT("Чат");
        final String title;
        Screen(String title) { this.title = title; }
    }

    private SharedPreferences storage;
    private ChatArchive archive;
    private ChatArchive.Chat activeChat;
    private Screen currentScreen = Screen.HOME;
    private LinearLayout homeContent;
    private LinearLayout homeChats;
    private LinearLayout homeTabs;
    private Button dashboardTab;
    private Button homeChatsTab;
    private boolean homeShowsChats;
    private LinearLayout composer;
    private LinearLayout composerSlot;
    private ScrollView section;
    private LinearLayout sectionContent;
    private Button modelsButton;
    private final List<Button> dockButtons = new ArrayList<>();
    private LinearLayout messages;
    private ScrollView scroll;
    private ScrollView home;
    private TextView screenTitle;
    private Button back;
    private Button newChatButton;
    private Button resumeChat;
    private TextView modelLabel;
    private EditText input;
    private Button send;
    private TextView status;
    private Thread worker;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        storage = getSharedPreferences("browser", MODE_PRIVATE);
        archive = new ChatArchive(storage);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        LinearLayout screen = column();
        screen.setBackgroundColor(BACKGROUND);
        screen.setFocusableInTouchMode(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            screen.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                int keyboard = insets.getInsets(WindowInsets.Type.ime()).bottom;
                view.setPadding(bars.left + dp(14), bars.top + dp(8),
                        bars.right + dp(14), Math.max(bars.bottom, keyboard) + dp(10));
                return insets;
            });
        } else {
            screen.setPadding(dp(14), dp(8), dp(14), dp(10));
        }

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        back = button("‹", "На главную", () -> showScreen(Screen.CHATS));
        header.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout identity = column();
        screenTitle = label("", 22, TEXT);
        screenTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        identity.addView(screenTitle);
        modelLabel = label("", 13, MUTED);
        modelLabel.setSingleLine(true);
        modelLabel.setEllipsize(TextUtils.TruncateAt.END);
        identity.addView(modelLabel);
        header.addView(identity, new LinearLayout.LayoutParams(0, -2, 1));
        newChatButton = button("+", "Новый чат", this::startNewChat);
        header.addView(newChatButton, new LinearLayout.LayoutParams(dp(48), dp(48)));
        screen.addView(header);
        refreshModelLabel();

        homeTabs = new LinearLayout(this);
        homeTabs.setPadding(0, dp(8), 0, dp(6));
        dashboardTab = button("Дашборд", "Дашборд", () -> selectHomeTab(false));
        homeChatsTab = button("Чаты", "Чаты на главной", () -> selectHomeTab(true));
        homeTabs.addView(dashboardTab, new LinearLayout.LayoutParams(0, dp(44), 1));
        LinearLayout.LayoutParams chatsTabParams = new LinearLayout.LayoutParams(0, dp(44), 1);
        chatsTabParams.setMarginStart(dp(6));
        homeTabs.addView(homeChatsTab, chatsTabParams);
        screen.addView(homeTabs);

        home = new ScrollView(this);
        home.setFillViewport(true);
        homeContent = column();
        homeContent.setGravity(Gravity.CENTER);
        homeContent.setPadding(dp(16), dp(20), dp(16), dp(20));

        TextView wordmark = label(getString(R.string.app_name), 44, ACCENT);
        wordmark.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        wordmark.setGravity(Gravity.CENTER);
        homeContent.addView(wordmark, new LinearLayout.LayoutParams(-1, -2));

        TextView welcome = label("Чем помочь сегодня?", 22, TEXT);
        welcome.setGravity(Gravity.CENTER);
        welcome.setPadding(0, dp(8), 0, dp(24));
        homeContent.addView(welcome, new LinearLayout.LayoutParams(-1, -2));

        resumeChat = button("Продолжить чат", "Продолжить чат", () -> openLatestChat());
        resumeChat.setTextSize(15);
        resumeChat.setTextColor(ACCENT);
        homeContent.addView(resumeChat, new LinearLayout.LayoutParams(-2, dp(48)));
        LinearLayout homePages = column();
        homePages.addView(homeContent, new LinearLayout.LayoutParams(-1, -1));
        homeChats = column();
        homeChats.setPadding(0, dp(6), 0, dp(8));
        homePages.addView(homeChats, new LinearLayout.LayoutParams(-1, -2));
        home.addView(homePages, new ScrollView.LayoutParams(-1, -2));
        screen.addView(home, new LinearLayout.LayoutParams(-1, 0, 1));

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        messages = column();
        messages.setPadding(0, dp(10), 0, dp(6));
        scroll.addView(messages);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        section = new ScrollView(this);
        sectionContent = column();
        sectionContent.setPadding(0, dp(12), 0, dp(8));
        section.addView(sectionContent, new ScrollView.LayoutParams(-1, -2));
        screen.addView(section, new LinearLayout.LayoutParams(-1, 0, 1));

        status = label("", 13, MUTED);
        status.setVisibility(android.view.View.GONE);
        screen.addView(status);

        composer = column();
        composer.setPadding(dp(10), dp(6), dp(10), dp(6));
        composer.setBackground(surface(SURFACE, 24));
        input = new EditText(this);
        input.setHint("Сообщение");
        input.setHintTextColor(MUTED);
        input.setTextColor(TEXT);
        input.setTextSize(15);
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(4000)});
        input.setMinHeight(dp(48));
        input.setPadding(dp(8), 0, dp(8), 0);
        input.setBackgroundColor(Color.TRANSPARENT);
        input.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEND) return false;
            submit();
            return true;
        });
        composer.addView(input, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout tools = new LinearLayout(this);
        tools.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        modelsButton = button("Модели", "Настройки моделей", this::showAssistantSettings);
        modelsButton.setTextSize(14);
        modelsButton.setTextColor(ACCENT);
        modelsButton.setPadding(dp(12), 0, dp(12), 0);
        tools.addView(modelsButton, new LinearLayout.LayoutParams(-2, dp(48)));
        send = button("↑", "Отправить сообщение", this::submit);
        send.setTextColor(BACKGROUND);
        send.setBackground(surface(ACCENT, 24));
        tools.addView(send, new LinearLayout.LayoutParams(dp(48), dp(48)));
        composer.addView(tools);
        composerSlot = column();
        screen.addView(composerSlot);
        addDock(screen);
        setContentView(screen);
        screen.requestFocus();
        showScreen(Screen.HOME);
        if (state != null) input.setText(state.getString("draft", ""));
    }

    private void clearConversation() {
        Thread previous = worker;
        worker = null;
        if (previous != null) previous.interrupt();
        activeChat = null;
        messages.removeAllViews();
        input.setText("");
        setBusy(false);
    }

    private void startNewChat() {
        clearConversation();
        showScreen(Screen.CHAT);
        input.requestFocus();
        InputMethodManager keyboard = getSystemService(InputMethodManager.class);
        if (keyboard != null) keyboard.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
    }

    private void addDock(LinearLayout screen) {
        LinearLayout dock = new LinearLayout(this);
        dock.setGravity(Gravity.CENTER);
        dock.setPadding(dp(4), dp(4), dp(4), dp(4));
        dock.setBackground(surface(SURFACE, 24));
        int[] icons = {R.drawable.ic_dock_home, R.drawable.ic_dock_chats,
                R.drawable.ic_dock_settings, R.drawable.ic_dock_profile};
        for (int i = 0; i < icons.length; i++) {
            Screen destination = Screen.values()[i];
            Button item = button(destination.title, destination.title, () -> showScreen(destination));
            item.setTextSize(12);
            item.setGravity(Gravity.CENTER);
            item.setCompoundDrawablesRelativeWithIntrinsicBounds(0, icons[i], 0, 0);
            item.setCompoundDrawablePadding(dp(3));
            item.setPadding(dp(2), dp(8), dp(2), dp(4));
            dock.addView(item, new LinearLayout.LayoutParams(0, dp(54), 1));
            dockButtons.add(item);
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(8);
        screen.addView(dock, params);
    }

    private void showScreen(Screen destination) {
        currentScreen = destination;
        boolean showHome = destination == Screen.HOME;
        boolean showChat = destination == Screen.CHAT;
        screenTitle.setText(destination.title);
        modelLabel.setVisibility(showChat ? View.VISIBLE : View.GONE);
        if (!showChat && input.hasFocus()) {
            InputMethodManager keyboard = getSystemService(InputMethodManager.class);
            if (keyboard != null) keyboard.hideSoftInputFromWindow(input.getWindowToken(), 0);
            input.clearFocus();
        }
        home.setVisibility(showHome ? View.VISIBLE : View.GONE);
        homeTabs.setVisibility(showHome ? View.VISIBLE : View.GONE);
        if (showHome) selectHomeTab(homeShowsChats);
        scroll.setVisibility(showChat ? View.VISIBLE : View.GONE);
        section.setVisibility(!showHome && !showChat ? View.VISIBLE : View.GONE);
        back.setVisibility(showChat ? View.VISIBLE : View.GONE);
        newChatButton.setVisibility(showChat ? View.VISIBLE : View.GONE);
        modelsButton.setVisibility(showChat ? View.VISIBLE : View.GONE);
        resumeChat.setVisibility(archive.chats().isEmpty() ? View.GONE : View.VISIBLE);
        composerSlot.setVisibility(showChat ? View.VISIBLE : View.GONE);

        LinearLayout host = showHome ? homeContent : composerSlot;
        if (composer.getParent() != host && (showHome || showChat)) {
            if (composer.getParent() instanceof ViewGroup parent) parent.removeView(composer);
            if (showHome) host.addView(composer, 2, new LinearLayout.LayoutParams(-1, -2));
            else host.addView(composer, new LinearLayout.LayoutParams(-1, -2));
        }
        Screen activeDock = showChat ? Screen.CHATS : destination;
        for (int i = 0; i < dockButtons.size(); i++) {
            Button item = dockButtons.get(i);
            boolean selected = i == activeDock.ordinal();
            item.setSelected(selected);
            int color = selected ? BACKGROUND : MUTED;
            item.setTextColor(color);
            item.setCompoundDrawableTintList(ColorStateList.valueOf(color));
            item.setBackground(selected ? surface(ACCENT, 20) : null);
        }
        if (!showHome && !showChat) renderSection(destination);
        setBusy(worker != null);
    }

    private void selectHomeTab(boolean chats) {
        homeShowsChats = chats;
        if (chats && input.hasFocus()) {
            InputMethodManager keyboard = getSystemService(InputMethodManager.class);
            if (keyboard != null) keyboard.hideSoftInputFromWindow(input.getWindowToken(), 0);
            input.clearFocus();
        }
        homeContent.setVisibility(chats ? View.GONE : View.VISIBLE);
        homeChats.setVisibility(chats ? View.VISIBLE : View.GONE);
        styleHomeTab(dashboardTab, !chats);
        styleHomeTab(homeChatsTab, chats);
        if (chats) renderChatList(homeChats);
        home.scrollTo(0, 0);
    }

    private void styleHomeTab(Button tab, boolean selected) {
        tab.setSelected(selected);
        tab.setTextSize(15);
        tab.setTextColor(selected ? BACKGROUND : MUTED);
        tab.setBackground(surface(selected ? ACCENT : SURFACE, 22));
    }

    private void renderChatList(LinearLayout list) {
        list.removeAllViews();
        sectionAction(list, "Новый чат", this::startNewChat);
        if (archive.chats().isEmpty()) list.addView(label("Здесь появятся твои чаты", 15, MUTED));
        for (ChatArchive.Chat chat : archive.chats()) sectionAction(list, chat.title, () -> openChat(chat));
    }

    private void renderSection(Screen destination) {
        sectionContent.removeAllViews();
        switch (destination) {
            case CHATS -> renderChatList(sectionContent);
            case SETTINGS -> sectionAction(sectionContent, "Модели", this::showAssistantSettings);
            case PROFILE -> {
                String name = storage.getString("profile_name", "");
                sectionAction(sectionContent, name.isEmpty() ? "Указать имя" : name, this::editProfile);
            }
            default -> { }
        }
        section.scrollTo(0, 0);
    }

    private void sectionAction(LinearLayout list, String title, Runnable action) {
        Button row = button(title, title, action);
        row.setTextSize(16);
        row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(6), dp(14), dp(6));
        row.setMinHeight(dp(48));
        row.setBackground(surface(SURFACE, 16));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(8);
        list.addView(row, params);
    }

    private void editProfile() {
        EditText name = new EditText(this);
        name.setSingleLine(true);
        name.setHint("Имя");
        name.setText(storage.getString("profile_name", ""));
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(60)});
        new AlertDialog.Builder(this).setTitle("Имя профиля").setView(name).setNegativeButton("Отмена", null)
                .setPositiveButton("Сохранить", (dialog, which) -> {
                    storage.edit().putString("profile_name", name.getText().toString().trim()).apply();
                    if (currentScreen == Screen.PROFILE) renderSection(Screen.PROFILE);
                }).show();
    }

    private void openLatestChat() {
        if (!archive.chats().isEmpty()) openChat(activeChat == null ? archive.chats().get(0) : activeChat);
    }

    private void openChat(ChatArchive.Chat chat) {
        if (chat == activeChat) {
            showScreen(Screen.CHAT);
            return;
        }
        if (worker != null) {
            Toast.makeText(this, "Дождись ответа в текущем чате", Toast.LENGTH_SHORT).show();
            return;
        }
        clearConversation();
        activeChat = chat;
        showScreen(Screen.CHAT);
        for (ChatArchive.Line line : chat.lines) renderLine(line);
    }

    @Override public void onBackPressed() {
        if (currentScreen == Screen.CHAT) showScreen(Screen.CHATS);
        else if (currentScreen != Screen.HOME) showScreen(Screen.HOME);
        else super.onBackPressed();
    }

    private void submit() {
        if (worker != null) return;
        String prompt = input.getText().toString().trim();
        if (prompt.isEmpty()) return;
        String normalized = prompt.toLowerCase(Locale.ROOT);
        boolean news = NewsFeed.isAssistantRequest(prompt);
        boolean research = AssistantResearch.isCommand(prompt);
        int mode = assistantMode();
        AssistantGateway.Provider provider = assistantProvider(mode);
        String endpoint = provider == null ? storage.getString("assistant_endpoint_" + mode, "") : provider.endpoint();
        String model = storage.getString("assistant_model_" + mode, "");
        String apiKey = provider == null ? "" : AssistantKey.read(storage, provider);
        if (!news && mode != 0 && (endpoint.isEmpty() || model.isEmpty() || (provider != null && apiKey.isEmpty()))) {
            configureAssistantGateway(mode);
            return;
        }

        if (currentScreen == Screen.HOME) {
            clearConversation();
            showScreen(Screen.CHAT);
        }
        if (activeChat == null) activeChat = new ChatArchive.Chat(ChatArchive.title(prompt));
        input.setText("");
        addMessage(prompt, true);
        if (news) {
            boolean global = NewsFeed.assistantRegion(prompt, storage.getBoolean("global_recommendations", false));
            startWorker("Загружаю новости…", () -> {
                List<NewsFeed.Article> articles = NewsFeed.fetch(global);
                return () -> showNews(articles, global);
            });
            return;
        }
        if (research) {
            URI target = AssistantResearch.target(prompt);
            if (target == null) {
                addMessage("Укажи публичный HTTPS-адрес. Например, «прочитай https://example.org».", false);
                return;
            }
            startWorker("Читаю страницу…", () -> {
                String report = AssistantResearch.report(prompt, AssistantResearch.read(target),
                        mode == 0 ? "" : endpoint, model, apiKey);
                return () -> addMessage(report, false);
            });
            return;
        }
        if (mode == 0) {
            int separator = prompt.indexOf(':');
            String answer = normalized.startsWith("кратко:") && separator >= 0
                    ? OfflineAssistant.reply("Кратко", prompt.substring(separator + 1)) : OfflineAssistant.HELP;
            addMessage(answer, false);
            return;
        }

        String route = endpoint + "\n" + model;
        ChatArchive.Chat chat = activeChat;
        if (!route.equals(chat.route)) {
            chat.context.clear();
            chat.route = route;
        }
        List<AssistantGateway.Message> request = new ArrayList<>(chat.context);
        request.add(new AssistantGateway.Message(true, prompt));
        startWorker("Модель отвечает…", () -> {
            String answer = AssistantGateway.reply(endpoint, model, apiKey, request);
            return () -> {
                chat.context.add(new AssistantGateway.Message(true, prompt));
                chat.context.add(new AssistantGateway.Message(false, answer));
                while (chat.context.size() > MAX_TURNS) chat.context.remove(0);
                addMessage(answer, false);
            };
        });
    }

    private interface ChatWork {
        Runnable run() throws IOException, JSONException, org.xmlpull.v1.XmlPullParserException;
    }

    private void startWorker(String description, ChatWork work) {
        status.setText(description);
        setBusy(true);
        worker = new Thread(() -> {
            Thread current = Thread.currentThread();
            Runnable result;
            try {
                result = work.run();
            } catch (IOException | JSONException | org.xmlpull.v1.XmlPullParserException | IllegalArgumentException error) {
                String detail = error.getMessage();
                String message = detail != null && (detail.matches("Сервер вернул код [0-9]{3}")
                        || detail.startsWith("OpenRouter ") || detail.startsWith("OpenAI "))
                        ? detail : "Не удалось получить ответ. Проверь подключение и попробуй снова.";
                result = () -> addMessage(message, false);
            }
            Runnable completion = result;
            runOnUiThread(() -> {
                if (worker != current || isFinishing() || isDestroyed()) return;
                worker = null;
                setBusy(false);
                completion.run();
            });
        }, "AgentSpace chat request");
        worker.start();
    }

    private void showNews(List<NewsFeed.Article> articles, boolean global) {
        if (articles.isEmpty()) {
            addMessage("Заголовки пока недоступны.", false);
            return;
        }
        addMessage((global ? "Мировые новости" : "Новости Украины") + " · Google Новости", false);
        for (int i = 0; i < Math.min(5, articles.size()); i++) {
            NewsFeed.Article article = articles.get(i);
            ChatArchive.Line line = new ChatArchive.Line(article.title + "\n" + article.source, false, article.url);
            archive.append(activeChat, line);
            renderLine(line);
        }
        scroll.post(() -> scroll.fullScroll(android.view.View.FOCUS_DOWN));
    }

    private void openSource(String url) {
        try {
            Uri source = Uri.parse(url);
            if (!"https".equals(source.getScheme()) || !"news.google.com".equals(source.getHost())) return;
            startActivity(new Intent(Intent.ACTION_VIEW, source));
        } catch (ActivityNotFoundException | SecurityException error) {
            Toast.makeText(this, "Внешний браузер недоступен", Toast.LENGTH_SHORT).show();
        }
    }

    private void addMessage(String value, boolean outgoing) {
        ChatArchive.Line line = new ChatArchive.Line(value, outgoing, "");
        archive.append(activeChat, line);
        if (currentScreen == Screen.CHATS) renderSection(Screen.CHATS);
        if (currentScreen == Screen.HOME) {
            resumeChat.setVisibility(View.VISIBLE);
            if (homeShowsChats) renderChatList(homeChats);
        }
        renderLine(line);
    }

    private void renderLine(ChatArchive.Line line) {
        if (!line.url().isEmpty()) {
            Button source = button(line.text(), "Открыть статью", () -> openSource(line.url()));
            source.setTextSize(14);
            source.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            source.setPadding(dp(12), dp(8), dp(12), dp(8));
            source.setBackground(surface(SURFACE, 16));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.bottomMargin = dp(6);
            messages.addView(source, params);
            return;
        }
        boolean outgoing = line.outgoing();
        TextView message = label(line.text(), 16, TEXT);
        message.setTextIsSelectable(true);
        message.setPadding(dp(14), dp(10), dp(14), dp(10));
        message.setBackground(surface(outgoing ? 0xff20354a : SURFACE, 18));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.gravity = outgoing ? Gravity.END : Gravity.START;
        params.bottomMargin = dp(8);
        if (outgoing) params.setMarginStart(dp(32));
        else params.setMarginEnd(dp(22));
        messages.addView(message, params);
        scroll.post(() -> scroll.fullScroll(android.view.View.FOCUS_DOWN));
    }

    private void setBusy(boolean busy) {
        send.setEnabled(!busy);
        send.setAlpha(busy ? 0.45f : 1f);
        status.setVisibility(busy && currentScreen == Screen.CHAT ? View.VISIBLE : View.GONE);
    }

    private void refreshModelLabel() {
        int mode = assistantMode();
        String model = storage.getString("assistant_model_" + mode, "");
        String caption = AssistantGateway.FREE_ROUTER.equals(model) ? "OpenRouter · автовыбор" : model;
        modelLabel.setText(mode == 0 || model.isEmpty() ? ASSISTANT_MODES[mode] : caption);
    }

    private TextView label(String value, int size, int color) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        return text;
    }

    private Button button(String text, String description, Runnable action) {
        Button button = new Button(this, null, android.R.attr.borderlessButtonStyle);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(22);
        button.setTextColor(TEXT);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setContentDescription(description);
        button.setOnClickListener(view -> action.run());
        return button;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private GradientDrawable surface(int color, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(radius));
        return background;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putString("draft", input.getText().toString());
        super.onSaveInstanceState(state);
    }

    @Override protected void onDestroy() {
        if (worker != null) worker.interrupt();
        worker = null;
        super.onDestroy();
    }

    private static final int OPENROUTER_MODE = 3;
    private static final int OPENAI_MODE = 4;
    private static final String[] ASSISTANT_MODES = {
            "Офлайн-помощник", "Свой сервер OpenAI", "Свой сервер Claude", "OpenRouter", "OpenAI"
    };

    private static AssistantGateway.Provider assistantProvider(int mode) {
        return switch (mode) {
            case OPENROUTER_MODE -> AssistantGateway.Provider.OPENROUTER;
            case OPENAI_MODE -> AssistantGateway.Provider.OPENAI;
            default -> null;
        };
    }

    private int assistantMode() {
        int mode = storage.getInt("assistant_mode", 0);
        return mode >= 0 && mode < ASSISTANT_MODES.length ? mode : 0;
    }

    private void showAssistantSettings() {
        new AlertDialog.Builder(this).setTitle("Настройки ассистента")
                .setSingleChoiceItems(ASSISTANT_MODES, assistantMode(), (dialog, selectedMode) -> {
                    dialog.dismiss();
                    if (selectedMode != 0) configureAssistantGateway(selectedMode);
                    else {
                        storage.edit().putInt("assistant_mode", selectedMode).apply();
                        refreshModelLabel();
                    }
                })
                .setNegativeButton("Готово", null)
                .show();
    }

    private void configureAssistantGateway(int mode) {
        LinearLayout form = column();
        form.setPadding(dp(20), 0, dp(20), 0);
        AssistantGateway.Provider provider = assistantProvider(mode);
        boolean openRouter = provider == AssistantGateway.Provider.OPENROUTER;
        EditText key = new EditText(this);
        String savedKey = provider == null ? "" : AssistantKey.read(storage, provider);
        if (provider != null) {
            key.setSaveEnabled(false);
            key.setSingleLine(true);
            key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            key.setHint(savedKey.isEmpty() ? "API-ключ " + provider.label : "API-ключ сохранён");
            form.addView(key);
        }
        EditText endpoint = new EditText(this);
        endpoint.setSingleLine(true);
        endpoint.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        endpoint.setHint("HTTPS-адрес чат-эндпоинта");
        endpoint.setText(storage.getString("assistant_endpoint_" + mode, ""));
        if (provider == null) form.addView(endpoint);

        EditText model = new EditText(this);
        model.setSingleLine(true);
        model.setHint(provider != null ? "Модель " + provider.label : "Идентификатор модели на сервере");
        model.setText(storage.getString("assistant_model_" + mode,
                openRouter ? AssistantGateway.FREE_ROUTER : ""));
        form.addView(model);
        Button freeModels = new Button(this);
        freeModels.setText("Выбрать бесплатную модель");
        if (openRouter) form.addView(freeModels);

        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(ASSISTANT_MODES[mode])
                .setMessage(openRouter
                        ? "Выбери модель и вставь ключ с openrouter.ai/keys. Сообщения отправляются в OpenRouter."
                        : provider != null ? "Вставь ключ с platform.openai.com/api-keys и укажи модель. Сообщения отправляются в OpenAI."
                        : "Укажи адрес своего сервера Chat Completions и модель, которую он поддерживает.")
                .setView(form).setNegativeButton("Отмена", null)
                .setPositiveButton("Сохранить", null).create();
        dialog.show();
        freeModels.setOnClickListener(view -> {
            freeModels.setEnabled(false);
            freeModels.setText("Загружаю каталог…");
            new Thread(() -> {
                List<String> models;
                try {
                    models = AssistantGateway.freeModels();
                } catch (java.io.IOException | JSONException error) {
                    models = java.util.Collections.emptyList();
                }
                List<String> choices = models;
                runOnUiThread(() -> {
                    if (!dialog.isShowing() || isFinishing() || isDestroyed()) return;
                    freeModels.setEnabled(true);
                    freeModels.setText("Выбрать бесплатную модель");
                    if (choices.isEmpty()) {
                        Toast.makeText(this, "Каталог моделей недоступен", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String[] labels = choices.stream().map(choice -> AssistantGateway.FREE_ROUTER.equals(choice)
                            ? "Автовыбор бесплатной модели" : choice).toArray(String[]::new);
                    new AlertDialog.Builder(this).setTitle("Бесплатные модели OpenRouter")
                            .setItems(labels, (picker, index) -> model.setText(choices.get(index)))
                            .setNegativeButton("Отмена", null).show();
                });
            }, "AgentSpace model catalog").start();
        });

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String addressValue = provider != null ? provider.endpoint()
                    : endpoint.getText().toString().trim();
            String modelValue = model.getText().toString().trim();
            try {
                AssistantGateway.endpoint(addressValue);
            } catch (IllegalArgumentException error) {
                endpoint.setError("Нужен HTTPS-адрес без логина, параметров и фрагмента");
                return;
            }
            if (modelValue.isEmpty() || modelValue.length() > 200) {
                model.setError("Укажи идентификатор модели");
                return;
            }
            if (provider != null) {
                String newKey = key.getText().toString().trim();
                if ((newKey.isEmpty() && savedKey.isEmpty()) || (!newKey.isEmpty()
                        && (newKey.length() > 512 || !newKey.matches("[A-Za-z0-9._-]+")))) {
                    key.setError("Укажи API-ключ " + provider.label);
                    return;
                }
                if (!newKey.isEmpty()) {
                    try {
                        AssistantKey.save(storage, provider, newKey);
                    } catch (java.security.GeneralSecurityException | java.io.IOException error) {
                        key.setError("Android не смог сохранить ключ");
                        return;
                    }
                }
            }
            storage.edit().putInt("assistant_mode", mode)
                    .putString("assistant_endpoint_" + mode, addressValue)
                    .putString("assistant_model_" + mode, modelValue).apply();
            refreshModelLabel();
            dialog.dismiss();
        });
    }

}
