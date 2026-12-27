@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import com.example.openhealth.ui.common.ReleaseFocusOnScroll
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.Icons
import com.example.openhealth.ui.common.AppTextField
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Tune
import com.example.openhealth.domain.Medication
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openhealth.R
import com.example.openhealth.ui.common.FitText
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.domain.DoseUnit
import com.example.openhealth.domain.MeasurementSlot
import com.example.openhealth.domain.RecordEntry
import com.example.openhealth.domain.RecordType
import com.example.openhealth.domain.RecordValidation
import com.example.openhealth.domain.TimingNote
import com.example.openhealth.domain.HEALTH_CONNECT_NOTE
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.DayDialog
import com.example.openhealth.ui.common.DiscardGuardSheet
import com.example.openhealth.ui.common.MedicationIcon
import com.example.openhealth.ui.common.TimeDialog
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.formatDate
import com.example.openhealth.ui.common.formatTime
import com.example.openhealth.ui.common.parseAmount
import com.example.openhealth.ui.common.rememberHaptics
import com.example.openhealth.ui.common.toEpochMillis
import com.example.openhealth.ui.common.toLocalDateTime
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID

/** Варианты «Отложить», в минутах. 60 подписывается как «1 час». Своё время — последним пунктом. */
private val SnoozeChoices = listOf(5, 10, 15, 30, 60)

/** Статусы, при которых приём ещё можно отложить или пропустить. */
private val PendingStatuses = setOf(DoseStatus.PLANNED, DoseStatus.SNOOZED)

/** Единицы, у которых шаг дозы дробный: жидкости и массы. */
internal val FractionalUnits = setOf(DoseUnit.ML, DoseUnit.MG, DoseUnit.G, DoseUnit.MCG, DoseUnit.ML_SOLUTION)

internal val ButtonHeight = 56.dp
internal val TakeHeight = 64.dp

/** Стрелка составной кнопки: значок 28 dp и отступы слева 2 dp, справа 6 dp; ширина по содержимому. */
private val ArrowIconSize = 28.dp
private val ArrowStartMargin = 1.dp
private val ArrowEndMargin = 4.dp
private val ArrowWidth = ArrowStartMargin + ArrowIconSize + ArrowEndMargin

/**
 * Форма стрелки составной кнопки: слева малое скругление, справа полукруг на всю высоту. Обычный `RoundedCornerShape`
 * ужимает радиус до половины ширины, а стрелка уже, чем выше, поэтому контур строим сами.
 */
private val ArrowButtonShape = object : Shape {
	override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
		val inner = with(density) { 4.dp.toPx() }.coerceAtMost(size.width / 2)
		val outer = (size.height / 2).coerceAtMost(size.width - inner)
		val path = Path().apply {
			moveTo(inner, 0f)
			lineTo(size.width - outer, 0f)
			arcTo(Rect(size.width - 2 * outer, 0f, size.width, 2 * outer), -90f, 90f, false)
			lineTo(size.width, size.height - outer)
			arcTo(Rect(size.width - 2 * outer, size.height - 2 * outer, size.width, size.height), 0f, 90f, false)
			lineTo(inner, size.height)
			arcTo(Rect(0f, size.height - 2 * inner, 2 * inner, size.height), 90f, 90f, false)
			lineTo(0f, inner)
			arcTo(Rect(0f, 0f, 2 * inner, 2 * inner), 180f, 90f, false)
			close()
		}
		return Outline.Generic(path)
	}
}

/** Измерение в окне: вид, плановый слот (`null` — запись вне графика) и правимая запись (`null` — новая). */
data class MeasurementItem(val type: RecordType, val slot: MeasurementSlot?, val existing: RecordEntry?)

/**
 * Что внесено в окне: принятые приёмы с дозой, записи измерений, общее время и заметка. [note] = `null` — заметку не
 * трогать (в окне нескольких пунктов её нет).
 */
data class IntakeOutcome(val doses: List<Pair<PlannedDose, BigDecimal>>, val records: List<RecordEntry>, val takenAt: Long, val note: String?)

/** Пункт окна: приём лекарства или измерение. */
private sealed interface Entry {
	val key: String

	/** Плановый момент, epoch millis; `null` — пункт вне графика. */
	val plannedAt: Long?

	class Dose(val dose: PlannedDose) : Entry {
		override val key = "d:${dose.schedule.id}@${dose.plannedAt}"
		override val plannedAt: Long = dose.plannedAt
	}

	class Measure(val item: MeasurementItem) : Entry {
		override val key = "m:${item.type.id}:${item.slot?.scheduleId}@${item.slot?.moment}"
		override val plannedAt: Long? = item.slot?.moment?.toEpochMillis()
	}
}

/**
 * Единое окно отметки: приём лекарства, измерение, запись вне графика — один и тот же лист. Сверху пункт (значок,
 * название, плановое время), ниже плитки «время» и «доза» или «дата», значения измерения и заметка. Внизу «Отложить»
 * (всплывающий выбор срока), «Пропустить» и крупное подтверждение. Если пунктов несколько (объединённая карточка,
 * уведомление), у каждого своя галочка и своё поле (доза или значения), время общее, а кнопки действуют на отмеченные.
 * [onReset] есть, только если приём уже отмечен. [typeChoices] — новая запись: вид выбирается по касанию заголовка.
 * [initialAt] — момент записи (день, выбранный в «Дневнике»), `null` — сейчас.
 */
