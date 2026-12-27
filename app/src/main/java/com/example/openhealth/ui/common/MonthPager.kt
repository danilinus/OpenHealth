package com.example.openhealth.ui.common

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

// Общее для календарей по месяцам: страницы листаются свайпом влево и вправо (HorizontalPager), заголовок со стрелками
// меняет месяц анимированно. Страница с индексом 0 — месяц `first`.

/** Сколько месяцев от [first] до [month] (отрицательное, если [month] раньше). */
fun monthsBetween(first: YearMonth, month: YearMonth): Int = (month.year - first.year) * 12 + (month.monthValue - first.monthValue)

/** Месяц страницы [page] при первом месяце [first]. */
fun pageMonth(first: YearMonth, page: Int): YearMonth = first.plusMonths(page.toLong())

/** Состояние листания по месяцам от [first] до [last] включительно; начинается с месяца [initial]. */
@Composable
fun rememberMonthPagerState(initial: YearMonth, first: YearMonth, last: YearMonth): PagerState {
	val count = monthsBetween(first, last) + 1
	return rememberPagerState(initialPage = monthsBetween(first, initial).coerceIn(0, count - 1)) { count }
}

/** «Октябрь 2026». */
fun monthTitle(month: YearMonth): String =
	month.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault()).replaceFirstChar { it.titlecase(Locale.getDefault()) } + " " + month.year

/**
 * Название месяца со стрелками. Следует за листанием (в том числе свайпом): текст меняется со сдвигом в сторону
 * листания; стрелки листают страницы анимированно.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MonthTitleBar(state: PagerState, first: YearMonth, modifier: Modifier = Modifier) {
	val scope = rememberCoroutineScope()
	val month = pageMonth(first, state.currentPage)
	Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
		TooltipIconButton(
			stringResource(R.string.summary_prev),
			Icons.Rounded.ChevronLeft,
			{ scope.launch { state.animateScrollToPage(state.currentPage - 1) } },
			enabled = state.currentPage > 0,
		)
		Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
			AnimatedContent(
				targetState = month,
				transitionSpec = {
					val direction = if (targetState > initialState) 1 else -1
					(slideInHorizontally { width -> direction * width / 3 } + fadeIn()) togetherWith (slideOutHorizontally { width -> -direction * width / 3 } + fadeOut()) using
						// Название сдвигается за свою ширину: с обрезкой у него пропадали крайние буквы
						SizeTransform(clip = false)
				},
				label = "month title",
			) { m ->
				Text(monthTitle(m), style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1)
			}
		}
		TooltipIconButton(
			stringResource(R.string.summary_next),
			Icons.Rounded.ChevronRight,
			{ scope.launch { state.animateScrollToPage(state.currentPage + 1) } },
			enabled = state.currentPage < state.pageCount - 1,
		)
	}
}

/** Строка дней недели «пн … вс» над сеткой месяца; [spacing] — зазор между колонками, как у сетки. */
@Composable
fun WeekdayHeader(modifier: Modifier = Modifier, spacing: androidx.compose.ui.unit.Dp = 4.dp) {
	Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing)) {
		(1..7).forEach { n ->
			Text(
				DayOfWeek.of(n).getDisplayName(TextStyle.SHORT, Locale.getDefault()),
				style = MaterialTheme.typography.labelSmall,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
				textAlign = TextAlign.Center,
				modifier = Modifier.weight(1f),
			)
		}
	}
}

/** 42 клетки сетки месяца (6 недель, неделя с понедельника): даты месяца, остальное — `null`. */
fun monthCells(month: YearMonth): List<java.time.LocalDate?> {
	val first = month.atDay(1)
	val lead = first.dayOfWeek.value - 1
	return List(42) { index ->
		val offset = index - lead
		if (offset in 0 until month.lengthOfMonth()) first.plusDays(offset.toLong()) else null
	}
}
