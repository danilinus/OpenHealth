# Архитектура

Один модуль `:app`, пакет кода `com.example.openhealth` (`namespace`); `applicationId` на устройстве — `com.danilinus.openhealth`.

```
domain/            чистый Kotlin: модели, ScheduleCalculator, NextReminder, ReminderPlanner, StockCalculator, RecordValidation
data/
  HealthRepository   интерфейс данных одного профиля + реализация на Room
  SettingsRepository тема/Monet/AMOLED (DataStore)
  local/             Room-база профиля: сущности, DAO, конвертеры (BigDecimal, LocalDate, JSON)
  registry/          ProfileRegistry (отдельная Room-БД) + открытие баз по id
reminders/           напоминания: AlarmManager, приёмники, уведомления, разрешения (Android, без UI)
ui/                  Compose-экраны, ViewModel рядом с экраном, навигация, тема
  common/            общие компоненты: меню, подтверждения, пустые состояния, заглушки загрузки
  profiles/          список профилей
  profile/           экран профиля: разделы, листы правки
  settings/          настройки темы
App.kt               ручной DI (settings, registry, reminders); доступ: Context.app
```

## Слои
- **domain** — модели и правила. Без Android, без Room. Все расчёты (периоды, остатки, валидация) тестируются юнит-тестами без устройства.
- **data** — хранение. Реализует `HealthRepository`, переводит сущности Room в модели домена.
- **ui** — только Compose и ViewModel. Работает с `HealthRepository` как с интерфейсом, Room не видит.

## Хранение
- `registry.db` — список профилей (`ProfileEntity`: id, имя, `StorageMode` LOCAL/REMOTE, `serverUrl`).
- `profile_<id>.db` — данные одного профиля. Удаление профиля = удаление файла.
- Дозировки и значения — `BigDecimal` ↔ строка. Даты — `LocalDate` ↔ epochDay, время — epoch millis. Списки и объекты (`times`, `fieldsJson`, `valuesJson`) — JSON-строки.
- Схемы Room: `app/schemas/` (в git), первая версия схемы — 1. Любое изменение — миграцией.

## Поток данных
Room `Flow` → `HealthRepository` → ViewModel (`combine` → `StateFlow<UiState>`) → Compose.
Запись: UI → ViewModel → домен (расчёт, валидация) → `repository.save*`.
Тяжёлые вычисления (развёртка графика на период, группировка записей) — на `Dispatchers.Default`.

## DI
Ручной, в `App.kt`, без Hilt: граф маленький. `App` держит `SettingsRepository` и `ProfileRegistry`; репозиторий профиля создаётся по `id` при открытии профиля.

## Навигация
Navigation Compose, строковые маршруты в `ui/AppNavigation.kt`: `profiles` → `profile/{id}` → формы (препарат, график, запись), `settings`.
Разделы профиля (сегодня, препараты, записи) — вкладки внутри экрана профиля, не маршруты.

## Напоминания
`AlarmManager.setExactAndAllowWhileIdle` + `NotificationChannel`. Момент берётся из `NextReminder`. Перепланирование: после изменения графика, после отметки приёма и после перезагрузки (`BOOT_COMPLETED`).
Разрешения: `POST_NOTIFICATIONS`, `SCHEDULE_EXACT_ALARM`, `RECEIVE_BOOT_COMPLETED`, `INTERNET` (на будущую синхронизацию).

## Будущая синхронизация
Профиль с `storageMode = REMOTE` и `serverUrl` работает через вторую реализацию `HealthRepository` (серверную); UI не меняется.
Уже заложено: `updatedAt` и `deleted` у каждой сущности, `storageMode`/`serverUrl` у профиля. Протокол определяется позже.

## Зависимости
Только через `gradle/libs.versions.toml`. DI-фреймворк не используется намеренно.