@Composable
fun IntakeSheet(
	doses: List<PlannedDose>,
	measurements: List<MeasurementItem>,
	snoozeMinutes: Int,
	onDismiss: () -> Unit,
	onConfirm: (IntakeOutcome) -> Unit,
	onSkip: (doses: List<PlannedDose>, slots: List<MeasurementSlot>, note: String?) -> Unit,
	onSnooze: (doses: List<PlannedDose>, slots: List<MeasurementSlot>, minutes: Int) -> Unit,
	onSnoozeAt: (doses: List<PlannedDose>, slots: List<MeasurementSlot>, atMillis: Long) -> Unit,
	/** «На завтра» для плановых измерений: сегодняшнее закрывается без записи, следующее придёт по графику. `null` — пункта нет. */
	onPostponeToTomorrow: ((slots: List<MeasurementSlot>) -> Unit)? = null,
	onReset: (() -> Unit)? = null,
	initialAt: LocalDateTime? = null,
	typeChoices: List<RecordType>? = null,
	onManageTypes: () -> Unit = {},
	/** Последние значения по каждому виду (typeId → значения): новая запись начинается с них. */
	previousValues: Map<String, Map<String, String>> = emptyMap(),
	/** Ночной порог профиля: до него «сегодня» в логике приёмов — ещё вчерашний день. */
	nightThreshold: LocalTime = com.example.openhealth.domain.DoseAttribution.DEFAULT_THRESHOLD,
	/**
	 * Плановое измерение уже внесено помимо этого окна (например, пришло из Health Connect): вместо ввода окно показывает
	 * большую галочку и через пару секунд закрывается само.
	 */
	recordedElsewhere: Boolean = false,
) {
	val colors = MaterialTheme.colorScheme
	val haptics = rememberHaptics()
	var closeNow by remember { mutableStateOf(false) }
	LaunchedEffect(recordedElsewhere) {
		if (!recordedElsewhere) return@LaunchedEffect
		haptics.confirm()
		kotlinx.coroutines.delay(RECORDED_ELSEWHERE_MILLIS)
		closeNow = true
	}

	// Вид новой записи выбирается в самом окне; остальные пункты задаются снаружи
	var typeId by remember { mutableStateOf(measurements.firstOrNull()?.type?.id) }
	val entries = remember(doses, measurements, typeId, typeChoices) {
		val shown = measurements.map { item ->
			val chosen = if (typeChoices != null && item.existing == null && item.slot == null) typeChoices.firstOrNull { it.id == typeId } else null
			Entry.Measure(if (chosen != null) item.copy(type = chosen) else item)
		}
		(doses.map { Entry.Dose(it) } + shown).sortedBy { it.plannedAt ?: Long.MAX_VALUE }
	}
	val single = entries.size == 1
	val only = entries.singleOrNull()

	var selected by remember { mutableStateOf(entries.map { it.key }.toSet()) }
	val amounts = remember { mutableStateMapOf<String, String>() }
	val fieldValues = remember { mutableStateMapOf<String, Map<String, String>>() }
	val chosen = if (single) entries else entries.filter { it.key in selected }

	val existingDose = (only as? Entry.Dose)?.dose?.event
	val existingRecord = (only as? Entry.Measure)?.item?.existing
	var note by remember { mutableStateOf(existingDose?.note ?: existingRecord?.userNote.orEmpty()) }
	var attempted by remember { mutableStateOf(false) }
	var snoozeMenu by remember { mutableStateOf(false) }
	var customTime by remember { mutableStateOf(false) }
	var rescheduleTime by remember { mutableStateOf(false) }
	var editingTime by remember { mutableStateOf(false) }
	var editingDay by remember { mutableStateOf(false) }
	var pickingType by remember { mutableStateOf(false) }

	// Фактическое время: у уже принятого — его прежнее, у правимой записи — её, у остальных — «сейчас» в момент нажатия
	val knownAt = existingDose?.takeIf { it.status == DoseStatus.TAKEN }?.takenAt?.toLocalDateTime()
		?: existingRecord?.recordedAt?.toLocalDateTime()
		?: initialAt
	var intake by remember { mutableStateOf(knownAt ?: LocalDateTime.now()) }
	var intakeNow by remember { mutableStateOf(knownAt == null) }
	val initialIntake = remember { intake }
	val initialIntakeNow = remember { intakeNow }
	val future = !intakeNow && intake.isAfter(LocalDateTime.now())
	// Пока время не выбрано руками, показываем текущее и обновляем его каждую минуту
	val clock by produceState(LocalTime.now()) {
		while (true) {
			value = LocalTime.now()
			kotlinx.coroutines.delay(60_000L - (value.second * 1000L + value.nano / 1_000_000))
		}
	}

	val nowMillis = System.currentTimeMillis()
	val pending = entries.all { entry ->
		when (entry) {
			is Entry.Dose -> entry.dose.event == null || entry.dose.event.status in PendingStatuses
			is Entry.Measure -> entry.item.slot != null && !entry.item.slot.closed
		}
	}
	val chosenDoses = chosen.filterIsInstance<Entry.Dose>().map { it.dose }
	val chosenSlots = chosen.filterIsInstance<Entry.Measure>().mapNotNull { it.item.slot }
	// Отложить можно только то, время чего уже наступило; приём впереди можно перенести на другое время
	val canSnooze = pending && chosen.isNotEmpty() && chosen.all { (it.plannedAt ?: 0L) <= nowMillis }
	val canReschedule = pending && single && !canSnooze
	val count = chosen.size
	val snoozeChoose = stringResource(R.string.dose_snooze_choose)

	fun amountOf(entry: Entry.Dose): BigDecimal =
		parseAmount(amounts[entry.key] ?: formatAmount(entry.dose.event?.dosage ?: entry.dose.schedule.dosage)) ?: BigDecimal.ZERO

	fun valuesOf(entry: Entry.Measure): Map<String, String> =
		fieldValues[entry.key] ?: initialValues(entry.item.type, entry.item.existing, previousValues[entry.item.type.id])

	fun errorsOf(entry: Entry.Measure) = RecordValidation.validate(entry.item.type.fields, canonicalValues(entry.item.type, valuesOf(entry)))

	val recordIds = remember { HashMap<String, String>() }

	fun confirm() {
		val invalid = chosen.any { entry ->
			when (entry) {
				is Entry.Dose -> amountOf(entry).signum() <= 0
				is Entry.Measure -> errorsOf(entry).isNotEmpty()
			}
		}
		val at = if (intakeNow) LocalDateTime.now() else intake
		if (invalid || at.isAfter(LocalDateTime.now())) {
			attempted = true
			return
		}
		haptics.confirm()
		val takenAt = at.toEpochMillis()
		val text = if (single) note.trim() else null
		onConfirm(
			IntakeOutcome(
				doses = chosen.filterIsInstance<Entry.Dose>().map { it.dose to amountOf(it) },
				records = chosen.filterIsInstance<Entry.Measure>().map { entry ->
					RecordEntry(
						id = entry.item.existing?.id ?: recordIds.getOrPut(entry.key) { UUID.randomUUID().toString() },
						typeId = entry.item.type.id,
						recordedAt = takenAt,
						values = canonicalValues(entry.item.type, valuesOf(entry)),
						// Пометка источника не теряется, если пользователь не написал свою заметку
						note = if (entry.item.existing?.fromHealthConnect == true && text.isNullOrBlank()) HEALTH_CONNECT_NOTE else text ?: entry.item.existing?.note.orEmpty(),
						createdAt = entry.item.existing?.createdAt ?: 0,
					)
				},
				takenAt = takenAt,
				note = text,
			),
		)
	}

	// Несохранённый ввод: дозы, значения измерений, заметка или время, изменённые руками
	val dirty = amounts.isNotEmpty() ||
		entries.filterIsInstance<Entry.Measure>().any { e -> fieldValues[e.key]?.let { it != initialValues(e.item.type, e.item.existing, previousValues[e.item.type.id]) } == true } ||
		note != (existingDose?.note ?: existingRecord?.userNote.orEmpty()) ||
		intakeNow != initialIntakeNow || intake != initialIntake
	// Измерение уже внесено: ввод не нужен, и закрытию ничего не мешает
	DiscardGuardSheet(dirty = dirty && !recordedElsewhere, onDismiss = onDismiss, closeRequested = closeNow) {
		if (recordedElsewhere) {
			RecordedElsewhere((only as? Entry.Measure)?.item?.type?.name)
		} else Column(Modifier.navigationBarsPadding().padding(horizontal = 24.dp).padding(top = 4.dp, bottom = 16.dp)) {
			val scroll = rememberScrollState()
			ReleaseFocusOnScroll(scroll.interactionSource)
			// Содержимое прокручивается, кнопки действий внизу всегда на виду
			Column(
				Modifier.weight(1f, fill = false).verticalScroll(scroll),
				verticalArrangement = Arrangement.spacedBy(20.dp),
			) {
				if (only != null) {
					EntryHeader(
						entry = only,
						chooser = typeChoices != null && only is Entry.Measure && only.item.existing == null && only.item.slot == null,
						onChoose = { pickingType = true },
					)
				} else {
					Text(
						stringResource(
							when {
								chosenDoses.size == doses.size && measurements.isEmpty() -> R.string.dose_group_title
								doses.isEmpty() -> R.string.measurement_group_title
								else -> R.string.intake_group_title
							},
						),
						style = MaterialTheme.typography.headlineSmall,
					)
				}

				if (single) {
					Row(Modifier.fillMaxWidth().height(96.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
						Tile(
							label = stringResource(if (only is Entry.Dose) R.string.dose_taken_at else R.string.record_time),
							modifier = Modifier.weight(1f),
							onClick = { editingTime = true },
						) {
							TimeText(formatTime(if (intakeNow) clock else intake.toLocalTime()), future)
						}
						when (only) {
							is Entry.Dose -> Tile(label = stringResource(R.string.dose_amount), modifier = Modifier.weight(1.4f)) {
								val text = amounts[only.key] ?: formatAmount(only.dose.event?.dosage ?: only.dose.schedule.dosage)
								val step = if (only.dose.schedule.dosageUnit in FractionalUnits) BigDecimal("0.5") else BigDecimal.ONE
								AmountStepper(
									text = text,
									unit = stringResource(doseUnitRes(only.dose.schedule.dosageUnit)),
									onText = { amounts[only.key] = it },
									onLess = { haptics.tick(); amounts[only.key] = formatAmount((amountOf(only) - step).max(BigDecimal.ZERO)) },
									onMore = { haptics.tick(); amounts[only.key] = formatAmount(amountOf(only) + step) },
								)
							}
							is Entry.Measure -> Tile(label = stringResource(R.string.record_date), modifier = Modifier.weight(1.2f), onClick = { editingDay = true }) {
								Text(
									formatDate(intake.toLocalDate()),
									style = MaterialTheme.typography.titleLarge,
									maxLines = 1,
									softWrap = false,
									autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 22.sp),
								)
							}
							null -> Unit
						}
					}
					if (only is Entry.Measure) {
						RecordFieldInputs(
							type = only.item.type,
							values = valuesOf(only),
							errors = errorsOf(only),
							attempted = attempted,
							onChange = { fieldValues[only.key] = it },
							previous = previousValues[only.item.type.id],
						)
					}
					// Заметка встроенного вида «Настроение» уже есть среди его полей — общую не дублируем
					if (only !is Entry.Measure || only.item.type.fields.none { it.key == "note" }) {
						AppTextField(
							value = note,
							onValueChange = { note = it },
							label = { Text(stringResource(R.string.note)) },
							placeholder = { Text(stringResource(R.string.dose_note_hint)) },
							leadingIcon = { Icon(Icons.Rounded.EditNote, contentDescription = null) },
							maxLines = 3,
							keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
							shape = MaterialTheme.shapes.large,
							modifier = Modifier.fillMaxWidth(),
						)
					}
				} else {
					entries.forEachIndexed { index, entry ->
						EntryCard(
							entry = entry,
							checked = entry.key in selected,
							onChecked = { selected = if (it) selected + entry.key else selected - entry.key },
							amount = (entry as? Entry.Dose)?.let { amounts[it.key] ?: formatAmount(it.dose.event?.dosage ?: it.dose.schedule.dosage) },
							onAmount = { amounts[entry.key] = it },
							values = (entry as? Entry.Measure)?.let { valuesOf(it) },
							errors = (entry as? Entry.Measure)?.let { errorsOf(it) }.orEmpty(),
							attempted = attempted,
							onValues = { fieldValues[entry.key] = it },
							last = index == entries.lastIndex,
						)
					}
					Tile(label = stringResource(R.string.dose_group_time), modifier = Modifier.fillMaxWidth().height(80.dp), onClick = { editingTime = true }, centered = true) {
						TimeText(formatTime(if (intakeNow) clock else intake.toLocalTime()), future)
					}
				}

				if (attempted && future) {
					Text(stringResource(R.string.dose_intake_future), style = MaterialTheme.typography.bodySmall, color = colors.error)
				} else if (attempted && single && only is Entry.Dose && amountOf(only).signum() <= 0) {
					Text(stringResource(R.string.error_dosage), style = MaterialTheme.typography.bodySmall, color = colors.error)
				}
			}

			// Кнопки действий не прилипают к содержимому
			Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
				if (pending) {
					Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
						if (canSnooze) {
							BoxWithConstraints(Modifier.weight(1f)) {
								// Составная кнопка: левая часть сразу откладывает на срок по умолчанию, стрелка справа открывает выбор срока
								SplitButtonLayout(
									modifier = Modifier.fillMaxWidth().height(ButtonHeight),
									spacing = 2.dp,
									leadingButton = {
										SplitButtonDefaults.TonalLeadingButton(
											onClick = { haptics.tick(); onSnooze(chosenDoses, chosenSlots, snoozeMinutes) },
											enabled = count > 0,
											// стрелка (ArrowWidth) и зазор 1 dp между частями: левая часть занимает всё остальное
											modifier = Modifier.fillMaxHeight().width(maxWidth - ArrowWidth - 1.dp),
											contentPadding = PaddingValues(start = 10.dp, end = 4.dp),
										) {
											Icon(ActionIcons.postpone, contentDescription = null, modifier = Modifier.size(20.dp))
											Spacer(Modifier.width(4.dp))
											Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
												Text(
													stringResource(R.string.dose_snooze),
													style = MaterialTheme.typography.titleMedium,
													maxLines = 1,
													softWrap = false,
													autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 16.sp),
												)
												Text(
													if (snoozeMinutes == 60) stringResource(R.string.dose_hour) else pluralStringResource(R.plurals.dose_minutes_plural, snoozeMinutes, snoozeMinutes),
													style = MaterialTheme.typography.labelSmall,
													maxLines = 1,
													softWrap = false,
													autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 12.sp),
												)
											}
										}
									},
									trailingButton = {
										// Своя стрелка вместо стандартной: у библиотечной форма на узкой кнопке не даёт полукруга справа
										Surface(
											onClick = { haptics.tick(); snoozeMenu = true },
											enabled = count > 0,
											shape = ArrowButtonShape,
											color = colors.secondaryContainer,
											contentColor = colors.onSecondaryContainer,
											modifier = Modifier.fillMaxHeight().semantics { contentDescription = snoozeChoose },
										) {
											Box(Modifier.fillMaxHeight().padding(start = ArrowStartMargin, end = ArrowEndMargin), contentAlignment = Alignment.Center) {
												Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(ArrowIconSize))
											}
										}
									},
								)
							}
						}
						if (canReschedule) {
							FilledTonalButton(
								onClick = { haptics.tick(); rescheduleTime = true },
								shapes = ButtonDefaults.shapes(),
								modifier = Modifier.weight(1f).height(ButtonHeight),
								contentPadding = PaddingValues(horizontal = 8.dp),
							) {
								Icon(ActionIcons.postpone, contentDescription = null, modifier = Modifier.size(20.dp))
								Spacer(Modifier.width(6.dp))
								ActionLabel(stringResource(R.string.dose_reschedule))
							}
						}
						OutlinedButton(
							onClick = { haptics.tick(); onSkip(chosenDoses, chosenSlots, if (single) note.trim() else null) },
							enabled = count > 0,
							shapes = ButtonDefaults.shapes(),
							modifier = Modifier.weight(1f).height(ButtonHeight),
							contentPadding = PaddingValues(horizontal = 8.dp),
						) {
							Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(20.dp))
							Spacer(Modifier.width(6.dp))
							ActionLabel(withCount(stringResource(R.string.dose_skip), count, single))
						}
					}
				}
				Button(
					contentPadding = PaddingValues(horizontal = 24.dp, vertical = 0.dp),
					onClick = { confirm() },
					enabled = count > 0,
					shapes = ButtonDefaults.shapes(),
					modifier = Modifier.fillMaxWidth().height(TakeHeight),
				) {
					Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(28.dp))
					Spacer(Modifier.width(10.dp))
					val label = when {
						!pending -> stringResource(R.string.save)
						doses.isEmpty() -> stringResource(R.string.save)
						measurements.isEmpty() -> stringResource(R.string.dose_take)
						else -> stringResource(R.string.intake_confirm)
					}
					// Обрезаем пустые поля строки сверху и снизу, чтобы текст стоял ровно по центру кнопки
					Text(
						withCount(label, count, single),
						style = MaterialTheme.typography.titleLargeEmphasized.copy(
							lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
							platformStyle = PlatformTextStyle(includeFontPadding = false),
						),
						maxLines = 1,
					)
				}
				if (onReset != null) {
					TextButton(onClick = onReset, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) {
						Text(stringResource(R.string.dose_reset), color = colors.error)
					}
				}
			}
		}
	}

	// Меню создаётся вне листа: окно затемняет экран позади, а варианты остаются в фокусе
	SnoozeMenu(
		expanded = snoozeMenu,
		defaultMinutes = snoozeMinutes,
		onDismiss = { snoozeMenu = false },
		onPick = { snoozeMenu = false; onSnooze(chosenDoses, chosenSlots, it) },
		onCustom = { snoozeMenu = false; customTime = true },
		onTomorrow = onPostponeToTomorrow?.takeIf { chosenDoses.isEmpty() && chosenSlots.isNotEmpty() }?.let { postpone -> { snoozeMenu = false; postpone(chosenSlots) } },
	)
	if (editingTime) {
		TimeDialog(
			initial = if (intakeNow) LocalTime.now() else intake.toLocalTime(),
			onConfirm = { picked ->
				editingTime = false
				val now = LocalDateTime.now()
				var at = LocalDateTime.of(if (intakeNow) now.toLocalDate() else intake.toLocalDate(), picked)
				// После полуночи, до ночного порога, «вечернее» время относится ко вчерашнему дню: он ещё не закончился
				if (intakeNow && at.isAfter(now) && now.toLocalTime().isBefore(nightThreshold) && !picked.isBefore(nightThreshold)) at = at.minusDays(1)
				intake = at
				intakeNow = false
			},
			onDismiss = { editingTime = false },
		)
	}
	if (editingDay) {
		DayDialog(
			initial = intake.toLocalDate(),
			onConfirm = { picked ->
				editingDay = false
				intake = LocalDateTime.of(picked, if (intakeNow) LocalTime.now().withSecond(0).withNano(0) else intake.toLocalTime())
				intakeNow = false
			},
			onDismiss = { editingDay = false },
		)
	}
	if (rescheduleTime && only?.plannedAt != null) {
		TimeDialog(
			initial = only.plannedAt!!.toLocalDateTime().toLocalTime(),
			onConfirm = { picked -> rescheduleTime = false; onSnoozeAt(chosenDoses, chosenSlots, rescheduleAtMillis(only.plannedAt!!, picked)) },
			onDismiss = { rescheduleTime = false },
		)
	}
	if (customTime) {
		TimeDialog(
			initial = LocalTime.now().plusMinutes(30),
			onConfirm = { picked -> customTime = false; onSnoozeAt(chosenDoses, chosenSlots, snoozeAtMillis(picked)) },
			onDismiss = { customTime = false },
		)
	}
	if (pickingType && typeChoices != null) {
		TypePickerDialog(
			types = typeChoices,
			selectedId = typeId,
			onPick = { pickingType = false; typeId = it },
			onManage = { pickingType = false; onManageTypes() },
			onDismiss = { pickingType = false },
		)
	}
}

