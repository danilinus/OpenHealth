@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalCoroutinesApi::class)

package com.example.openhealth.ui.summary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.data.HealthRepository
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.domain.DoseEvent
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.RecordEntry
import com.example.openhealth.domain.RecordType
import com.example.openhealth.ui.common.ContentWidth
import com.example.openhealth.ui.common.EmptyState
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.ItemIcon
import com.example.openhealth.ui.common.LoadingPane
import com.example.openhealth.ui.common.MedicationIcon
import com.example.openhealth.ui.common.formatDate
import com.example.openhealth.ui.common.formatTime
import com.example.openhealth.ui.common.listPadding
import com.example.openhealth.ui.common.startOfDayMillis
import com.example.openhealth.ui.common.toLocalDateTime
import com.example.openhealth.ui.profile.formatRecordValues
import com.example.openhealth.ui.profile.recordIcon
import com.example.openhealth.ui.theme.SuccessGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import java.time.LocalDate
import java.time.LocalDateTime

/** Сколько дней истории показано сначала и на сколько она растёт по кнопке «Показать ещё». */
private const val HISTORY_STEP_DAYS = 14

/** Самая давняя история: как и в сводке, год. */
private const val HISTORY_MAX_DAYS = 365

/** Событие списка: приём препарата (со статусом) или запись измерения (статуса нет). */
private class HistoryEvent(
	val at: LocalDateTime,
	val medication: Medication?,
	val type: RecordType?,
	val title: String,
	val detail: String,
	val status: DoseStatus?,
)

private class HistorySource(
	val medications: List<Medication>,
	val types: List<RecordType>,
	val events: List<DoseEvent>,
	val records: List<RecordEntry>,
)

/**
 * Вкладка «Список» сводки: все приёмы и измерения по дням, новые сверху. У приёма — препарат, статус и время, у
 * измерения — значения и время. Ещё не наступившие плановые приёмы не показываются; история растёт по кнопке.
 */
@Composable
fun SummaryHistory(repository: HealthRepository, padding: PaddingValues) {
	var days by rememberSaveable { mutableIntStateOf(HISTORY_STEP_DAYS) }
	val taken = stringResource(R.string.calendar_taken)
	val skipped = stringResource(R.string.dose_skipped)
	val missed = stringResource(R.string.dose_missed)
	val manual = stringResource(R.string.calendar_manual)
	val yes = stringResource(R.string.yes)
	val no = stringResource(R.string.no)
	val flow = remember(repository, days) {
		val today = LocalDate.now()
		val from = today.minusDays(days - 1L)
		val fromMillis = from.startOfDayMillis()
		val toMillis = today.plusDays(1).startOfDayMillis()
		combine(
			repository.observeMedications(),
			repository.observeRecordTypes(activeOnly = false),
			repository.observeDoseEvents(fromMillis, toMillis),
			repository.observeRecords(null, fromMillis, toMillis),
			repository.observeSchedules(),
		) { meds, types, events, records, _ -> HistorySource(meds, types, events, records) }
			.mapLatest { source ->
				val byMed = source.medications.associateBy { it.id }
				val byType = source.types.associateBy { it.id }
				val now = LocalDateTime.now()
				val result = mutableListOf<HistoryEvent>()
				repository.plannedDoses(from, today).forEach { dose ->
					val status = dose.status
					if (status != DoseStatus.TAKEN && status != DoseStatus.SKIPPED && status != DoseStatus.MISSED) return@forEach
					if (dose.moment.isAfter(now)) return@forEach
					val med = byMed[dose.medicationId] ?: return@forEach
					val label = when (status) { DoseStatus.TAKEN -> taken; DoseStatus.SKIPPED -> skipped; else -> missed }
					result += HistoryEvent(dose.moment, med, null, med.name, label, status)
				}
				source.events
					.filter { it.scheduleId == null && it.status == DoseStatus.TAKEN && !it.deleted }
					.forEach { event ->
						val med = byMed[event.medicationId] ?: return@forEach
						result += HistoryEvent(event.takenAt.toLocalDateTime(), med, null, med.name, manual, DoseStatus.TAKEN)
					}
				source.records.forEach { record ->
					val type = byType[record.typeId] ?: return@forEach
					result += HistoryEvent(record.recordedAt.toLocalDateTime(), null, type, type.name, formatRecordValues(type.fields, record.values, yes, no), null)
				}
				result.filter { !it.at.isAfter(now) }.groupBy { it.at.toLocalDate() }.toSortedMap(compareByDescending { it })
					.map { (day, list) -> day to list.sortedByDescending { it.at } }
			}
			.flowOn(Dispatchers.Default)
	}
	val groups by flow.collectAsState(initial = null)

	ContentWidth {
		LazyColumn(
			Modifier.fillMaxSize(),
			contentPadding = listPadding(padding, bottomExtra = 24.dp),
			verticalArrangement = Arrangement.spacedBy(16.dp),
		) {
			val loaded = groups
			when {
				loaded == null -> item(key = "loading") { LoadingPane(PaddingValues(top = 48.dp)) }
				loaded.isEmpty() -> item(key = "empty") {
					EmptyState(icon = ActionIcons.chart, title = stringResource(R.string.calendar_list_empty), text = "")
				}
				else -> items(loaded, key = { it.first.toEpochDay() }) { (day, events) -> HistoryDay(day, events) }
			}
			if (loaded != null && days < HISTORY_MAX_DAYS) {
				item(key = "more") {
					OutlinedButton(shapes = ButtonDefaults.shapes(), onClick = { days = minOf(days + HISTORY_STEP_DAYS * 2, HISTORY_MAX_DAYS) }) {
						Text(stringResource(R.string.calendar_list_more))
					}
				}
			}
		}
	}
}

/** День: дата над карточкой, в карточке — строки событий с разделителями. */
@Composable
private fun HistoryDay(day: LocalDate, events: List<HistoryEvent>) {
	val colors = MaterialTheme.colorScheme
	Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
		Text(formatDate(day), style = MaterialTheme.typography.titleSmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
		Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(colors.surfaceContainer)) {
			events.forEachIndexed { index, event ->
				if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.outlineVariant)
				Row(
					Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(12.dp),
				) {
					if (event.medication != null) MedicationIcon(event.medication, size = 40.dp)
					else ItemIcon(recordIcon(event.type), Modifier.size(40.dp))
					Column(Modifier.weight(1f)) {
						Text(event.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
						Text(
							event.detail,
							style = MaterialTheme.typography.bodyMedium,
							color = when (event.status) {
								DoseStatus.TAKEN -> SuccessGreen
								DoseStatus.MISSED -> colors.error
								null -> colors.primary
								else -> colors.onSurfaceVariant
							},
						)
					}
					Text(formatTime(event.at.toLocalTime()), style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant)
					event.status?.let { status ->
						val icon: ImageVector = if (status == DoseStatus.TAKEN) Icons.Outlined.CheckCircle else Icons.Outlined.Cancel
						Icon(
							icon, contentDescription = null, modifier = Modifier.size(28.dp),
							tint = when (status) {
								DoseStatus.TAKEN -> SuccessGreen
								DoseStatus.MISSED -> colors.error
								else -> colors.onSurfaceVariant
							},
						)
					}
				}
			}
		}
	}
}
