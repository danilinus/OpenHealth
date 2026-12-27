@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalCoroutinesApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.openhealth.ui.summary

import kotlinx.coroutines.flow.map
import com.example.openhealth.ui.common.localized
import com.example.openhealth.ui.common.tabTransition
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.data.HealthRepository
import com.example.openhealth.domain.DoseActions
import com.example.openhealth.domain.FieldKind
import com.example.openhealth.domain.FieldSeries
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.MedicationOverview
import com.example.openhealth.domain.PeriodOverview
import com.example.openhealth.domain.RecordEntry
import com.example.openhealth.domain.RecordType
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.ContentWidth
import com.example.openhealth.ui.common.EmptyState
import com.example.openhealth.ui.common.ItemIcon
import com.example.openhealth.ui.common.LoadingPane
import com.example.openhealth.ui.common.MedicationIcon
import com.example.openhealth.ui.common.SectionHeader
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.formatFieldValue
import com.example.openhealth.ui.common.isDailyTotal
import com.example.openhealth.ui.common.formatShortDate
import com.example.openhealth.ui.common.listPadding
import com.example.openhealth.ui.common.startOfDayMillis
import com.example.openhealth.ui.profile.formatRecordValues
import com.example.openhealth.ui.profile.recordIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

/** Периоды, из которых выбирается свой для каждого препарата и измерения. */
private val PeriodOptions = listOf(7, 14, 30, 60, 90, 180, 365)

/** Период по умолчанию: приёмы смотрят за неделю, измерения (вес, давление) — за месяц. */
private const val DEFAULT_MEDICATION_DAYS = 7
private const val DEFAULT_MEASUREMENT_DAYS = 30

/** Самый длинный период: столько дней данных читается. */
private const val MAX_DAYS = 365

/** Что показывать в карточке сверх основного; по умолчанию всё выключено. Хранится вместе с периодами под ключом «opts|id» как набор битов. */
private class CardOptions(val bits: Int) {
	val extra get() = bits and 1 != 0
	val counts get() = bits and 2 != 0
	fun with(bit: Int, on: Boolean) = if (on) bits or bit else bits and bit.inv()
}

private fun optionsKey(id: String) = "opts|$id"

private class MedicationItem(val medication: Medication, val overview: MedicationOverview, val length: Int, val options: CardOptions)

private class MeasurementItem(
	val type: RecordType,
	val length: Int,
	val overview: MedicationOverview?,
	val series: List<FieldSeries>,
	val records: List<RecordEntry>,
	val fromMillis: Long,
	val toMillis: Long,
	val options: CardOptions,
)

/** Всё для экрана: препараты с отметками по дням и измерения с графиками. */
private class OverviewData(val medications: List<MedicationItem>, val measurements: List<MeasurementItem>)

private class BaseData(
	val medications: List<Medication>,
	val threshold: java.time.LocalTime,
	val types: List<RecordType>,
	val periods: Map<String, Int>,
	val measurementSchedules: List<com.example.openhealth.domain.MeasurementSchedule>,
)

/**
 * Сводка (вкладка профиля). У каждого препарата и измерения свой период (7 дней … год), он запоминается в профиле:
 * лекарства удобно смотреть за неделю, вес и давление — за месяц и дольше. Для препарата — кружки по дням (при нескольких
 * приёмах в день — «выполнено/всего»), для измерения — то же по графику и график значений. Касание карточки открывает
 * подробный календарь с быстрой отметкой прошлых дней.
 */
@Composable
fun SummaryScreen(
	repository: HealthRepository,
	padding: PaddingValues,
	onOpenMedication: (Medication) -> Unit = {},
	onOpenMeasurement: (RecordType) -> Unit = {},
	profileName: String = "",
	/** Цвет полосы вкладок: тот же, что у верхней панели в данный момент (она темнеет при прокрутке). */
	tabsColor: Color = Color.Transparent,
	/** Открыть «Анализы» → «Показатели» (с раскрытым параметром); `null` — вкладка «Анализы» скрыта. */
	onOpenLabs: ((String?) -> Unit)? = null,
) {
	var tab by rememberSaveable { mutableIntStateOf(0) }
	val overviewState = rememberLazyListState()
	val historyState = rememberLazyListState()
	val scope = rememberCoroutineScope()
	// Повторное нажатие на уже открытую вкладку возвращает её в начало
	fun select(index: Int) {
		if (tab == index) scope.launch { (if (index == 0) overviewState else historyState).animateScrollToItem(0) } else tab = index
	}
	// Вкладки лежат под верхней панелью, содержимое получает только нижний отступ
	Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
		PrimaryTabRow(selectedTabIndex = tab, containerColor = tabsColor) {
			Tab(selected = tab == 0, onClick = { select(0) }, text = { Text(stringResource(R.string.summary_tab_summary)) })
			Tab(selected = tab == 1, onClick = { select(1) }, text = { Text(stringResource(R.string.calendar_tab_list)) })
		}
		val inner = PaddingValues(bottom = padding.calculateBottomPadding())
		AnimatedContent(
			targetState = tab,
			modifier = Modifier.weight(1f),
			transitionSpec = { tabTransition() },
			label = "summaryTab",
		) { page ->
			if (page == 1) SummaryHistory(repository, inner, historyState)
			else SummaryOverview(repository, inner, onOpenMedication, onOpenMeasurement, profileName, overviewState, onOpenLabs)
		}
	}
}