/** Подпись к числу выбранных пунктов: «Пропустить (2)»; у единственного пункта число не нужно. */
@Composable
private fun withCount(label: String, count: Int, single: Boolean): String =
	if (single) label else stringResource(R.string.intake_with_count, label, count)

@Composable
private fun ActionLabel(text: String) {
	Text(
		text,
		style = MaterialTheme.typography.titleMedium,
		maxLines = 1,
		softWrap = false,
		autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 16.sp),
	)
}

@Composable
internal fun TimeText(text: String, error: Boolean) {
	Text(
		text,
		style = MaterialTheme.typography.displaySmall,
		maxLines = 1,
		softWrap = false,
		autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 36.sp),
		color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
	)
}

/** Значок вида записи в круге: как значок препарата, но из значка вида. */
@Composable
private fun TypeCircle(type: RecordType, size: androidx.compose.ui.unit.Dp) {
	Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(size)) {
		Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
			Icon(recordIcon(type), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(size / 2))
		}
	}
}

/**
 * Шапка окна с одним пунктом: значок, название и плановое время; у новой записи ([chooser]) шапка — кнопка выбора вида.
 */
/** Сколько показывать галочку «измерение уже внесено», прежде чем окно закроется. */
private const val RECORDED_ELSEWHERE_MILLIS = 2_000L

