# Модель данных

Все сущности профиля лежат в `profile_<id>.db`. Общие поля каждой сущности: `id` (строковый UUID), `createdAt`, `updatedAt` (epoch millis), `deleted` (мягкое удаление).
Дозировки, остатки и числовые значения — `BigDecimal` (в Room и JSON — десятичная строка). Ввод принимает и запятую, и точку.
Даты: `LocalDate` ↔ epochDay (Long). Время: epoch millis (Long). Часовой пояс — системный на момент записи.

## Профиль (registry.db)
| Поле | Тип | Описание |
|---|---|---|
| `id` | UUID | |
| `name` | текст | Имя профиля |
| `storageMode` | LOCAL / REMOTE | Где хранятся данные |
| `serverUrl` | текст, nullable | Ссылка на сервер для REMOTE |
| `avatarPath` | текст, nullable | Фото в filesDir; без него — инициалы |
| `lastOpenedAt` | epoch millis, nullable | Для «открывать последний профиль» |
| `createdAt`, `updatedAt`, `deleted` | | общие поля |

## Medication — препарат
| Поле | Тип | Описание |
|---|---|---|
| `name` | текст | Название |
| `form` | enum | TABLET, CAPSULE, DROP, INJECTION, SYRUP, POWDER, OINTMENT, SPRAY, INHALER, PATCH, CREAM, GEL, SERUM, LOZENGE, SUPPOSITORY, OTHER — значок и единица по умолчанию |
| `strength` | текст | Дозировка в упаковке, например «500 мг» |
| `unit` | enum `DoseUnit` | Единица приёма (таб., капс., мл, капли, применение…); подбирается по форме |
| `note` | текст | Заметка |
| `stockAmount` | BigDecimal, nullable | Остаток в единицах приёма; `null` — остаток не ведётся |
| `stockUnit` | enum `DoseUnit` | Равна `unit`: приём списывает ровно свою дозу |
| `lowStockThreshold` | BigDecimal, nullable | Порог уведомления |
| `lowStockNotify` | bool | Уведомлять о низком остатке (по желанию, только если остаток ведётся) |
| `expiryDate` | LocalDate, nullable | Срок годности; за 30 дней и после — предупреждение в карточке |
| `imagePath` | текст, nullable | Картинка; без неё — значок формы |

## Schedule — график приёма
| Поле | Тип | Описание |
|---|---|---|
| `medicationId` | UUID | Препарат; у препарата графиков может быть сколько угодно |
| `dosage` | BigDecimal | Доза одного приёма |
| `dosageUnit` | enum `DoseUnit` | Единица дозы: по умолчанию `unit` препарата; у форм, кроме таблеток, капсул и пастилок, можно выбрать «применение» (`DoseUnitOptions`). Приём в другой единице, чем остаток, остаток не списывает |
| `times` | JSON-массив `HH:mm` | Несколько приёмов в сутки с одинаковой дозой |
| `periodType` | enum | DAILY, EVERY_N_DAYS, WEEKDAYS, CYCLE |
| `periodN` | число | Для EVERY_N_DAYS |
| `weekdayMask` | число (7 бит) | Для WEEKDAYS |
| `takeDays`, `pauseDays` | числа | Для CYCLE |
| `startDate` | LocalDate | Начало |
| `endDate` | LocalDate, nullable | Конец включительно; null = бессрочно |
| `remindersEnabled` | bool | Напоминать |
| `timingNote` | enum | Когда принимать: BY_TIME, до/после/во время еды, натощак, утром, вечером, перед сном, при необходимости, OTHER |
| `note` | текст | Свой текст (обязателен при OTHER) |

### Периоды приёма
| `periodType` | Когда приём происходит |
|---|---|
| DAILY | Каждый день от `startDate` до `endDate` |
| EVERY_N_DAYS | Дни `startDate + k * periodN` |
| WEEKDAYS | Дни недели из маски: бит 0 — понедельник … бит 6 — воскресенье |
| CYCLE | `takeDays` дней приёма, затем `pauseDays` дней паузы, повтор от `startDate` |

В день приёма по каждому времени из `times` создаётся плановый приём. Вне диапазона `startDate..endDate` приёмов нет.

## DoseEvent — отметка приёма
| Поле | Тип | Описание |
|---|---|---|
| `medicationId` | UUID | Препарат |
| `scheduleId` | UUID, nullable | null — ручная отметка «выпил» вне графика |
| `plannedAt` | epoch millis, nullable | Плановый момент; null для ручной отметки |
| `takenAt` | epoch millis | Фактическое время приёма (можно задним числом) |
| `status` | enum | TAKEN, SKIPPED, MISSED — итоговые; PLANNED (отредактирован заранее), SNOOZED (отложен) — ожидающие |
| `snoozedUntil` | epoch millis, nullable | Для SNOOZED: до какого момента отложен |
| `dosage` | BigDecimal, nullable | Фактическая доза |
| `note` | текст | Заметка |

Отметка по графику одна на пару (график, плановый момент).

