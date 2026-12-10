package com.example.openhealth.data

import com.example.openhealth.domain.LabReference
import com.example.openhealth.domain.ReferenceBook
import com.example.openhealth.domain.ReferenceRange
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.math.BigDecimal

/**
 * Референсы в текст и обратно: так они лежат в настройках приложения (DataStore), в настройках профиля и в документе
 * синхронизации. Числа — десятичные строки ([BigDecimal.toPlainString]), без потерь.
 */
object ReferenceCodec {
	private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

	@Serializable
	private data class RangeDto(val min: String? = null, val max: String? = null)

	@Serializable
	private data class LabDto(val name: String, val unit: String = "", val min: String? = null, val max: String? = null)

	@Serializable
	private data class BookDto(val measurements: Map<String, RangeDto> = emptyMap(), val labs: List<LabDto> = emptyList())

	fun encode(book: ReferenceBook): String = json.encodeToString(
		BookDto.serializer(),
		BookDto(
			measurements = book.measurements.toSortedMap().mapValues { (_, r) -> RangeDto(r.min?.toPlainString(), r.max?.toPlainString()) },
			labs = book.labs.map { LabDto(it.name, it.unit, it.range.min?.toPlainString(), it.range.max?.toPlainString()) },
		),
	)

	/** Пустая или повреждённая строка — пустой набор: референсы не должны ломать открытие приложения. */
	fun decode(text: String?): ReferenceBook {
		if (text.isNullOrBlank()) return ReferenceBook()
		val dto = runCatching { json.decodeFromString(BookDto.serializer(), text) }.getOrNull() ?: return ReferenceBook()
		return ReferenceBook(
			measurements = dto.measurements.mapNotNull { (key, r) -> range(r.min, r.max)?.let { key to it } }.toMap(),
			labs = dto.labs.mapNotNull { l -> range(l.min, l.max)?.let { LabReference(l.name, l.unit, it) } },
		)
	}

	private fun range(min: String?, max: String?): ReferenceRange? {
		val parsed = ReferenceRange(min?.toBigDecimalOrNull(), max?.toBigDecimalOrNull())
		return parsed.takeIf { it.isValid }
	}
}
