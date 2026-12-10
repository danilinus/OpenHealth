package com.example.openhealth.data

import com.example.openhealth.domain.LabReference
import com.example.openhealth.domain.MeasurementReference
import com.example.openhealth.domain.ReferenceBook
import com.example.openhealth.domain.ReferenceRange
import com.example.openhealth.domain.ReferenceZones
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Референсы профиля в текст и обратно: так они лежат в настройках профиля и в документе синхронизации.
 * Числа — десятичные строки ([java.math.BigDecimal.toPlainString]), без потерь. `min`/`max` — норма (зелёная зона),
 * `yellow*`/`orange*` — внешние зоны; `catalog` — значение из справочника (без отметки — правка пользователя).
 */
object ReferenceCodec {
	private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

	@Serializable
	private data class ZonesDto(
		val min: String? = null,
		val max: String? = null,
		val yellowMin: String? = null,
		val yellowMax: String? = null,
		val orangeMin: String? = null,
		val orangeMax: String? = null,
		val catalog: Boolean = false,
	)

	@Serializable
	private data class LabDto(
		val name: String,
		val unit: String = "",
		val code: String? = null,
		val min: String? = null,
		val max: String? = null,
		val yellowMin: String? = null,
		val yellowMax: String? = null,
		val orangeMin: String? = null,
		val orangeMax: String? = null,
		val catalog: Boolean = false,
	)

	@Serializable
	private data class BookDto(val measurements: Map<String, ZonesDto> = emptyMap(), val labs: List<LabDto> = emptyList())

	fun encode(book: ReferenceBook): String = json.encodeToString(
		BookDto.serializer(),
		BookDto(
			measurements = book.measurements.toSortedMap().mapValues { (_, m) ->
				val z = m.zones
				ZonesDto(z.green.min.s, z.green.max.s, z.yellow.min.s, z.yellow.max.s, z.orange.min.s, z.orange.max.s, !m.custom)
			},
			labs = book.labs.map {
				val z = it.zones
				LabDto(it.name, it.unit, it.code, z.green.min.s, z.green.max.s, z.yellow.min.s, z.yellow.max.s, z.orange.min.s, z.orange.max.s, !it.custom)
			},
		),
	)

	/** Пустая или повреждённая строка — пустой набор: референсы не должны ломать открытие профиля. Неверные зоны отбрасываются. */
	fun decode(text: String?): ReferenceBook {
		if (text.isNullOrBlank()) return ReferenceBook()
		val dto = runCatching { json.decodeFromString(BookDto.serializer(), text) }.getOrNull() ?: return ReferenceBook()
		return ReferenceBook(
			measurements = dto.measurements.mapNotNull { (key, z) ->
				zones(z.min, z.max, z.yellowMin, z.yellowMax, z.orangeMin, z.orangeMax)?.let { key to MeasurementReference(it, custom = !z.catalog) }
			}.toMap(),
			labs = dto.labs.filter { it.name.isNotBlank() }.mapNotNull { l ->
				zones(l.min, l.max, l.yellowMin, l.yellowMax, l.orangeMin, l.orangeMax)?.let {
					LabReference(l.name.trim(), l.unit, it, l.code, custom = !l.catalog)
				}
			},
		)
	}

	private val java.math.BigDecimal?.s: String? get() = this?.toPlainString()

	private fun zones(vararg bounds: String?): ReferenceZones? {
		val b = bounds.map { it?.toBigDecimalOrNull() }
		return ReferenceZones(ReferenceRange(b[0], b[1]), ReferenceRange(b[2], b[3]), ReferenceRange(b[4], b[5])).takeIf { it.isValid }
	}
}
