@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalCoroutinesApi::class)

package com.example.openhealth.ui.summary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.data.HealthRepository
import com.example.openhealth.domain.FieldKind
import com.example.openhealth.domain.FieldSeries
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.MedicationOverview
import com.example.openhealth.domain.PeriodOverview
import com.example.openhealth.domain.RecordEntry
import com.example.openhealth.domain.RecordType
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.ConnectedChoice
import com.example.openhealth.ui.common.ContentWidth
import com.example.openhealth.ui.common.EmptyState
import com.example.openhealth.ui.common.ItemIcon
import com.example.openhealth.ui.common.LoadingPane
import com.example.openhealth.ui.common.MedicationIcon
import com.example.openhealth.ui.common.SectionHeader
import com.example.openhealth.ui.common.TooltipIconButton
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.formatShortDate
import com.example.openhealth.ui.common.toLocalDateTime
import com.example.openhealth.ui.common.listPadding
import com.example.openhealth.ui.common.startOfDayMillis
import com.example.openhealth.ui.profile.formatRecordValues
import com.example.openhealth.ui.profile.recordIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import java.time.LocalDate
import java.time.LocalDateTime

/** Длительности периода в днях: неделя, месяц, три месяца. */
private val PeriodLengths = listOf(7, 30, 90)

/** Всё для экрана за период: препараты с отметками по дням и ряды записей. */
private class OverviewData(
	val medications: List<Pair<Medication, MedicationOverview>>,
	val records: List<Triple<RecordType, List<FieldSeries>, List<RecordEntry>>>,
)

/**
 * Сводка (вкладка профиля) за выбранный период — 7, 30 или 90 дней, листается назад стрелками.
 * Для каждого препарата — кружки по дням: принято, пропущено, частично. Для каждого вида записей — график
 * числовых полей (вес, давление и пульс, шкалы) или, если чисел нет, число записей и последняя из них.
 * Данные наблюдаются: отметка на «Сегодня» сразу видна здесь.
 */
@Composable
fun SummaryScreen(repository: HealthRepository, padding: PaddingValues) {
	var length by rememberSaveable { mutableIntStateOf(PeriodLengths.first()) }
	var endDay by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
	val end = LocalDate.ofEpochDay(endDay)
	val (from, to) = PeriodOverview.range(end, length)
	val fromMillis = from.startOfDayMillis()
	val toMillis = to.plusDays(1).startOfDayMillis()

	val flow = remember(repository, from, to) {
		combine(
			repository.observeMedications(),
			repository.observeSchedules(),
			repository.observeDoseEvents(fromMillis, toMillis),
			repository.observeNightThreshold(),
		) { meds, _, _, threshold -> meds to threshold }
			.combine(repository.observeRecordTypes(activeOnly = true)) { a, types -> Triple(a.first, a.second, types) }
			.combine(repository.observeRecords(null, fromMillis, toMillis)) { a, records -> a to records }
			.mapLatest { (a, records) ->
				val (meds, threshold, types) = a
				val doses = repository.plannedDoses(from, to)
				val byId = meds.associateBy { it.id }
				val overview = PeriodOverview.medications(doses, from, to, LocalDateTime.now(), threshold)
					.mapNotNull { o -> byId[o.medicationId]?.let { it to o } }
					.sortedBy { it.first.name.lowercase() }
				val recordRows = types.mapNotNull { type ->
					val own = records.filter { it.typeId == type.id }
					if (own.isEmpty()) null else Triple(type, PeriodOverview.series(type, own), own)
				}
				OverviewData(overview, recordRows)
			}
			.flowOn(Dispatchers.Default)
	}
	val data by flow.collectAsState(initial = null)

	ContentWidth {
		LazyColumn(
			Modifier.fillMaxSize(),
			contentPadding = listPadding(padding, bottomExtra = 24.dp),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			item(key = "period") {
				ConnectedChoice(
					options = PeriodLengths.map { it to stringResource(R.string.summary_days, it) },
					selected = length,
					onSelect = { length = it },
					modifier = Modifier.fillMaxWidth(),
				)
			}
			item(key = "nav") {
				val today = LocalDate.now()
				PeriodNav(
					label = "${formatShortDate(from)} – ${formatShortDate(to)}",
					onPrev = { endDay = end.minusDays(length.toLong()).toEpochDay() },
					onNext = if (end.isBefore(today)) ({ endDay = minOf(end.plusDays(length.toLong()), today).toEpochDay() }) else null,
				)
			}
			val loaded = data
			when {
				loaded == null -> item(key = "loading") { LoadingPane(PaddingValues(top = 48.dp)) }
				loaded.medications.isEmpty() && loaded.records.isEmpty() -> item(key = "empty") {
					EmptyState(
						icon = ActionIcons.chart,
						title = stringResource(R.string.summary_empty_title),
						text = stringResource(R.string.summary_empty),
					)
				}
				else -> {
					if (loaded.medications.isNotEmpty()) {
						item(key = "meds-header") { SectionHeader(stringResource(R.string.summary_medications)) }
						items(loaded.medications, key = { "med-${it.first.id}" }) { (medication, overview) ->
							MedicationCard(medication, overview, length, Modifier.animateItem())
						}
					}
					if (loaded.records.isNotEmpty()) {
						item(key = "records-header") { SectionHeader(stringResource(R.string.section_records)) }
						items(loaded.records, key = { "rec-${it.first.id}" }) { (type, series, records) ->
							RecordCard(type, series, records, fromMillis, toMillis, Modifier.animateItem())
						}
					}
				}
			}
		}
	}
}

