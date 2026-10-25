package com.example.openhealth.domain

/** Отсрочка приёма из уведомления: допустимые длительности, момент повторного срабатывания и условие, при котором будильник ставится. */
object SnoozePolicy {
	/** Варианты длительности в минутах (Настройки → Напоминания). */
	val MINUTES: List<Int> = listOf(5, 10, 15, 30, 60)

	const val DEFAULT_MINUTES = 30

	/** Допустимая длительность; для неизвестного или отсутствующего значения — [DEFAULT_MINUTES]. */
	fun normalize(minutes: Int?): Int = minutes?.takeIf { it in MINUTES } ?: DEFAULT_MINUTES

	/** Момент повторного срабатывания: [nowMillis] + [minutes], epoch millis. */
	fun fireAt(nowMillis: Long, minutes: Int): Long = nowMillis + minutes * 60_000L

	/**
	 * Повтор неотмеченного уведомления: через [minutes] после [nowMillis], если до срока пропуска [deadlineMillis]
	 * (ночной порог, см. [DoseAttribution.deadline]) повтор ещё успевает. `null` — повторять больше не нужно.
	 */
	fun repeatAt(nowMillis: Long, minutes: Int, deadlineMillis: Long): Long? =
		fireAt(nowMillis, minutes).takeIf { it < deadlineMillis }

	/** Отсрочку ставим, только если график ещё существует и напоминает, а приём ещё не отмечен. */
	fun allowed(scheduleFound: Boolean, remindersEnabled: Boolean, alreadyMarked: Boolean): Boolean =
		scheduleFound && remindersEnabled && !alreadyMarked
}
