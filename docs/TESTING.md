# Проверка на устройстве

Анимации и плавность оценивайте на сборке **`fast`**, а не на debug: с флагом `debuggable` Android почти не оптимизирует код,
и Compose дёргается. `fast` собирается без R8, подписана debug-ключом и ставится рядом с основным приложением (id с `.bench`).
После установки её нужно один раз скомпилировать, иначе первое время она тоже будет подтормаживать:

```
./gradlew :app:assembleFast
adb install -r app/build/outputs/apk/fast/app-fast.apk
adb shell cmd package compile -m speed -f com.danilinus.openhealth.bench
```

Чтобы слабый компьютер не перегревался, добавьте к сборке `--max-workers=2 --priority low --configuration-cache -POH_ABI=arm64-v8a`:
последний ключ оставляет в APK одну архитектуру (для телефона с arm64).

Debug остаётся для отладчика и Layout Inspector. Замеры производительности перед выпуском — на `benchmark` (с R8, как релиз).

# Тестовые данные

Проверять интерфейс удобнее на готовых **выдуманных** данных, чем вводить их руками. Для этого в сборках debug и fast есть
приёмник `SeedReceiver` (`app/src/debug/`): он читает JSON из внешней папки приложения и записывает данные в профиль
с именем «[test] …». В release-сборку он не попадает. Реальные профили не трогает: имя обязано начинаться с `[test]`.

## Как загрузить

Только на эмуляторе или тестовом устройстве со сборкой **debug** или **fast** (в release приёмника нет). У fast в командах ниже
id приложения — `com.danilinus.openhealth.bench`.

```
python tools/seed/make_seed.py build/seed                 # seed.json + картинка и PDF без реальных данных
adb shell mkdir -p /sdcard/Android/data/com.danilinus.openhealth/files
adb push build/seed/. /sdcard/Android/data/com.danilinus.openhealth/files/
adb shell am broadcast -a com.danilinus.openhealth.SEED -n com.danilinus.openhealth/com.example.openhealth.debug.SeedReceiver
```

Ответ приходит в `data` широковещательного сообщения: сколько записей, наборов, значений и файлов загружено (и в
`logcat` с тегом `OpenHealthSeed`). Другой файл — `--es file other.json`.

## Формат

```json
{
  "profile": "[test] Демо",
  "replace": true,
  "sex": "MALE",
  "records": [
    {"type": "BLOOD_PRESSURE", "at": "2026-12-01T08:30", "values": {"systolic": "128", "diastolic": "82", "pulse": "70"}}
  ],
  "labs": [
    {"date": "2026-12-04", "name": "Общий анализ крови", "laboratory": "Тест-лаб", "note": "",
     "values": [{"name": "Гемоглобин", "value": "128", "unit": "г/л", "min": "130", "max": "160"}],
     "files": ["test-report.pdf"]}
  ],
  "medications": [
    {"name": "Тестин", "strength": "5 мг", "stock": "25", "dosage": "1", "times": ["11:00"], "start": "2026-11-20", "end": "2027-01-20",
     "take": 21, "pause": 4, "skipped": ["2026-12-01"], "unmarked": ["2026-12-02"]}
  ],
  "references": [
    {"name": "Глюкоза", "unit": "ммоль/л", "min": "3.9", "max": "5.5", "outer": [[null, "6.0"], ["3.0", "6.9"]]}
  ]
}
```

- `replace` — удалить профиль с таким именем и создать заново (по умолчанию); `false` — добавить в существующий.
- `type` — `BuiltinRecordType` (вид включается сам), `values` — ключи полей из `BuiltinRecordTypes`, числа строками.
- `files` — файлы рядом с JSON во внешней папке приложения; копируются в набор, как прикреплённые пользователем.
- `medications` — препарат с одним графиком (без `take`/`pause` — каждый день); прошедшие приёмы отмечены принятыми, кроме `skipped` и `unmarked`. Остаток задаётся как есть, приёмы его не списывают.
- `references` — нормы профиля с настораживающими зонами (жёлтая, оранжевая…) изнутри наружу; `null` — граница как у зоны внутри. Для проверки зон на графиках значения лучше вносить без нормы бланка.

## Бланк для распознавания

`tools/seed/lab_report.html` — выдуманный бланк анализов (таблица, нормы в разных видах, качественная строка, дата
рождения и дата взятия). PDF с текстовым слоем получается печатью в браузере:

```
chrome --headless --no-pdf-header-footer --print-to-pdf=build/seed/lab-report.pdf tools/seed/lab_report.html
adb push build/seed/lab-report.pdf /sdcard/Download/
```

Дальше в наборе — «Прикрепить файл» → Downloads: форма «Распознанные» открывается сама. Ожидается 13 значений (ЛПНП — шкала уровней: норма до 2.59 и ещё 3 зоны, 3.22 в первой, жёлтой; HBsAg
«отрицательно» — в норме «не обнаружено»; цвет мочи — в норме словами, прозрачность «мутная» — «не как в норме», подвал
бланка к последней строке не приклеивается), дата набора из бланка — дата взятия, не дата рождения и не выдачи.