@Composable
private fun SummaryOverview(
	repository: HealthRepository,
	padding: PaddingValues,
	onOpenMedication: (Medication) -> Unit,
	onOpenMeasurement: (RecordType) -> Unit,
	profileName: String,
	listState: androidx.compose.foundation.lazy.LazyListState,
	onOpenLabs: ((String?) -> Unit)?,
) {
	// Показатели анализов: карточка с тем, что вне нормы по последним результатам
	val allLabParameters = com.example.openhealth.ui.labs.rememberLabParameters(repository).orEmpty()
	// Вне нормы — только актуальные: устаревшие (срок из настроек профиля) в сводку не попадают
	val labStaleFlow = remember(repository) { repository.observeLabStaleMonths() }
	val labStaleMonths by labStaleFlow.collectAsState(initial = com.example.openhealth.domain.LabStats.DEFAULT_STALE_MONTHS)
	val labParameters = remember(allLabParameters, labStaleMonths) {
		com.example.openhealth.domain.LabStats.splitStale(allLabParameters, java.time.LocalDate.now(), labStaleMonths).first
	}
	val labsOutside = remember(labParameters) { com.example.openhealth.domain.LabStats.outside(labParameters).isNotEmpty() }
	val scope = rememberCoroutineScope()
	val today = LocalDate.now()
	// Нормы и цели профиля: по ним на графиках рисуются зоны
	val referencesFlow = remember(repository) { repository.observeReferences() }
	val references by referencesFlow.collectAsState(initial = com.example.openhealth.domain.ReferenceBook())
	val context = androidx.compose.ui.platform.LocalContext.current
	val flow = remember(repository, today, context) {
		val fromMillis = today.minusDays(MAX_DAYS - 1L).startOfDayMillis()
		val toMillis = today.plusDays(1).startOfDayMillis()
		val base = combine(
			repository.observeMedications(),
			repository.observeNightThreshold(),
			repository.observeRecordTypes(activeOnly = true).map { it.localized(context) },
			repository.observeSummaryPeriods(),
			repository.observeMeasurementSchedules(),
		) { meds, threshold, types, periods, schedules -> BaseData(meds, threshold, types, periods, schedules) }
		val changes = combine(
			repository.observeSchedules(),
			repository.observeDoseEvents(fromMillis, toMillis),
			repository.observeRecords(null, fromMillis, toMillis),
		) { schedules, events, records -> Triple(schedules, events, records) }
		base.combine(changes) { b, (schedules, events, records) -> Triple(b, DoseActions.unscheduledTaken(events, schedules), records) }
			.mapLatest { (b, unscheduled, records) ->
				val now = LocalDateTime.now()
				val end = LocalDate.now()
				val doses = repository.plannedDoses(end.minusDays(MAX_DAYS - 1L), end)
				val byId = b.medications.associateBy { it.id }
				// Разовые приёмы вне графика и приёмы по удалённым графикам: тоже входят в сводку препарата
				val manual = unscheduled.groupBy({ it.medicationId }, { java.time.Instant.ofEpochMilli(it.takenAt).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime() })
				val medications = byId.values.mapNotNull { medication ->
					val length = b.periods[medication.id] ?: DEFAULT_MEDICATION_DAYS
					val (from, to) = PeriodOverview.range(end, length)
					val planned = PeriodOverview.medications(doses.filter { it.medicationId == medication.id }, from, to, now, b.threshold).firstOrNull()
					PeriodOverview.withManual(planned, medication.id, from, to, manual[medication.id].orEmpty())?.let { MedicationItem(medication, it, length, CardOptions(b.periods[optionsKey(medication.id)] ?: 0)) }
				}.sortedBy { it.medication.name.lowercase() }
				val measurements = b.types.mapNotNull { type ->
					val length = b.periods[type.id] ?: DEFAULT_MEASUREMENT_DAYS
					val (from, to) = PeriodOverview.range(end, length)
					val fromMs = from.startOfDayMillis()
					val toMs = to.plusDays(1).startOfDayMillis()
					val own = records.filter { it.typeId == type.id && it.recordedAt in fromMs until toMs }
					val schedules = b.measurementSchedules.filter { it.typeId == type.id }
					if (own.isEmpty() && schedules.isEmpty()) return@mapNotNull null
					val overview = schedules.takeIf { it.isNotEmpty() }?.let {
						PeriodOverview.measurement(type.id, it, own.map { r -> java.time.Instant.ofEpochMilli(r.recordedAt).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime() }, from, to, now, b.threshold)
					}
					MeasurementItem(type, length, overview, PeriodOverview.series(type, own), own, fromMs, toMs, CardOptions(b.periods[optionsKey(type.id)] ?: 0))
				}
				OverviewData(medications, measurements)
			}
			.flowOn(Dispatchers.Default)
	}
	val data by flow.collectAsState(initial = null)

	fun setPeriod(id: String, days: Int) {
		scope.launch { repository.saveSummaryPeriod(id, days) }
	}

	ContentWidth {
		LazyColumn(
			Modifier.fillMaxSize(),
			state = listState,
			contentPadding = listPadding(padding, bottomExtra = 24.dp),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			val loaded = data
			when {
				loaded == null -> item(key = "loading") { LoadingPane(PaddingValues(top = 48.dp)) }
				loaded.medications.isEmpty() && loaded.measurements.isEmpty() && !labsOutside -> item(key = "empty") {
					EmptyState(
						icon = ActionIcons.chart,
						title = stringResource(R.string.summary_empty_title),
						text = stringResource(R.string.summary_empty),
					)
					// Ни препаратов, ни измерений, но есть анализы — отчёт по ним тоже нужен
					if (allLabParameters.isNotEmpty()) ReportCard(repository, profileName, Modifier.padding(top = 16.dp))
				}
				else -> {
					if (labsOutside) {
						item(key = "labs") { com.example.openhealth.ui.labs.LabOutsideCard(labParameters, onOpenLabs, Modifier.animateItem()) }
					}
					if (loaded.medications.isNotEmpty()) {
						item(key = "meds-header") { SectionHeader(stringResource(R.string.summary_medications)) }
						items(loaded.medications, key = { "med-${it.medication.id}" }) { item ->
							MedicationCard(item, onClick = { onOpenMedication(item.medication) }, onPeriod = { setPeriod(item.medication.id, it) }, onOptions = { setPeriod(optionsKey(item.medication.id), it) }, modifier = Modifier.animateItem())
						}
					}
					if (loaded.measurements.isNotEmpty()) {
						item(key = "records-header") { SectionHeader(stringResource(R.string.measurements_section)) }
						items(loaded.measurements, key = { "rec-${it.type.id}" }) { item ->
							MeasurementCard(item, references, onClick = { onOpenMeasurement(item.type) }, onPeriod = { setPeriod(item.type.id, it) }, onOptions = { setPeriod(optionsKey(item.type.id), it) }, modifier = Modifier.animateItem())
						}
					}
					item(key = "report") { ReportCard(repository, profileName, Modifier.animateItem()) }
				}
			}
		}
	}
}