/** Измерение уже внесено: круг выпрыгивает, в нём прорисовывается галочка; под ней — что именно внесено. */
@Composable
private fun RecordedElsewhere(typeName: String?) {
	val colors = MaterialTheme.colorScheme
	val circle = remember { Animatable(0f) }
	val tick = remember { Animatable(0f) }
	LaunchedEffect(Unit) {
		circle.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
	}
	LaunchedEffect(Unit) {
		kotlinx.coroutines.delay(180)
		tick.animateTo(1f, tween(durationMillis = 420))
	}
	Column(
		Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(top = 24.dp, bottom = 56.dp),
		horizontalAlignment = Alignment.CenterHorizontally,
		verticalArrangement = Arrangement.spacedBy(20.dp),
	) {
		Canvas(Modifier.size(136.dp).graphicsLayer { scaleX = circle.value; scaleY = circle.value }) {
			drawCircle(colors.primaryContainer)
			val check = Path().apply {
				moveTo(size.width * 0.29f, size.height * 0.52f)
				lineTo(size.width * 0.44f, size.height * 0.66f)
				lineTo(size.width * 0.72f, size.height * 0.37f)
			}
			val measure = PathMeasure().apply { setPath(check, false) }
			val drawn = Path()
			measure.getSegment(0f, measure.length * tick.value, drawn, true)
			drawPath(drawn, colors.onPrimaryContainer, style = Stroke(width = size.width * 0.08f, cap = StrokeCap.Round, join = StrokeJoin.Round))
		}
		Text(stringResource(R.string.measurement_already_recorded), style = MaterialTheme.typography.headlineSmallEmphasized, textAlign = TextAlign.Center)
		if (typeName != null) {
			Text(typeName, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
		}
	}
}

@Composable
private fun EntryHeader(entry: Entry, chooser: Boolean, onChoose: () -> Unit) {
	val colors = MaterialTheme.colorScheme
	Row(
		Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).then(if (chooser) Modifier.clickable(onClick = onChoose) else Modifier),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(16.dp),
	) {
		when (entry) {
			is Entry.Dose -> MedicationIcon(entry.dose.medication, size = 64.dp)
			is Entry.Measure -> TypeCircle(entry.item.type, 64.dp)
		}
		Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
			when (entry) {
				is Entry.Dose -> {
					val dose = entry.dose
					val planned = formatTime(dose.plannedAt.toLocalDateTime().toLocalTime())
					val timing = dose.schedule.timingNote.takeIf { it != TimingNote.BY_TIME }?.let {
						if (it == TimingNote.OTHER) dose.schedule.note.takeIf { n -> n.isNotBlank() } else stringResource(timingLabel(it))
					}
					Text(dose.medication.name, style = MaterialTheme.typography.headlineSmallEmphasized)
					Text(
						listOfNotNull(stringResource(R.string.dose_at_time, planned), timing).joinToString(" · "),
						style = MaterialTheme.typography.bodyMedium,
						color = colors.onSurfaceVariant,
					)
					val snoozedUntil = dose.event?.takeIf { it.status == DoseStatus.SNOOZED }?.snoozedUntil
					if (snoozedUntil != null) {
						Text(
							stringResource(R.string.dose_snoozed_until, formatTime(snoozedUntil.toLocalDateTime().toLocalTime())),
							style = MaterialTheme.typography.labelLarge,
							color = colors.tertiary,
						)
					}
				}
				is Entry.Measure -> {
					Text(entry.item.type.name, style = MaterialTheme.typography.headlineSmallEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
					val slot = entry.item.slot
					val sub = when {
						slot != null -> stringResource(R.string.measurement_at_time, formatTime(slot.moment.toLocalTime()))
						chooser -> stringResource(R.string.record_type_change)
						else -> null
					}
					if (sub != null) Text(sub, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
				}
			}
		}
		if (chooser) Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(32.dp))
	}
}

