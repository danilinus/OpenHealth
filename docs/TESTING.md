# Тестовые данные

Проверять интерфейс удобнее на готовых **выдуманных** данных, чем вводить их руками. Для этого в debug-сборке есть
приёмник `SeedReceiver` (`app/src/debug/`): он читает JSON из внешней папки приложения и записывает данные в профиль
с именем «[test] …». В release-сборку он не попадает. Реальные профили не трогает: имя обязано начинаться с `[test]`.

## Как загрузить

Только на эмуляторе или тестовом устройстве с **debug**-сборкой (на телефоне владельца — release, приёмника там нет).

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
  ]
}
```

- `replace` — удалить профиль с таким именем и создать заново (по умолчанию); `false` — добавить в существующий.
- `type` — `BuiltinRecordType` (вид включается сам), `values` — ключи полей из `BuiltinRecordTypes`, числа строками.
- `files` — файлы рядом с JSON во внешней папке приложения; копируются в набор, как прикреплённые пользователем.
