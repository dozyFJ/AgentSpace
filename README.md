# AgentSpace

Android-браузер с ИИ-ассистентом, созданный на основе [Escroll](https://github.com/dozyFJ/Escroll-/commit/116e668). Устанавливается отдельно как `app.agentspace.browser`.

- Вкладки, закладки, история, загрузки с локальной проверкой перед открытием, RSS и нижнее меню.
- Офлайн-ассистент читает текущую вкладку. Smart Use умеет открывать сайты, прокручивать страницы, искать, открывать Википедию и читать новости.
- В меню настроек ассистента можно выбрать OpenRouter или OpenAI без ручного ввода адреса. Для OpenRouter доступен каталог бесплатных моделей. Ключи хранятся через Android Keystore отдельно для каждого провайдера.
- Для Google Sign-In настрой OAuth-клиент для пакета `app.agentspace.browser` и SHA‑1 ключа подписи. Передай Web Client ID при сборке параметром `-PagentSpaceGoogleWebClientId=...`.

## Сборка

Нужны JDK 17+ и Android SDK 35.

```sh
./gradlew assembleDebug lintDebug
```

APK появится в `app/build/outputs/apk/debug/app-debug.apk`. Обновления AgentSpace берутся из релизов этого репозитория.