/** Карточка пункта в окне нескольких: галочка, название и время; у отмеченного — доза или значения измерения. */
@Composable
private fun EntryCard(
	entry: Entry,
	checked: Boolean,
	onChecked: (Boolean) -> Unit,
	amount: String?,
	onAmount: (String) -> Unit,
	values: Map<String, String>?,
	errors: Map<String, com.example.openhealth.domain.RecordFieldError>,
	attempted: Boolean,
	onValues: (Map<String, String>) -> Unit,
	last: Boolean,
) {
	val colors = MaterialTheme.colorScheme
	val haptics = rememberHaptics()
	Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
		Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
			Row(
				Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).clickable { onChecked(!checked) },
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(14.dp),
			) {
				when (entry) {
					is Entry.Dose -> MedicationIcon(entry.dose.medication, size = 44.dp)
					is Entry.Measure -> TypeCircle(entry.item.type, 44.dp)
				}
				Column(Modifier.weight(1f)) {
					val time = (entry.plannedAt ?: 0L).toLocalDateTime().toLocalTime()
					when (entry) {
						is Entry.Dose -> {
							Text(entry.dose.medication.name, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
							Text(formatTime(time), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
						}
						is Entry.Measure -> {
							Text(entry.item.type.name, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
							Text(formatTime(time), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
						}
					}
				}
				Checkbox(checked = checked, onCheckedChange = onChecked)
			}
			if (checked) {
				when (entry) {
					is Entry.Dose -> {
						val unit = entry.dose.schedule.dosageUnit
						val step = if (unit in FractionalUnits) BigDecimal("0.5") else BigDecimal.ONE
						val current = parseAmount(amount.orEmpty()) ?: BigDecimal.ZERO
						AmountStepper(
							text = amount.orEmpty(),
							unit = stringResource(doseUnitRes(unit)),
							onText = onAmount,
							onLess = { haptics.tick(); onAmount(formatAmount((current - step).max(BigDecimal.ZERO))) },
							onMore = { haptics.tick(); onAmount(formatAmount(current + step)) },
						)
						if (attempted && current.signum() <= 0) Text(stringResource(R.string.error_dosage), style = MaterialTheme.typography.bodySmall, color = colors.error)
					}
					is Entry.Measure -> RecordFieldInputs(entry.item.type, values.orEmpty(), errors, attempted, onValues)
				}
			}
		}
	}
}

/** Плитка окна: подпись сверху, значение крупно; кликабельна, если передан [onClick]. [centered] — подпись и значение по центру. */
@Composable
internal fun Tile(label: String, modifier: Modifier, onClick: (() -> Unit)? = null, centered: Boolean = false, content: @Composable () -> Unit) {
	Surface(
		shape = MaterialTheme.shapes.extraLarge,
		color = MaterialTheme.colorScheme.surfaceContainerHigh,
		modifier = modifier.then(if (onClick != null) Modifier.clip(MaterialTheme.shapes.extraLarge).clickable(onClick = onClick) else Modifier),
	) {
		Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
			Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
				Text(
					label,
					style = MaterialTheme.typography.labelLarge,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
					textAlign = if (centered) TextAlign.Center else null,
					modifier = Modifier.weight(1f),
				)
			}
			Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = if (centered) Alignment.Center else Alignment.CenterStart) { content() }
		}
	}
}