/** Число колонок сетки дней: чем длиннее период, тем плотнее. */
private fun columnsFor(length: Int): Int = when {
	length <= 31 -> 7
	length <= 90 -> 15
	else -> 30
}

/** Кнопка периода карточки: «30 дн.» и список вариантов. */
@Composable
private fun PeriodMenu(length: Int, onChange: (Int) -> Unit, options: CardOptions, onOptions: (Int) -> Unit) {
	var open by remember { mutableStateOf(false) }
	Box {
		TextButton(onClick = { open = true }) {
			Text(stringResource(R.string.summary_days, length))
			Icon(Icons.Default.ExpandMore, contentDescription = stringResource(R.string.summary_period_choose))
		}
		DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
			PeriodOptions.forEach { option ->
				DropdownMenuItem(text = { Text(stringResource(R.string.summary_days, option)) }, onClick = { open = false; onChange(option) })
			}
			HorizontalDivider()
			DropdownMenuItem(
				text = { Text(stringResource(R.string.summary_opt_extra)) },
				trailingIcon = { Checkbox(checked = options.extra, onCheckedChange = null) },
				onClick = { onOptions(options.with(1, !options.extra)) },
			)
			DropdownMenuItem(
				text = { Text(stringResource(R.string.summary_opt_counts)) },
				trailingIcon = { Checkbox(checked = options.counts, onCheckedChange = null) },
				onClick = { onOptions(options.with(2, !options.counts)) },
			)
		}
	}
}