## RecordType — вид записи
| Поле | Тип | Описание |
|---|---|---|
| `name` | текст | Название |
| `builtinKey` | enum, nullable | WEIGHT, BLOOD_PRESSURE, PULSE, MOOD, EXERCISE, MEDICATION_INTAKE; null — свой вид |
| `iconKey` | текст | Ключ значка |
| `fields` | JSON-массив | Поля (ниже) |
| `sortOrder` | число | Порядок |
| `active`, `activatedAt` | bool, epoch millis | Включён ли вид; момент включения — отсчёт для напоминания |
| `reminder*` | | Напоминание: включено, раз в N дней, время |

Поле вида: `key`, `label`, `kind` (NUMBER, TEXT, BOOLEAN, SCALE), `unit`, `min`, `max`, `required`.

### Встроенные виды
Создаются из шаблона. В новом профиле все стандартные виды сразу включены (`BuiltinRecordTypes.defaults`), лишние
выключаются в листе «Виды» (он открывается из листа новой записи). Если в профиле нет ни одного включённого вида,
первая «Добавить запись» включает стандартные.

| `builtinKey` | Поля |
|---|---|
| WEIGHT | `weight` NUMBER «кг» |
| BLOOD_PRESSURE | `systolic`, `diastolic` NUMBER «мм рт. ст.», `pulse` NUMBER «уд/мин» (необязательное) |
| PULSE | `pulse` NUMBER «уд/мин» |
| MOOD | `score` SCALE 1..5, `note` TEXT |
| EXERCISE | `name` TEXT, `durationMin` NUMBER «мин» |
| TEMPERATURE | `temperature` NUMBER «°C» (не включён по умолчанию) |
| GLUCOSE | `glucose` NUMBER «ммоль/л» (не включён по умолчанию) |
| SATURATION | `saturation` NUMBER «%» (не включён по умолчанию) |
| MEDICATION_INTAKE | устаревший: дублирует отметки приёма, в списке видов показывается, только если уже включён |

## RecordEntry — запись
| Поле | Тип | Описание |
|---|---|---|
| `typeId` | UUID | Вид записи |
| `recordedAt` | epoch millis | Когда произошло |
| `values` | JSON-объект | `fieldKey -> значение`; числа — строкой BigDecimal |
| `note` | текст | Заметка |

## Анализы
| Сущность | Поля |
|---|---|
| `LabPanel` — набор (сдача анализов) | `date`, `name`, `laboratory`, `note` |
| `LabValue` — значение параметра | `panelId`, `parameterName`, `value` BigDecimal, `unit`, `refMin`/`refMax` (необязательные) |

Положение относительно нормы — `LabTrends.flag` (ниже / норма / выше / без нормы); тренд параметра — по датам наборов,
названия сравниваются без учёта регистра.

## Правила домена
Пакет `com.example.openhealth.domain`, чистый Kotlin, юнит-тесты на выдуманных данных.

| Компонент | Что делает |
|---|---|
| `ScheduleCalculator` | `occursOn`, `plannedMoments` — плановые приёмы с учётом периода и дат |
| `NextReminder` | Следующий момент уведомления по графику |
| `DoseActions` | Переходы статусов отметки: принять, пропустить, отложить, снять отсрочку |
| `DoseAttribution` | Ночной порог (по умолчанию 05:00): отметка до порога — к вчерашнему дню; срок, после которого приём пропущен |
| `MissedDoses` | Просроченные слоты для автопропуска и уведомлений |
| `StockCalculator` | Списание остатка, суточный расход, «на сколько дней хватит», признак низкого остатка |
| `RecordValidation` | Проверка значений записи по полям вида |
| `RecordReminders`, `RecordReminderPlanner` | Напоминание о записи вида раз в N дней |
| `ReminderPlanner`, `SnoozePolicy` | Что снять и что поставить в AlarmManager (в том числе уведомления и повторы удалённых графиков); длительности отсрочки |
| `DoseUnitOptions` | Какие единицы дозы доступны графику препарата и списывает ли приём остаток |
| `PeriodOverview` | Сводка за период: отметка каждого дня у препарата (всё / часть / пропуск / ещё идёт) и числовые ряды записей |
| `LabTrends` | Положение значения относительно нормы, ряды параметров |
| `ProfileTabs` | Набор и порядок вкладок профиля |

Состояние карточки приёма в «Дневнике» (`ui/profile/DoseLogic.state`): впереди, пора принять, отложен, принят, пропущен,
не отмечен (порог прошёл). Без отметки приём считается пропущенным только после ночного порога.

### Остатки
- Отметка TAKEN уменьшает `stockAmount` на дозу отметки; SKIPPED и MISSED остаток не меняют.
- Отмена, правка или удаление отметки TAKEN сначала возвращает прежнее списание.
- Остаток не уходит ниже нуля. `stockAmount = null` — остаток не ведётся, прогноз и уведомление не считаются.
- Все сравнения `BigDecimal` — через `compareTo`, не `equals`.

### Распределение по профилям
Каждый профиль — отдельная БД; препараты, графики, отметки, записи и анализы принадлежат ровно одному профилю.
Удаление профиля = удаление файла `profile_<id>.db`. Тема и отсрочка — общие для приложения; ночной порог и вкладки — свои у профиля.
