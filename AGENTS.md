# AgentSpace

AgentSpace is a Java Android chat app, min SDK 26 and compile SDK 35. Build with JDK 17+ and `./gradlew assembleDebug lintDebug`.

- ChatActivity owns the chat and provider settings. AssistantGateway connects to the configured model and AssistantKey stores provider credentials through Android Keystore.
- OfflineAssistant handles local text summarization. AssistantResearch reads public HTTPS sources and NewsFeed fetches public RSS headlines.
- Keep the existing application ID for upgrades. Keep signing keys and provider credentials out of Git.