/** Доза: «−», значение (касание — ввод с клавиатуры) и «+». */
@Composable
internal fun AmountStepper(text: String, unit: String, onText: (String) -> Unit, onLess: () -> Unit, onMore: () -> Unit) {
	var editing by remember { mutableStateOf(false) }
	var focused by remember { mutableStateOf(false) }
	val focus = remember { FocusRequester() }
	LaunchedEffect(editing) { if (editing) focus.requestFocus() }
	Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
		FilledTonalIconButton(onClick = onLess, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(40.dp)) {
			Icon(Icons.Rounded.Remove, contentDescription = stringResource(R.string.dose_stepper_less))
		}
		Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
			if (editing) {
				BasicTextField(
					value = text,
					onValueChange = onText,
					singleLine = true,
					textStyle = MaterialTheme.typography.headlineSmall.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center),
					keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
					keyboardActions = KeyboardActions(onDone = { editing = false }),
					cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
					modifier = Modifier
						.fillMaxWidth()
						.focusRequester(focus)
						.onFocusChanged { state -> if (state.isFocused) focused = true else if (focused) { editing = false; focused = false } },
				)
			} else {
				Column(Modifier.clip(MaterialTheme.shapes.medium).clickable { focused = false; editing = true }
					// Отступ внутри скруглённой области: иначе её углы срезают подпись единицы
					.padding(horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
					com.example.openhealth.ui.common.RollingValue(
						value = formatAmount(parseAmount(text)).ifEmpty { "0" },
						isUp = { old, new -> (parseAmount(new) ?: java.math.BigDecimal.ZERO) > (parseAmount(old) ?: java.math.BigDecimal.ZERO) },
						alignment = Alignment.Center,
					) { Text(it, style = MaterialTheme.typography.headlineSmall, maxLines = 1) }
					FitText(unit, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
				}
			}
		}
		FilledTonalIconButton(onClick = onMore, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(40.dp)) {
			Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.dose_stepper_more))
		}
	}
}

