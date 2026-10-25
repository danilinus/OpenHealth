# Тема и дизайн

Код: `ui/theme/Theme.kt`, настройки — `data/SettingsRepository.kt`, экран — `ui/settings/SettingsScreen.kt`.

- **Material 3 Expressive**: `MaterialExpressiveTheme` + `MotionScheme.expressive()`. Нужен `material3 1.5.x`
  (версия задана в `libs.versions.toml`). API Expressive экспериментальные (`@OptIn(ExperimentalMaterial3ExpressiveApi::class)`);
  при обновлении версий проверять сборку.
- **Monet** (динамические цвета из обоев): `dynamicLight/DarkColorScheme`, Android 12+. На более старых версиях и при выключенном
  переключателе — запасная палитра.
- **AMOLED**: переключатель в настройках; действует в тёмной теме и поверх Monet. `ColorScheme.toAmoled()` делает
  `background/surface/surfaceDim/surfaceContainerLowest` чисто чёрными, остальные контейнеры слегка приподнимает, акценты не трогает.
- Режим темы: системная / светлая / тёмная.
- Edge-to-edge включён; цвет иконок системных панелей выставляется из выбранной темы.
- XML-тема окна нужна только до первой отрисовки Compose.

## Правило токенов
В UI только `MaterialTheme.colorScheme.*` и типографика `MaterialTheme.typography.*`. Хардкод-цвета запрещены — иначе Monet и AMOLED не применятся.
Статусы приёма: принято — `primary`/`primaryContainer`, пропущено — `error`/`errorContainer`, пропуск без отметки — нейтральные `surfaceVariant`/`onSurfaceVariant`.

## Компоненты Material 3 Expressive (material3 1.5)
- **Верхние панели**: `LargeFlexibleTopAppBar` (списки, настройки), `MediumFlexibleTopAppBar` (экран профиля) с заголовком, подзаголовком и сворачиванием при прокрутке.
- **Навигация**: `ShortNavigationBar` с подписями у каждого раздела.
- **FAB-меню**: `FloatingActionButtonMenu` + `ToggleFloatingActionButton` («+» → Препарат / Запись / Отметить приём, у пунктов подписи).
- **Списки**: `SegmentedListItem` + `ListItemDefaults.segmentedShapes` (сегменты с крупными скруглениями по краям группы).
- **Кнопки**: `ToggleButton` в связанной группе (`ButtonGroupDefaults.connected*ButtonShapes`) — вид записи, период, тема. `ButtonDefaults.shapes()`, `IconButtonDefaults.shapes()`.
- **Прочее**: `LoadingIndicator`, эмфатическая типографика (`titleMediumEmphasized`, …), `Switch` с галочкой.
- **Подсказки**: каждая кнопка без текста — `TooltipIconButton` (долгое нажатие показывает подпись, она же — описание для TalkBack).

## Диалоги и листы
Правка — нижние листы (`ModalBottomSheet`), а не диалоги. Подтверждения — `ConfirmDialog` (`ui/common/Components.kt`): значок над заголовком, заголовок и текст по центру, опасное действие — красная кнопка, «Отмена» — текстовая.

## Действия над элементами списков
Свайпов для удаления нет. Касание — открыть/править, **удерживание** — меню (Изменить, Удалить) с тактильным откликом;
после удаления появляется «Отменить». Меню: `DropdownMenuPopup` + `DropdownMenuGroup`, опасное действие красным в отдельной группе.

## Навигация и жест «назад»
Переходы NavHost пустые, движение рисует обёртка экрана одним `graphicsLayer` из одного числа «сдвиг» 0…1:
верхний экран едет по горизонтали со скруглением и тенью, нижний слегка сдвинут (параллакс) и затемнён `colorScheme.scrim`.
Вперёд — пружина, назад — линейный tween, перематываемый по прогрессу жеста (пружины для «назад» не использовать).
Навигация срабатывает только с экрана в состоянии RESUMED (двойной тап не открывает два экрана). Экраны непрозрачны.
`android:enableOnBackInvokedCallback="true"` (Android 14+).

## Адаптивность
- Ширина окна ≥ 600 dp: нижняя панель заменяется боковой `WideNavigationRail`, содержимое ограничено по ширине.
- Высота окна < 480 dp (альбомная ориентация телефона): вместо крупной панели — компактная `TopAppBar`.
- Проверять: тёмная тема, AMOLED, шрифт ×1.3–1.5, альбомная ориентация, планшет.

## Плавность
- Вычисления вне главного потока (`Dispatchers.Default`).
- Пока данные читаются — заглушки-скелетоны, затем `Crossfade`.
- Списки анимируют вставку/удаление/перестановку (`animateItem`).
- Кнопка «+» прячется при прокрутке вниз и возвращается при прокрутке вверх.
