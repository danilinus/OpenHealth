package com.example.openhealth.domain

import java.time.LocalTime

/** Подряд идущие дни цикла чередования с одним и тем же набором времён: дни [first]..[last] (с 1). Пустой [times] — пауза. */
data class RotationRun(val first: Int, val last: Int, val times: List<LocalTime>) {
	val single: Boolean get() = first == last
}

/** Чередование приёма по дням цикла, разложенное для показа человеку. */
object RotationDays {
	/** Дни цикла [rotation], склеенные в отрезки с одинаковыми временами (порядок времён внутри дня не важен). */
	fun runs(rotation: List<List<LocalTime>>): List<RotationRun> {
		val result = ArrayList<RotationRun>()
		rotation.forEachIndexed { index, day ->
			val times = day.distinct().sorted()
			val previous = result.lastOrNull()
			if (previous != null && previous.times == times) {
				result[result.lastIndex] = previous.copy(last = index + 1)
			} else {
				result += RotationRun(index + 1, index + 1, times)
			}
		}
		return result
	}
}
