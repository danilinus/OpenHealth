package com.example.openhealth.ui.profile

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import com.example.openhealth.R
import com.example.openhealth.domain.PeriodType
import com.example.openhealth.domain.Schedule
import com.example.openhealth.domain.TimingNote
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.formatDate
import java.time.LocalDate

// Подписи графика приёма. Отдельной вкладки «Графики» нет: графики показываются в карточке препарата.

/** Подробности графика одной строкой (без времени): доза, период, когда принимать, даты. */
@Composable
internal fun scheduleDetails(schedule: Schedule, showDose: Boolean = true): String {
	val dosage = "${formatAmount(schedule.dosage)} ${stringResource(doseUnitRes(schedule.dosageUnit))}".takeIf { showDose }
	val timing = when (schedule.timingNote) {
		TimingNote.BY_TIME -> null
		TimingNote.OTHER -> schedule.note.takeIf { it.isNotBlank() }
		else -> stringResource(timingLabel(schedule.timingNote))
	}
	val today = LocalDate.now()
	val from = stringResource(R.string.schedule_from, formatDate(schedule.startDate)).takeIf { schedule.startDate.isAfter(today) }
	val until = schedule.endDate?.let { stringResource(R.string.schedule_until, formatDate(it)) }
	return listOfNotNull(dosage, periodText(schedule), timing, from, until).joinToString(" · ")
}

/** Период словами: «Каждый день», «Каждые 3 дн.», «По дням: Пн, Ср», «Приём 21 дн., пауза 7 дн.». */
@Composable
internal fun periodText(schedule: Schedule): String = when (schedule.periodType) {
	PeriodType.DAILY -> stringResource(R.string.period_daily_summary)
	PeriodType.EVERY_N_DAYS -> stringResource(R.string.period_every_n_summary, schedule.periodN ?: 1)
	PeriodType.WEEKDAYS -> {
		val names = stringArrayResource(R.array.weekdays_short)
		val days = names.filterIndexed { i, _ -> (schedule.weekdayMask ?: 0) and (1 shl i) != 0 }
		stringResource(R.string.period_weekdays_summary, days.joinToString(", "))
	}
	PeriodType.CYCLE -> schedule.takeAmount?.let { stringResource(R.string.period_cycle_amount_summary, it.stripTrailingZeros().toPlainString(), stringResource(doseUnitRes(schedule.dosageUnit)), schedule.pauseDays ?: 0) }
		?: stringResource(R.string.period_cycle_summary, schedule.takeDays ?: 0, schedule.pauseDays ?: 0)
	PeriodType.ROTATION -> stringResource(R.string.period_rotation_summary, schedule.rotation.joinToString(" → ") { it.distinct().size.toString() })
}

/** Времена приёма строкой: у чередования — по дням цикла через « | », пустой день — «—». */
internal fun scheduleTimesText(schedule: Schedule): String =
	if (schedule.periodType == PeriodType.ROTATION) {
		schedule.rotation.joinToString(" | ") { day -> day.sorted().joinToString(" ") { com.example.openhealth.ui.common.formatTime(it) }.ifEmpty { "—" } }
	} else {
		schedule.times.sorted().joinToString("  ") { com.example.openhealth.ui.common.formatTime(it) }
	}
