@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.summary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.data.HealthRepository
import com.example.openhealth.domain.DoseSummary
import com.example.openhealth.domain.PeriodSummary
import com.example.openhealth.domain.SummaryPeriod
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.BackButton
import com.example.openhealth.ui.common.ConnectedChoice
import com.example.openhealth.ui.common.ContentWidth
import com.example.openhealth.ui.common.EmptyState
import com.example.openhealth.ui.common.LoadingPane
import com.example.openhealth.ui.common.SectionHeader
import com.example.openhealth.ui.common.TooltipIconButton
import com.example.openhealth.ui.common.listPadding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Сколько дней назад смотрим для серии без пропусков. */
private const val STREAK_LOOKBACK_DAYS = 366L

/** Итоги экрана: сводка периода и текущая серия на сегодня. */
private class SummaryData(val summary: PeriodSummary, val streak: Int)

/**
 * Сводка приёмов: процент выполнения за неделю или месяц, пропуски, серия без пропусков и столбцы по дням.
 * Учитываются приёмы не позже сегодня. Данные читаются один раз при открытии и при смене периода.
 */
@Composable
fun SummaryScreen(repository: HealthRepository, onBack: () -> Unit) {
	val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
	var period by rememberSaveable { mutableStateOf(SummaryPeriod.WEEK) }
	var anchorDay by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
	val anchor = LocalDate.ofEpochDay(anchorDay)
	val range = remember(period, anchor) { DoseSummary.range(period, anchor) }
	val (from, to) = range

	val data by produceState<SummaryData?>(initialValue = null, from, to) {
		value = null
		value = loadSummary(repository, from, to)
	}

	Scaffold(
		modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
		topBar = {
			MediumFlexibleTopAppBar(
				title = { Text(stringResource(R.string.summary_title)) },
				navigationIcon = { BackButton(onBack) },
				scrollBehavior = scrollBehavior,
			)
		},
	) { padding ->
		val loaded = data
		if (loaded == null) {
			LoadingPane(padding)
		} else {
			SummaryContent(
				padding = padding,
				period = period,
				from = from,
				to = to,
				data = loaded,
				onPeriod = { period = it },
				onShift = { steps ->
					val next = if (period == SummaryPeriod.WEEK) anchor.plusWeeks(steps.toLong()) else anchor.plusMonths(steps.toLong())
					anchorDay = next.toEpochDay()
				},
			)
		}
	}
}

/** Загрузка приёмов с запасом на серию и подсчёт — вне главного потока. */
private suspend fun loadSummary(repository: HealthRepository, from: LocalDate, to: LocalDate): SummaryData {
	val today = LocalDate.now()
	val doses = repository.plannedDoses(minOf(from, today.minusDays(STREAK_LOOKBACK_DAYS)), to)
	return withContext(Dispatchers.Default) {
		val known = doses.filter { !it.moment.toLocalDate().isAfter(today) }
		SummaryData(summary = DoseSummary.summarize(known, from, to), streak = DoseSummary.streak(known, today))
	}
}

@Composable
private fun SummaryContent(
	padding: PaddingValues,
	period: SummaryPeriod,
	from: LocalDate,
	to: LocalDate,
	data: SummaryData,
	onPeriod: (SummaryPeriod) -> Unit,
	onShift: (Int) -> Unit,
) {
	val summary = data.summary
	val days = remember(from, to, summary) { fillDays(from, to, summary.days) }
	ContentWidth {
		LazyColumn(
			Modifier.fillMaxSize(),
			contentPadding = listPadding(padding, bottomExtra = 24.dp),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			item(key = "period") {
				ConnectedChoice(
					options = listOf(
						SummaryPeriod.WEEK to stringResource(R.string.summary_week),
						SummaryPeriod.MONTH to stringResource(R.string.summary_month),
					),
					selected = period,
					onSelect = onPeriod,
					modifier = Modifier.fillMaxWidth(),
				)
			}
			item(key = "nav") {
				PeriodNav(label = periodLabel(period, from), onPrev = { onShift(-1) }, onNext = { onShift(1) })
			}
			item(key = "hero") { Hero(summary = summary, streak = data.streak) }
			item(key = "stats") { Stats(summary = summary) }
			if (summary.planned == 0) {
				item(key = "empty") {
					EmptyState(
						icon = ActionIcons.chart,
						title = stringResource(R.string.summary_empty_title),
						text = stringResource(R.string.summary_empty),
					)
				}
			} else {
				item(key = "bars-header") { SectionHeader(stringResource(R.string.summary_by_day)) }
				item(key = "bars") {
					Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
						Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
							DayBars(days = days, period = period, modifier = Modifier.fillMaxWidth())
							BarLegend()
						}
					}
				}
			}
		}
	}
}

