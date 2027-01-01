# Архитектура

## Стек

Kotlin 2.1, Jetpack Compose (Material 3), Navigation Compose, ViewModel + StateFlow, Retrofit 2 + OkHttp + kotlinx.serialization, DataStore, androidx.biometric. Графики нарисованы на Compose Canvas без сторонних библиотек.

## Структура

```
app/src/main/java/cc/vmukha/cfolio/
  CfolioApp.kt            — Application: SettingsStore и AuthRepository (ручной DI)
  MainActivity.kt         — AppCompatActivity (нужна BiometricPrompt) и навигация
  data/
    Api.kt                — модели и Retrofit-интерфейс CfolioApi
    ApiFactory.kt         — OkHttp, заголовок Bearer, нормализация адреса сервера
    SettingsStore.kt      — DataStore: адрес, логин, зашифрованные учётные данные
  auth/
    AuthRepository.kt     — вход, токен в памяти, включение/вход по биометрии
    CryptoManager.kt      — AES-GCM ключ в Android Keystore
    BiometricAuth.kt      — suspend-обёртка над BiometricPrompt с CryptoObject
  ui/
    Errors.kt             — сообщения об ошибках, разбор количества
    login/                — экран входа
    portfolio/            — портфель (расчёты — в PortfolioMath, покрыты тестами), графики, карточка актива, добавление/правка
    account/              — аккаунт: смена пароля, выход
    admin/                — пользователи, приглашения, источники цен
    theme/                — Material 3, динамические цвета на Android 12+
```

Навигация: `login` → `home` (портфель) → `asset/{coin}?period=` | `add` | `admin`. Экраны возвращают флаг `asset_added` через `savedStateHandle`, чтобы портфель перезагрузился после изменений.

## Авторизация и биометрия

- `POST /api/auth/login` возвращает JWT (HS256, живёт 24 ч, refresh-токена нет). Токен хранится только в памяти процесса и отправляется в `Authorization: Bearer`.
- После первого входа приложение предлагает включить биометрию. Логин и пароль сериализуются в JSON и шифруются AES-256-GCM ключом Keystore с `setUserAuthenticationRequired(true)`, `AUTH_BIOMETRIC_STRONG` (API 30+) и `setInvalidatedByBiometricEnrollment(true)`. В DataStore лежат только шифротекст и IV.
- При запуске окно биометрии появляется автоматически, расшифрованные данные сразу используются для нового входа. Так обходится 24-часовой срок JWT.
- Если биометрию на устройстве поменяли (`KeyPermanentlyInvalidatedException`) или пароль на сервере изменился (401), сохранённые данные удаляются и нужен вход по паролю.
- После смены пароля сохранённые для биометрии данные устаревают: приложение просит биометрию и шифрует новый пароль; при отказе вход по биометрии отключается.
- `PUT /api/auth/password` отвечает 401 и при неверном текущем пароле (JSON `{"error":"incorrect password"}`), и при истёкшем токене (текст `unauthorized` от middleware). Клиент различает их по телу ответа.
- Любой 401 во время работы возвращает на экран входа.
- `allowBackup=false` и правила `data_extraction_rules.xml` исключают данные приложения из резервных копий.

## API бэкенда

| Метод | Путь | Где используется |
|---|---|---|
| POST | `/api/auth/login` | вход |
| GET | `/api/auth/me` | — |
| PUT | `/api/auth/password` | смена своего пароля |
| GET | `/api/portfolio` | портфель, карточка актива |
| GET | `/api/history/all?days=N` | изменения за период и графики портфеля (бэкенд 2.5.0+) |
| GET | `/api/history/coins?days=N[&coin=id]` | карточка актива; запасной путь для старого бэкенда |
| GET | `/api/search?q=` | поиск монет |
| POST/PUT/DELETE | `/api/assets[/{id}]` | добавление, правка, удаление |
| GET/POST/DELETE/PUT | `/api/admin/users[/{id}[/password]]` | админка |
| GET/POST/DELETE | `/api/admin/invites[/{token}]` | админка |
| GET | `/api/admin/providers` | админка |

Особенности бэкенда, которые учитывает клиент:

- Тела `POST /api/admin/users`, `PUT /api/admin/users/{id}/password` и `PUT /api/auth/password` декодируются в Go-структуры без JSON-тегов, поэтому ключи пишутся с заглавной буквы: `Username`, `Password`, `IsAdmin`, `OldPassword`, `NewPassword`.
- `cooldown_end_unix` в `/api/admin/providers` содержит UnixNano, а не секунды.
- `timestamp` в истории — миллисекунды.
- Каждое добавление монеты — отдельная запись; клиент группирует записи по `coin_id`.
- Ссылка приглашения: `{server}/?invite={token}`, как в веб-интерфейсе.

## Расчёт изменений

- 24ч: из `change_24h` ответа `/api/portfolio`.
- Остальные периоды: `(текущая стоимость − первая точка истории) / первая точка`. История строится по текущему количеству монет, поэтому изменение отражает движение цены и не учитывает докупки и продажи.
- MAX: число дней от самого раннего `added_at` (для портфеля — по всем активам, для карточки — по монете).
- При смене периода портфель делает один запрос `/api/history/all`. Если бэкенд старый и отвечает 404, приложение запоминает это и переходит на `1 + число монет` параллельных запросов к `/api/history/coins`; ошибка одного ряда не ломает экран, кроме 401.
- История кэшируется в памяти по числу дней, повторное переключение на период мгновенное. Кэш сбрасывается при обновлении портфеля; пустой результат (503) не кэшируется.

## Графики

`LineChart` (Compose Canvas): несколько серий, общая шкала времени, заливка для одной серии, перекрестие по касанию и горизонтальному перетаскиванию (вертикальная прокрутка списка не перехватывается). В режиме «По активам» можно переключить шкалу в проценты от начала периода, чтобы сравнивать активы разной стоимости.
