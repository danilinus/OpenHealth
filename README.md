<div align="center">

<img src="docs/images/icon.svg" width="128" height="128" alt="Значок OpenHealth">

# OpenHealth

**Напоминания о лекарствах и дневник здоровья для Android**

Без рекламы, без аналитики и без обязательной регистрации — данные остаются на телефоне.

[![Стадия: альфа](https://img.shields.io/badge/стадия-альфа-E65100)](#альфа-версия)
[![Версия 0.1.0](https://img.shields.io/badge/версия-0.1.0-0E3B2E)](app/build.gradle.kts)
[![Сборка](https://github.com/danilinus/OpenHealth/actions/workflows/build.yml/badge.svg?branch=master)](https://github.com/danilinus/OpenHealth/actions/workflows/build.yml)
[![Android 9+](https://img.shields.io/badge/Android-9%2B-3DDC84?logo=android&logoColor=white)](#сборка)
[![Лицензия: AGPL-3.0 или новее](https://img.shields.io/badge/лицензия-AGPL--3.0--or--later-1565C0)](LICENSE)

</div>

<a id="альфа-версия"></a>

> [!WARNING]
> **Это альфа-версия.** Возможны ошибки, а функции и формат данных могут меняться. Регулярно делайте резервную копию и не полагайтесь на приложение как на единственное напоминание о важных лекарствах.

> [!IMPORTANT]
> OpenHealth — не медицинское изделие и не заменяет врача. Нормы и подсветка значений — общие ориентиры, напоминание может не сработать из-за ограничений телефона, а распознанные с бланка числа нужно сверять с оригиналом.

## Возможности

- **Профили** — несколько независимых в одном приложении (например, «Я», «Мама», домашнее животное).
- **Лекарства** — графики приёма с периодами и циклами, отметки «принято / пропущено», остаток и прогноз, срок годности.
- **Измерения и записи** — вес, давление, пульс, температура, сахар, сатурация, настроение, симптомы и свои виды записей.
- **Анализы** — наборы значений с нормами и трендами, файлы бланков, распознавание PDF и фото на устройстве.
- **Сводка** за выбранный период и PDF-отчёт для врача.
- **Health Connect** — импорт и экспорт, по желанию.
- **Резервная копия** — файл, при желании с паролем (AES-256-GCM).
- **Синхронизация** между устройствами через свой сервер.
- Material 3 Expressive, динамические цвета (Monet), AMOLED-тема.

Языки интерфейса: английский, русский, испанский, немецкий, французский, португальский (бразильский). Приложение идёт за языком телефона, на Android 13 и новее язык можно выбрать в настройках. Названия анализов в справочнике — на русском и английском.

## Приватность

Всё хранится на устройстве. Сеть используется только для того, что вы включили сами: ваш сервер синхронизации, внешнее распознавание бланков с вашим ключом, однократная загрузка моделей OCR. Подробно — в [PRIVACY.md](PRIVACY.md).

## Сборка

Нужны JDK 21 и Android SDK (platform 37). Android 9 (API 28) и новее.

```bash
./gradlew :app:assembleDebug         # APK: app/build/outputs/apk/debug/
./gradlew :app:testDebugUnitTest     # тесты приложения
./gradlew :server:test               # тесты сервера
```

В Windows вместо `./gradlew` — `.\gradlew.bat`. Путь к SDK задаётся в `local.properties` (`sdk.dir=…`) или переменной `ANDROID_HOME`; Android Studio делает это сама.

### Подпись релиза

Без настройки release-сборка подписывается debug-ключом — для распространения нужен свой. Создайте его вне репозитория:

```bash
keytool -genkeypair -v -keystore /путь/openhealth-release.jks -alias openhealth -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=OpenHealth"
```

и укажите в `~/.gradle/gradle.properties` (не в файле проекта; в путях — прямые слэши и в Windows):

```properties
OH_KEYSTORE=/путь/openhealth-release.jks
OH_KEYSTORE_PASSWORD=пароль
# по желанию: OH_KEY_ALIAS (openhealth), OH_KEY_PASSWORD (как у хранилища)
```

Затем `./gradlew :app:assembleRelease`. Сохраните копию ключа и пароль: без них нельзя обновить уже установленное приложение.

## Свой сервер (необязательно)

Небольшой сервер на Ktor + SQLite (`server/`): один владелец, доступ по токену.

```bash
OH_TOKEN=<случайная строка от 16 символов> OH_DATA=./data ./gradlew :server:run
```

Установка на Linux-сервер, протокол и ограничения — в [docs/SYNC.md](docs/SYNC.md). Для доступа из интернета обязательно настройте HTTPS.

## Документация

| Файл | О чём |
|---|---|
| [docs/DOMAIN.md](docs/DOMAIN.md) | Модель данных |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Слои, пакеты, хранение |
| [docs/UI_THEME.md](docs/UI_THEME.md) | Тема и компоненты |
| [docs/SYNC.md](docs/SYNC.md) | Сервер и синхронизация |
| [docs/TESTING.md](docs/TESTING.md) | Выдуманные тестовые данные |
| [docs/ROADMAP.md](docs/ROADMAP.md) | Что сделано и что открыто |

## Участие

Правила — в [CONTRIBUTING.md](CONTRIBUTING.md). Об уязвимостях сообщайте по [SECURITY.md](SECURITY.md). Не прикладывайте к задачам настоящие медицинские данные.

## Лицензия

Copyright © 2026 danilinus

[GNU AGPL v3.0 или новее](LICENSE). Коротко: пользоваться, изменять и распространять можно свободно, но изменённые версии — включая сервер, доступный по сети, — должны оставаться открытыми под той же лицензией. Сторонние компоненты — в [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

Названия Health Connect и Android принадлежат их правообладателям; проект с ними не связан.