/**
 * Выбор вида записи. Видов может быть много, поэтому вместо ряда кнопок — список с поиском (от шести видов); внизу вход
 * в настройку видов.
 */
@Composable
internal fun TypePickerDialog(types: List<RecordType>, selectedId: String?, onPick: (String) -> Unit, onManage: () -> Unit, onDismiss: () -> Unit) {
	val colors = MaterialTheme.colorScheme
	var query by remember { mutableStateOf("") }
	val shown = types.filter { it.name.contains(query.trim(), ignoreCase = true) }
	BasicAlertDialog(onDismissRequest = onDismiss) {
		Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainerHigh, tonalElevation = 6.dp) {
			Column(Modifier.padding(vertical = 12.dp)) {
				Text(
					stringResource(R.string.record_type_pick),
					style = MaterialTheme.typography.titleMediumEmphasized,
					modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
				)
				if (types.size > 5) {
					AppTextField(
						value = query,
						onValueChange = { query = it },
						singleLine = true,
						icon = Icons.Rounded.Search,
						placeholder = { Text(stringResource(R.string.record_type_search)) },
						shape = MaterialTheme.shapes.large,
						modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
					)
				}
				Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
					shown.forEach { type ->
						val isSelected = type.id == selectedId
						ChoiceRow(
							icon = recordIcon(type),
							text = type.name,
							supporting = fieldsSummary(type.fields).takeIf { it.isNotBlank() },
							highlighted = isSelected,
							onClick = { onPick(type.id) },
						)
					}
				}
				HorizontalDivider(Modifier.padding(horizontal = 24.dp, vertical = 4.dp), color = colors.outlineVariant.copy(alpha = 0.5f))
				ChoiceRow(icon = Icons.Default.Tune, text = stringResource(R.string.record_types_manage), supporting = null, highlighted = false, onClick = onManage)
			}
		}
	}
}