/** Карточка препарата: название, «принято N из M», период и кружки по дням. */
@Composable
private fun MedicationCard(item: MedicationItem, onClick: () -> Unit, onPeriod: (Int) -> Unit, onOptions: (Int) -> Unit, modifier: Modifier) {
	val colors = MaterialTheme.colorScheme
	val overview = item.overview
	Surface(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainer) {
		Column(Modifier.padding(start = 16.dp, top = 12.dp, end = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
				MedicationIcon(item.medication, size = 40.dp)
				Column(Modifier.weight(1f)) {
					Text(item.medication.name, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
					if (item.options.counts) Text(
						stringResource(R.string.summary_taken_of, overview.taken, overview.planned) +
							if (overview.failed > 0) " · " + stringResource(R.string.summary_missed_count, overview.failed) else "",
						style = MaterialTheme.typography.bodySmall,
						color = if (overview.failed > 0) colors.error else colors.onSurfaceVariant,
					)
				}
				PeriodMenu(item.length, onPeriod, item.options, onOptions)
			}
			DaysView(overview, item.length, Modifier.padding(end = 8.dp), showStats = item.options.extra)
		}
	}
}

/**
 * Карточка измерения: период, отметки по графику (если он есть), график числовых полей с легендой и последнее значение
 * или, если чисел нет, число записей.
 */
@Composable
private fun MeasurementCard(item: MeasurementItem, references: com.example.openhealth.domain.ReferenceBook, onClick: () -> Unit, onPeriod: (Int) -> Unit, onOptions: (Int) -> Unit, modifier: Modifier) {
	val colors = MaterialTheme.colorScheme
	val type = item.type
	val records = item.records
	val series = item.series
	val fromDay = LocalDate.now().minusDays(item.length - 1L)
	val last = records.maxByOrNull { it.recordedAt }
	// Зоны нормы (цели) каждой линии графика; `null` — не заданы
	val zones = series.map { references.measurement(com.example.openhealth.domain.ReferenceKeys.measurement(type, it.field.key)) }
	val yes = stringResource(R.string.yes)
	val no = stringResource(R.string.no)
	// Давление рисуется особо: «120/80» одной капсулой, пульс — отдельным графиком
	val pressure = remember(type, series) { pressureSeries(type, series) }
	Surface(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainer) {
		Column(Modifier.padding(start = 16.dp, top = 12.dp, end = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
				ItemIcon(recordIcon(type), Modifier)
				Column(Modifier.weight(1f)) {
					Text(type.name, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
					val overview = item.overview
					if (item.options.counts) Text(
						if (overview != null && overview.planned > 0) {
							stringResource(R.string.summary_done_of, overview.taken, overview.planned)
						} else {
							stringResource(R.string.summary_records_count, records.size)
						},
						style = MaterialTheme.typography.bodySmall,
						color = if ((overview?.failed ?: 0) > 0) colors.error else colors.onSurfaceVariant,
					)
					}
				PeriodMenu(item.length, onPeriod, item.options, onOptions)
			}
			val bars = series.size == 1 && series.first().field.isDailyTotal()
			if (bars) {
				// Сон и шаги: последний день крупно, под ним диаграмма по дням
				val s = series.first()
				val lastDay = s.points.maxBy { it.at }.let { p -> java.time.Instant.ofEpochMilli(p.at).atZone(java.time.ZoneId.systemDefault()).toLocalDate() }
				val total = s.points.filter { java.time.Instant.ofEpochMilli(it.at).atZone(java.time.ZoneId.systemDefault()).toLocalDate() == lastDay }
					.fold(java.math.BigDecimal.ZERO) { sum, p -> sum + p.value }
				Column {
					Text(formatFieldValue(s.field, total), style = MaterialTheme.typography.headlineSmall, color = seriesColors().first())
					Text(formatShortDate(lastDay), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
				}
			} else if (pressure != null && last != null) {
				// Давление одной записью «120/80», пульс рядом отдельным числом
				val lineColors = seriesColors()
				val pulseSeries = pressure.pulse
				val pulseNow = pulseSeries?.points?.lastOrNull()?.value
				FlowRow(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
					Column {
						Text(
							formatAmount(pressure.systolic.points.last().value) + "/" + formatAmount(pressure.diastolic.points.last().value),
							style = MaterialTheme.typography.headlineMedium,
							color = lineColors.first(),
						)
						Text(stringResource(R.string.summary_pressure_caption, pressure.systolic.field.unit.orEmpty()), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
					}
					if (pulseSeries != null && pulseNow != null) Column {
						Text(formatAmount(pulseNow), style = MaterialTheme.typography.headlineMedium, color = lineColors[2])
						Text(listOfNotNull(pulseSeries.field.label, pulseSeries.field.unit).joinToString(", "), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
					}
				}
			} else if (series.isNotEmpty()) {
				// Последние значения: крупно, цветом линии графика, с подписью — ничего не обрезается
				val lineColors = seriesColors()
				FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
					series.forEachIndexed { i, s ->
						Column {
							Text(formatAmount(s.points.last().value), style = MaterialTheme.typography.headlineSmall, color = lineColors[i % lineColors.size])
							Text(listOfNotNull(s.field.label, s.field.unit).joinToString(", "), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
						}
					}
				}
			} else if (last != null) {
				Text(
					formatRecordValues(type.fields, last.values, yes, no),
					style = MaterialTheme.typography.titleLarge,
					color = colors.primary,
				)
			}
			// Измерения с числами (давление, вес…) показываются только графиком; кружки по дням — для измерений без чисел
			val numeric = type.fields.any { it.kind == FieldKind.NUMBER || it.kind == FieldKind.SCALE }
			item.overview?.takeIf { !numeric }?.let { overview ->
				DaysView(overview, item.length, Modifier.padding(end = 8.dp), showStats = item.options.extra)
			}
			if (bars) {
				Column(Modifier.padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
					DailyBarChart(series.first(), fromDay, LocalDate.now(), zones = zones.firstOrNull())
					Row(Modifier.fillMaxWidth()) {
						Text(formatShortDate(fromDay), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
						Text(formatShortDate(LocalDate.now()), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
					}
					(if (item.options.extra) averagePerDay(dailyBars(series.first(), fromDay, LocalDate.now(), java.time.ZoneId.systemDefault())) else null)?.let {
						Text(stringResource(R.string.summary_average_day, formatFieldValue(series.first().field, it)), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
					}
				}
			} else if (pressure != null) {
				Column(Modifier.padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
					// Давление двумя линиями с «коридором» между ними, пульс — полосой под ними со своей шкалой и общим курсором
					PressureChart(
						pressure.systolic, pressure.diastolic, pressure.pulse, item.fromMillis, item.toMillis,
						systolicZones = references.measurement(com.example.openhealth.domain.ReferenceKeys.measurement(type, pressure.systolic.field.key)),
						diastolicZones = references.measurement(com.example.openhealth.domain.ReferenceKeys.measurement(type, pressure.diastolic.field.key)),
						pulseZones = pressure.pulse?.let { references.measurement(com.example.openhealth.domain.ReferenceKeys.measurement(type, it.field.key)) },
					)
					SeriesLegend(listOfNotNull(pressure.systolic.field.label, pressure.diastolic.field.label, pressure.pulse?.field?.label))
					if (item.options.extra) Text(
						series.joinToString("\n") { s ->
							val values = s.points.map { it.value }
							"${s.field.label}: ${formatAmount(values.min())}–${formatAmount(values.max())}${s.field.unit?.let { " $it" }.orEmpty()}"
						},
						style = MaterialTheme.typography.bodySmall,
						color = colors.onSurfaceVariant,
					)
				}
			} else if (series.isNotEmpty()) {
				Column(Modifier.padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
					RecordChart(series, item.fromMillis, item.toMillis, zones = zones)
					val stats = series.map { s ->
						val values = s.points.map { it.value }
						val unit = s.field.unit?.let { " $it" }.orEmpty()
						"${s.field.label}: ${formatAmount(values.min())}–${formatAmount(values.max())}$unit"
					}
					if (series.size > 1) SeriesLegend(series.map { it.field.label })
					if (item.options.extra) Text(stats.joinToString("\n"), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
				}
			}
		}
	}
}
