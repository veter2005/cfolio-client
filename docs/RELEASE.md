# Релиз

## Ключ подписи

- Ключ: `~/android/keys/cfolio-release.jks` (RSA 4096, alias `cfolio`, `CN=cfolio, O=vmukha`).
- Пароли: `~/android/keys/keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`).
- SHA-256 сертификата: `2eebb6a33bbd2e11b168ec90b472d9c2f83791c94ec9c0147f4e2ee566d0f3d5`.
- Локальная копия: `~/backups/cfolio-keys/cfolio-keys-<дата>.tgz` (без шифрования, тот же диск).

Ключ и пароли в репозиторий не попадают. Другой путь к `keystore.properties` задаётся переменной `CFOLIO_KEYSTORE_PROPS`. Без файла релиз собирается неподписанным.

Потеря ключа означает, что обновления не встанут поверх установленного приложения. Храните копию вне этого диска.

## Новая версия

1. Поднять `versionCode` (+1) и `versionName` в `app/build.gradle.kts`.
2. `JAVA_HOME=~/android/jdk ./gradlew assembleRelease`
3. Проверить подпись:
   ```sh
   PATH=~/android/jdk/bin:$PATH ~/android/sdk/build-tools/35.0.0/apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
   ```
4. Пройти вход, портфель, графики, добавление актива, админку.

## R8

В релизе включены `isMinifyEnabled` и `isShrinkResources` (APK около 4 МБ вместо 46). Правила для моделей API и интерфейса Retrofit — в `app/proguard-rules.pro`. Новые `@Serializable`-классы кладите в пакет `cc.vmukha.cfolio.data`, иначе добавьте для них правило.

## Установка

```sh
~/android/sdk/platform-tools/adb install -r app/build/outputs/apk/release/app-release.apk
```

Отладочная и релизная сборки подписаны разными ключами: при переходе между ними нужен `adb uninstall cc.vmukha.cfolio`, при этом теряются сохранённые данные биометрии.