/** Стрелки листают период назад и вперёд (вперёд — не дальше сегодняшнего дня). */
@Composable
private fun PeriodNav(label: String, onPrev: () -> Unit, onNext: (() -> Unit)?) {
	Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
		TooltipIconButton(stringResource(R.string.summary_prev), Icons.Rounded.ChevronLeft, onPrev)
		Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
			Text(label, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1)
		}
		TooltipIconButton(stringResource(R.string.summary_next), Icons.Rounded.ChevronRight, { onNext?.invoke() }, enabled = onNext != null)
	}
}

/** Карточка препарата: название, «принято N из M» и кружки по дням периода. */
@Composable
private fun MedicationCard(medication: Medication, overview: MedicationOverview, length: Int, modifier: Modifier) {
	val colors = MaterialTheme.colorScheme
	Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainer) {
		Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
				MedicationIcon(medication, size = 40.dp)
				Column(Modifier.weight(1f)) {
					Text(medication.name, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
					Text(
						stringResource(R.string.summary_taken_of, overview.taken, overview.planned),
						style = MaterialTheme.typography.bodySmall,
						color = colors.onSurfaceVariant,
					)
				}
				if (overview.failed > 0) {
					Text(
						stringResource(R.string.summary_missed_count, overview.failed),
						style = MaterialTheme.typography.labelLarge,
						color = colors.error,
					)
				}
			}
			DayGrid(overview.days, columns = if (length <= 31) 7 else 15, showLabels = length <= 7)
		}
	}
}

/**
 * Карточка вида записей. Есть числа — график по полям с легендой и последнее значение; нет — сколько записей
 * за период и последняя из них.
 */
@Composable
private fun RecordCard(
	type: RecordType,
	series: List<FieldSeries>,
	records: List<RecordEntry>,
	fromMillis: Long,
	toMillis: Long,
	modifier: Modifier,
) {
	val colors = MaterialTheme.colorScheme
	val fromDay = fromMillis.toLocalDateTime().toLocalDate().toEpochDay()
	val toDay = (toMillis - 1).toLocalDateTime().toLocalDate().toEpochDay()
	val last = records.maxByOrNull { it.recordedAt }
	val yes = stringResource(R.string.yes)
	val no = stringResource(R.string.no)
	Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainer) {
		Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
				ItemIcon(recordIcon(type), Modifier)
				Column(Modifier.weight(1f)) {
					Text(type.name, style = MaterialTheme.typography.titleMediumEmphasized)
					Text(
						stringResource(R.string.summary_records_count, records.size),
						style = MaterialTheme.typography.bodySmall,
						color = colors.onSurfaceVariant,
					)
				}
				if (last != null) {
					Text(
						formatRecordValues(type.fields.filter { it.kind != FieldKind.TEXT }, last.values, yes, no)
							.ifBlank { formatRecordValues(type.fields, last.values, yes, no) },
						style = MaterialTheme.typography.titleMediumEmphasized,
						color = colors.primary,
						maxLines = 1,
						overflow = TextOverflow.Ellipsis,
						modifier = Modifier.weight(1f, fill = false),
					)
				}
			}
			if (series.isNotEmpty()) {
				RecordChart(series, fromMillis, toMillis)
				Row(Modifier.fillMaxWidth()) {
					Text(formatShortDate(LocalDate.ofEpochDay(fromDay)), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
					Text(formatShortDate(LocalDate.ofEpochDay(toDay)), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
				}
				val stats = series.map { s ->
					val values = s.points.map { it.value }
					val unit = s.field.unit?.let { " $it" }.orEmpty()
					"${s.field.label}: ${formatAmount(values.min())}–${formatAmount(values.max())}$unit"
				}
				if (series.size > 1) SeriesLegend(series.map { it.field.label })
				Text(
					stats.joinToString("\n"),
					style = MaterialTheme.typography.bodySmall,
					color = colors.onSurfaceVariant,
				)
			}
		}
	}
}
