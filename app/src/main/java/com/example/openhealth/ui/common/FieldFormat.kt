package com.example.openhealth.ui.common

import com.example.openhealth.domain.RecordField
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

/** Ключи полей, которые показываются не «числом с единицей»: сон — часами и минутами, шаги — с разделителем тысяч. */
private const val SLEEP_FIELD = "sleepMin"
private const val STEPS_FIELD = "steps"

/** Сокращения часов и минут на языке интерфейса. */
private val durationUnits: Pair<String, String>
	get() = when (Locale.getDefault().language) {
		"ru" -> "ч." to "м."
		"de" -> "Std." to "Min."
		else -> "h" to "min"
	}

/** Длительность «7 ч. 40 м.»: нулевые части опускаются («7 ч.», «40 м.»); отрицательное и ноль — «0 м.». */
fun formatDuration(totalMinutes: Int, hours: String = durationUnits.first, minutes: String = durationUnits.second): String {
	val total = totalMinutes.coerceAtLeast(0)
	val h = total / 60
	val m = total % 60
	return when {
		h > 0 && m > 0 -> "$h $hours $m $minutes"
		h > 0 -> "$h $hours"
		else -> "$m $minutes"
	}
}

/** Значение поля для показа: сон — «7 ч. 40 м.», шаги — «2 309 шагов», остальное — число с единицей поля. */
fun formatFieldValue(field: RecordField, raw: String): String {
	val number = raw.toBigDecimalOrNull() ?: return raw
	return when (field.key) {
		SLEEP_FIELD -> formatDuration(number.toInt())
		STEPS_FIELD -> NumberFormat.getIntegerInstance(Locale.getDefault()).format(number.toLong()) + field.unit?.let { " $it" }.orEmpty()
		else -> listOfNotNull(formatAmount(number), field.unit).joinToString(" ")
	}
}

fun formatFieldValue(field: RecordField, value: BigDecimal): String = formatFieldValue(field, value.toPlainString())

/** Поля, у которых значения за день складываются и рисуются столбцами, а не линией. */
fun RecordField.isDailyTotal(): Boolean = key == SLEEP_FIELD || key == STEPS_FIELD || key == "activeKcal" || key == "distanceKm"