/** Выбор препарата для ручной отметки приёма: окно перед вводом, как выбор вида записи. */
@Composable
internal fun MedicationPickerDialog(medications: List<Medication>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
	val colors = MaterialTheme.colorScheme
	var query by remember { mutableStateOf("") }
	val shown = medications.filter { it.name.contains(query.trim(), ignoreCase = true) }
	BasicAlertDialog(onDismissRequest = onDismiss) {
		Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainerHigh, tonalElevation = 6.dp) {
			Column(Modifier.padding(vertical = 12.dp)) {
				Text(
					stringResource(R.string.dose_medication),
					style = MaterialTheme.typography.titleMediumEmphasized,
					modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
				)
				if (medications.size > 5) {
					AppTextField(
						value = query,
						onValueChange = { query = it },
						singleLine = true,
						icon = Icons.Rounded.Search,
						placeholder = { Text(stringResource(R.string.record_type_search)) },
						shape = MaterialTheme.shapes.large,
						modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
					)
				}
				Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
					shown.forEach { medication ->
						ChoiceRow(
							leading = { MedicationIcon(medication, size = 40.dp) },
							text = medication.name,
							supporting = stringResource(formLabel(medication.form)),
							highlighted = false,
							onClick = { onPick(medication.id) },
						)
					}
				}
			}
		}
	}
}

/** Всплывающее окно «Отложить». Срок по умолчанию из настроек выделен цветом и подписан. */
@Composable
private fun SnoozeMenu(expanded: Boolean, defaultMinutes: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit, onCustom: () -> Unit, onTomorrow: (() -> Unit)? = null) {
	if (!expanded) return
	val colors = MaterialTheme.colorScheme
	// Диалог вместо выпадающего меню: окно затемняет экран позади, а варианты остаются в фокусе
	BasicAlertDialog(onDismissRequest = onDismiss) {
		Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainerHigh, tonalElevation = 6.dp) {
			Column(Modifier.padding(vertical = 12.dp)) {
				Text(
					stringResource(R.string.dose_snooze),
					style = MaterialTheme.typography.titleMediumEmphasized,
					modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
				)
				SnoozeChoices.forEach { minutes ->
					val isDefault = minutes == defaultMinutes
					ChoiceRow(
						icon = if (isDefault) Icons.Rounded.Check else ActionIcons.postpone,
						text = if (minutes == 60) stringResource(R.string.dose_hour) else pluralStringResource(R.plurals.dose_minutes_plural, minutes, minutes),
						supporting = if (isDefault) stringResource(R.string.dose_snooze_default) else null,
						highlighted = isDefault,
						onClick = { onPick(minutes) },
					)
				}
				ChoiceRow(icon = ActionIcons.schedule, text = stringResource(R.string.dose_snooze_custom), supporting = null, highlighted = false, onClick = onCustom)
				if (onTomorrow != null) {
					ChoiceRow(icon = ActionIcons.calendar, text = stringResource(R.string.dose_snooze_tomorrow), supporting = stringResource(R.string.dose_snooze_tomorrow_hint), highlighted = false, onClick = onTomorrow)
				}
			}
		}
	}
}

/** Строка варианта в диалоге; выбранный и срок по умолчанию выделены тем же тоном, что кнопка «Отложить». */
@Composable
internal fun ChoiceRow(icon: ImageVector, text: String, supporting: String?, highlighted: Boolean, onClick: () -> Unit) {
	val colors = MaterialTheme.colorScheme
	ChoiceRow(
		leading = { Icon(icon, contentDescription = null, tint = if (highlighted) colors.onSecondaryContainer else colors.onSurfaceVariant) },
		text = text, supporting = supporting, highlighted = highlighted, onClick = onClick,
	)
}

/** То же с произвольным значком в начале строки. */
@Composable
internal fun ChoiceRow(leading: @Composable () -> Unit, text: String, supporting: String?, highlighted: Boolean, onClick: () -> Unit) {
	val colors = MaterialTheme.colorScheme
	Row(
		Modifier
			.fillMaxWidth()
			.padding(horizontal = 12.dp)
			.clip(MaterialTheme.shapes.large)
			.background(if (highlighted) colors.secondaryContainer else Color.Transparent)
			.clickable(onClick = onClick)
			.padding(horizontal = 12.dp, vertical = 12.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(16.dp),
	) {
		leading()
		Column {
			Text(text, style = MaterialTheme.typography.bodyLarge, color = if (highlighted) colors.onSecondaryContainer else colors.onSurface)
			if (supporting != null) Text(supporting, style = MaterialTheme.typography.bodySmall, color = if (highlighted) colors.onSecondaryContainer else colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
		}
	}
}

/** Ближайший момент с таким временем суток: сегодня, если ещё впереди, иначе завтра. */
private fun snoozeAtMillis(time: LocalTime): Long {
	val now = LocalDateTime.now()
	val candidate = LocalDateTime.of(LocalDate.now(), time)
	return (if (candidate.isAfter(now)) candidate else candidate.plusDays(1)).toEpochMillis()
}

/** Момент переноса: [picked] в день планового момента; если он уже прошёл — ближайшее такое время (см. [snoozeAtMillis]). */
private fun rescheduleAtMillis(plannedAt: Long, picked: LocalTime): Long {
	val candidate = LocalDateTime.of(plannedAt.toLocalDateTime().toLocalDate(), picked)
	return if (candidate.isAfter(LocalDateTime.now())) candidate.toEpochMillis() else snoozeAtMillis(picked)
}
