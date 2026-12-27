@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalCoroutinesApi::class)

package com.example.openhealth.ui.summary

import kotlinx.coroutines.flow.map
import com.example.openhealth.ui.common.localized
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.data.HealthRepository
import com.example.openhealth.domain.DoseActions
import com.example.openhealth.domain.DoseEvent
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.RecordEntry
import com.example.openhealth.domain.RecordType
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.ContentWidth
import com.example.openhealth.ui.common.EmptyState
import com.example.openhealth.ui.common.LoadingPane
import com.example.openhealth.ui.common.TimelineEntry
import com.example.openhealth.ui.common.listPadding
import com.example.openhealth.ui.common.startOfDayMillis
import com.example.openhealth.ui.common.timelineDays
import com.example.openhealth.ui.common.toLocalDateTime
import com.example.openhealth.ui.profile.recordDetail
import com.example.openhealth.ui.profile.formatRecordValues
import com.example.openhealth.ui.profile.recordIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import java.time.LocalDate
import java.time.LocalDateTime

/** На сколько дней история растёт, когда прокрутка подходит к концу. */
private const val HISTORY_STEP_DAYS = 21

/** Самая давняя история: как и в сводке, год. */
private const val HISTORY_MAX_DAYS = 365

private class HistorySource(
	val medications: List<Medication>,
	val types: List<RecordType>,
	/** Принятые приёмы вне действующих графиков ([DoseActions.unscheduledTaken]). */
	val unscheduled: List<DoseEvent>,
	val records: List<RecordEntry>,
)

/**
 * Вкладка «Список» сводки: все приёмы и измерения по дням в виде ленты времени, новые сверху. У приёма — препарат, статус
 * и время, у измерения — значения и время. Ещё не наступившие плановые приёмы не показываются. История подгружается сама,
 * когда прокрутка подходит к концу; [state] нужен, чтобы вкладка возвращалась наверх по повторному нажатию.
 */
@Composable
fun SummaryHistory(repository: HealthRepository, padding: PaddingValues, state: LazyListState) {
	var days by rememberSaveable { mutableIntStateOf(HISTORY_STEP_DAYS) }
	val taken = stringResource(R.string.calendar_taken)
	val skipped = stringResource(R.string.dose_skipped)
	val missed = stringResource(R.string.dose_missed)
	val manual = stringResource(R.string.calendar_manual)
	val yes = stringResource(R.string.yes)
	val no = stringResource(R.string.no)
	val context = androidx.compose.ui.platform.LocalContext.current
	val flow = remember(repository, days, context) {
		val today = LocalDate.now()
		val from = today.minusDays(days - 1L)
		val fromMillis = from.startOfDayMillis()
		val toMillis = today.plusDays(1).startOfDayMillis()
		combine(
			repository.observeMedications(),
			repository.observeRecordTypes(activeOnly = false).map { it.localized(context) },
			repository.observeDoseEvents(fromMillis, toMillis),
			repository.observeRecords(null, fromMillis, toMillis),
			repository.observeSchedules(),
		) { meds, types, events, records, schedules -> HistorySource(meds, types, DoseActions.unscheduledTaken(events, schedules), records) }
			.mapLatest { source ->
				val byMed = source.medications.associateBy { it.id }
				val byType = source.types.associateBy { it.id }
				val now = LocalDateTime.now()
				val result = mutableListOf<TimelineEntry>()
				repository.plannedDoses(from, today).forEach { dose ->
					val status = dose.status
					if (status != DoseStatus.TAKEN && status != DoseStatus.SKIPPED && status != DoseStatus.MISSED) return@forEach
					val med = byMed[dose.medicationId] ?: return@forEach
					val label = when (status) { DoseStatus.TAKEN -> taken; DoseStatus.SKIPPED -> skipped; else -> missed }
					result += TimelineEntry(dose.moment, med.name, label, status, medication = med)
				}
				source.unscheduled
					.forEach { event ->
						val med = byMed[event.medicationId] ?: return@forEach
						result += TimelineEntry(event.takenAt.toLocalDateTime(), med.name, manual, DoseStatus.TAKEN, medication = med)
					}
				source.records.forEach { record ->
					val type = byType[record.typeId] ?: return@forEach
					result += TimelineEntry(record.recordedAt.toLocalDateTime(), type.name, recordDetail(type, record, yes, no), null, icon = recordIcon(type), fromHealthConnect = record.fromHealthConnect)
				}
				result.filter { !it.at.isAfter(now) }.groupBy { it.at.toLocalDate() }.toSortedMap(compareByDescending { it })
					.map { (day, list) -> day to list.sortedByDescending { it.at } }
			}
			.flowOn(Dispatchers.Default)
	}
	// Пока подгружается более длинный период, на экране остаётся прежний: список не мигает
	var groups by remember { mutableStateOf<List<Pair<LocalDate, List<TimelineEntry>>>?>(null) }
	LaunchedEffect(flow) { flow.collect { groups = it } }

	// Подгрузка: последняя видимая строка близко к концу — период шире
	LaunchedEffect(state) {
		snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index to state.layoutInfo.totalItemsCount }
			.collect { (last, total) ->
				if (last != null && total > 0 && last >= total - 6 && days < HISTORY_MAX_DAYS) days = minOf(days + HISTORY_STEP_DAYS, HISTORY_MAX_DAYS)
			}
	}

	ContentWidth {
		LazyColumn(
			Modifier.fillMaxSize(),
			state = state,
			contentPadding = listPadding(padding, bottomExtra = 24.dp),
			verticalArrangement = Arrangement.spacedBy(0.dp),
		) {
			val loaded = groups
			when {
				loaded == null -> item(key = "loading") { LoadingPane(PaddingValues(top = 48.dp)) }
				loaded.isEmpty() -> item(key = "empty") {
					EmptyState(icon = ActionIcons.chart, title = stringResource(R.string.calendar_list_empty), text = "")
				}
				else -> timelineDays(loaded) { MaterialTheme.colorScheme.background }
			}
		}
	}
}
