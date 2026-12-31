# cfolio-client

[![CI](https://github.com/veter2005/cfolio-client/actions/workflows/ci.yml/badge.svg)](https://github.com/veter2005/cfolio-client/actions/workflows/ci.yml)

Android-клиент для [CryptoFolio (cfolio)](https://gitlab.com/veter2005/argocd/-/tree/main/cfolio) — self-hosted трекера криптопортфеля. Бэкенд по умолчанию: `https://cfolio.vmukha.cc`.

## Возможности

- Вход по логину и паролю, повторный вход по биометрии (отпечаток/лицо).
- Портфель: общая стоимость, список активов, доля каждого в портфеле.
- Изменение стоимости за 24ч, 1Н, 1М, 3М, 6М, 12М и MAX.
- Графики: весь портфель или выбранные активы (в $ или в % от начала периода), перекрестие по касанию.
- Карточка актива: крупный график стоимости или цены, сводка, список записей.
- Добавление актива с поиском монет, правка количества, удаление.
- Аккаунт: смена своего пароля с обновлением данных биометрии, выход.
- Админка (только для администраторов): пользователи, приглашения со ссылкой, состояние источников цен.

## Требования

- Android 9 (API 28) и новее.
- Бэкенд cfolio по HTTPS (открытый HTTP запрещён `network_security_config.xml`).

## Сборка

Нужны JDK 17 и Android SDK (platform 35). На мини-ПК они лежат в `~/android`:

```sh
echo "sdk.dir=$HOME/android/sdk" > local.properties
export JAVA_HOME=~/android/jdk

./gradlew assembleDebug     # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease   # app/build/outputs/apk/release/app-release.apk (подписанный, R8)
```

## Тесты и CI

```sh
./gradlew testDebugUnitTest   # отчёт: app/build/reports/tests/testDebugUnitTest/index.html
```

- `PortfolioMathTest` — расчёт изменений за периоды, MAX, проценты.
- `ErrorsTest` — разбор количества и сообщения об ошибках.
- `ApiTest` — контракт с бэкендом на MockWebServer: пути, заголовок Bearer, имена полей JSON (включая ключи с заглавной буквы).

GitHub Actions (`.github/workflows/ci.yml`) на каждый push и pull request запускает тесты, собирает отладочный APK и неподписанный релиз с R8. APK и отчёты тестов сохраняются как артефакты.

Подпись релиза и выпуск версий — в [docs/RELEASE.md](docs/RELEASE.md).

## Документация

- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — устройство приложения, авторизация и биометрия, API бэкенда.
- [docs/RELEASE.md](docs/RELEASE.md) — ключ подписи, версии, установка.
- [PLAN.md](PLAN.md) — план и статус.

## Лицензия

MIT, см. [LICENSE](LICENSE).