/** Переключатель периода: стрелки листают неделю или месяц, в центре — подпись диапазона. */
@Composable
private fun PeriodNav(label: String, onPrev: () -> Unit, onNext: () -> Unit) {
	Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
		TooltipIconButton(stringResource(R.string.summary_prev), Icons.Rounded.ChevronLeft, onPrev)
		Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
			Text(label, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1)
		}
		TooltipIconButton(stringResource(R.string.summary_next), Icons.Rounded.ChevronRight, onNext)
	}
}

/** Крупный блок: кольцо выполнения слева, текущая серия справа. */
@Composable
private fun Hero(summary: PeriodSummary, streak: Int) {
	Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
		Row(
			Modifier.padding(20.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(20.dp),
		) {
			PercentRing(percent = summary.percent, modifier = Modifier.size(136.dp))
			Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
				Text(
					stringResource(R.string.summary_streak),
					style = MaterialTheme.typography.bodyMedium,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
				)
				Text(
					stringResource(R.string.summary_streak_value, streak),
					style = MaterialTheme.typography.headlineLargeEmphasized,
					color = MaterialTheme.colorScheme.primary,
					maxLines = 1,
					softWrap = false,
				)
			}
		}
	}
}

/** Четыре счётчика: принято, пропущено, просрочено (отмечено автоматически), без отметки. */
@Composable
private fun Stats(summary: PeriodSummary) {
	val colors = MaterialTheme.colorScheme
	Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
		Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
			StatTile(
				label = stringResource(R.string.summary_taken), value = summary.taken,
				container = colors.primaryContainer, content = colors.onPrimaryContainer, modifier = Modifier.weight(1f),
			)
			StatTile(
				label = stringResource(R.string.summary_skipped), value = summary.skipped,
				container = colors.errorContainer, content = colors.onErrorContainer, modifier = Modifier.weight(1f),
			)
		}
		Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
			StatTile(
				label = stringResource(R.string.summary_missed), value = summary.missed,
				container = colors.errorContainer, content = colors.onErrorContainer, modifier = Modifier.weight(1f),
			)
			StatTile(
				label = stringResource(R.string.summary_pending), value = summary.pending,
				container = colors.surfaceContainerHighest, content = colors.onSurface, modifier = Modifier.weight(1f),
			)
		}
	}
}

@Composable
private fun StatTile(
	label: String,
	value: Int,
	container: Color,
	content: Color,
	modifier: Modifier = Modifier,
) {
	Surface(modifier, shape = MaterialTheme.shapes.large, color = container) {
		Column(Modifier.padding(14.dp)) {
			Text(value.toString(), style = MaterialTheme.typography.titleLargeEmphasized, color = content)
			Spacer(Modifier.size(2.dp))
			Text(label, style = MaterialTheme.typography.labelLarge, color = content)
		}
	}
}

/** Подпись диапазона: «19 окт. – 25 окт.» для недели, «Октябрь 2026» для месяца. */
private fun periodLabel(period: SummaryPeriod, from: LocalDate): String = when (period) {
	SummaryPeriod.WEEK -> {
		val to = from.plusDays(6)
		val pattern = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
		"${from.format(pattern)} – ${to.format(pattern)}"
	}
	SummaryPeriod.MONTH -> from.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.getDefault()))
		.replaceFirstChar { it.titlecase(Locale.getDefault()) }
}
