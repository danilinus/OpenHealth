# Модель данных

Все сущности профиля лежат в `profile_<id>.db`. Общие поля каждой сущности: `id` (строковый UUID), `createdAt`, `updatedAt` (epoch millis), `deleted` (мягкое удаление).
Дозировки, остатки и числовые значения записей — `BigDecimal` (в Room и JSON — десятичная строка).
Даты: `LocalDate` ↔ epochDay (Long). Время: epoch millis (Long). Часовой пояс — системный на момент записи.

## Профиль (registry.db)
| Поле | Тип | Описание |
|---|---|---|
| `id` | UUID | |
| `name` | текст | Имя профиля |
| `storageMode` | LOCAL / REMOTE | Где хранятся данные |
| `serverUrl` | текст, nullable | Ссылка на сервер для REMOTE |
| `createdAt`, `updatedAt`, `deleted` | | общие поля |

## Medication — препарат
| Поле | Тип | Описание |
|---|---|---|
| `name` | текст | Название |
| `form` | enum | TABLET, CAPSULE, DROP, INJECTION, SYRUP, POWDER, OTHER |
| `strength` | текст | Например «500 мг» |
| `unit` | текст | Единица учёта, например «таб.» |
| `note` | текст | Заметка |
| `stockAmount` | BigDecimal, nullable | Остаток |
| `stockUnit` | текст | Единица остатка |
| `lowStockThreshold` | BigDecimal, nullable | Порог, при котором уведомить |
| `lowStockNotify` | bool | Уведомлять о низком остатке (по желанию пользователя) |

## Schedule — график приёма
| Поле | Тип | Описание |
|---|---|---|
| `medicationId` | UUID | Препарат |
| `dosage` | BigDecimal | Дозировка одного приёма |
| `dosageUnit` | текст | Единица дозировки |
| `times` | JSON-массив строк `HH:mm` | Несколько приёмов в сутки с одинаковой дозировкой |
| `periodType` | enum | DAILY, EVERY_N_DAYS, WEEKDAYS, CYCLE |
| `periodN` | число | Для EVERY_N_DAYS |
| `weekdayMask` | число (7 бит) | Для WEEKDAYS |
| `takeDays`, `pauseDays` | числа | Для CYCLE |
| `startDate` | LocalDate | Начало |
| `endDate` | LocalDate, nullable | Конец; null = бессрочно |
| `remindersEnabled` | bool | Напоминать |
| `note` | текст | Заметка |

### Периоды приёма
| `periodType` | Когда приём происходит |
|---|---|
| DAILY | Каждый день от `startDate` до `endDate` |
| EVERY_N_DAYS | Дни `startDate + k * periodN` |
| WEEKDAYS | Дни недели из маски: бит 0 — понедельник … бит 6 — воскресенье |
| CYCLE | `takeDays` дней приёма, затем `pauseDays` дней паузы, повтор от `startDate` |

В день приёма по каждому времени из `times` создаётся плановый приём. Вне диапазона `startDate..endDate` приёмов нет.

## DoseEvent — факт приёма
| Поле | Тип | Описание |
|---|---|---|
| `medicationId` | UUID | Препарат |
| `scheduleId` | UUID, nullable | null — ручная запись «выпил» без графика |
| `plannedAt` | epoch millis, nullable | Плановое время; null для ручной записи |
| `takenAt` | epoch millis | Когда отмечено |
| `status` | enum | TAKEN, SKIPPED, MISSED |
| `dosage` | BigDecimal, nullable | Фактическая дозировка |
| `note` | текст | Заметка |

## RecordType — вид записи
| Поле | Тип | Описание |
|---|---|---|
| `name` | текст | Название |
| `builtinKey` | enum, nullable | WEIGHT, BLOOD_PRESSURE, PULSE, MOOD, EXERCISE; null — пользовательский |
| `iconKey` | текст | Ключ значка |
| `fieldsJson` | JSON-массив | Описание полей (ниже) |
| `sortOrder` | число | Порядок в списке |

Поле вида (элемент `fieldsJson`): `key`, `label`, `kind` (NUMBER, TEXT, BOOLEAN, SCALE), `unit` (nullable), `min`, `max` (nullable).

### Встроенные виды
Создаются вместе с профилем.

| `builtinKey` | Поля |
|---|---|
| WEIGHT | `weight` NUMBER, «кг» |
| BLOOD_PRESSURE | `systolic` NUMBER «мм рт. ст.», `diastolic` NUMBER «мм рт. ст.», `pulse` NUMBER «уд/мин» (необязательное) |
| PULSE | `pulse` NUMBER, «уд/мин» |
| MOOD | `score` SCALE 1..5, `note` TEXT |
| EXERCISE | `name` TEXT, `durationMin` NUMBER «мин» |

Пользователь создаёт свои виды (например «Самочувствие», «Сахар в крови») с произвольным набором полей.

## RecordEntry — запись
| Поле | Тип | Описание |
|---|---|---|
| `typeId` | UUID | Вид записи |
| `recordedAt` | epoch millis | Когда произошло |
| `valuesJson` | JSON-объект | `fieldKey -> значение`; числа — строкой BigDecimal |
| `note` | текст | Заметка |

Один механизм для веса, давления, пульса, настроения, упражнений и любых пользовательских записей.

## Правила домена
Пакет `com.example.openhealth.domain`, чистый Kotlin, юнит-тесты на выдуманных данных.

| Компонент | Что делает |
|---|---|
| `ScheduleCalculator` | `occursOn(schedule, date)`, `plannedMoments(schedule, from, to)` — плановые приёмы (дата + время) с учётом периода, `startDate`, `endDate`, `times` |
| `NextReminder` | Следующий момент уведомления после заданного времени для графика |
| `StockCalculator` | Списание остатка при отметке приёма (вычитает `dosage`); прогноз «на сколько дней хватит» (`dailyUsage` = дозировка × приёмов в день с учётом периода); признак «пора уведомить» (остаток ≤ порога и `lowStockNotify`) |
| `RecordValidation` | Проверка значений по полям вида: тип, обязательность, диапазон `min`/`max` |

### Остатки
- Отметка TAKEN уменьшает `stockAmount` на `dosage` приёма; SKIPPED и MISSED остаток не меняют.
- Отмена или удаление отметки TAKEN возвращает остаток.
- Остаток не уходит ниже нуля. `stockAmount = null` — остаток не ведётся, прогноз и уведомление не считаются.
- Все сравнения `BigDecimal` — через `compareTo`, не `equals`.

### Распределение по профилям
Каждый профиль — отдельная БД; препараты, графики, отметки и записи принадлежат ровно одному профилю и не пересекаются.
Удаление профиля = удаление файла `profile_<id>.db`. Настройки темы — общие для приложения, не профильные.
