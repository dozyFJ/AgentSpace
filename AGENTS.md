# AgentSpace

AgentSpace is a Java Android browser using WebView. The package is `app.agentspace.browser`, minimum SDK 26, compile SDK 35. Build with JDK 17+ and `./gradlew assembleDebug lintDebug`.

- BrowserActivity owns browser navigation, dialogs and assistant UI.
- SmartUse handles explicit browsing actions in the active tab. AssistantResearch reads public HTTPS pages and AssistantGateway connects to the configured model.
- AssistantKey encrypts provider credentials with Android Keystore. Keep OAuth configuration and signing material out of Git.
- BrowserDownloads uses Android DownloadManager and inspects downloaded files before opening them. ReleaseUpdate reads AgentSpace GitHub releases.
