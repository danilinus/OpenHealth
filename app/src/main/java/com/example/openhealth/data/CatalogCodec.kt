package com.example.openhealth.data

import com.example.openhealth.domain.CatalogLab
import com.example.openhealth.domain.CatalogMeasurement
import com.example.openhealth.domain.ReferenceCatalog
import com.example.openhealth.domain.ReferenceRange
import com.example.openhealth.domain.ReferenceZones
import com.example.openhealth.domain.SexZones
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Файл справочника референсов (`catalog/references.json` в репозитории: встроен в приложение и отдаётся сервером).
 * Зона — строка «от..до», пустая сторона — граница не задана: «90..119», «..5.2», «8000..». Числа без потерь
 * ([java.math.BigDecimal]). Неверные зоны и параметры отбрасываются, а не роняют чтение.
 */
object CatalogCodec {
	private val json = Json { ignoreUnknownKeys = true }

	@Serializable
	private data class ZonesDto(val green: String? = null, val yellow: String? = null, val orange: String? = null)

	@Serializable
	private data class SexZonesDto(val any: ZonesDto? = null, val female: ZonesDto? = null, val male: ZonesDto? = null)

	@Serializable
	private data class MeasurementDto(val key: String, val zones: SexZonesDto = SexZonesDto())

	@Serializable
	private data class LabDto(
		val code: String,
		val names: Map<String, String>,
		val aliases: List<String> = emptyList(),
		val group: String? = null,
		val unit: String = "",
		val molarMass: String? = null,
		val units: Map<String, String> = emptyMap(),
		val zones: SexZonesDto = SexZonesDto(),
	)

	@Serializable
	private data class CatalogDto(
		val version: Int = 0,
		val groups: Map<String, Map<String, String>> = emptyMap(),
		val measurements: List<MeasurementDto> = emptyList(),
		val labs: List<LabDto> = emptyList(),
	)

	/** `null` — текст не читается как справочник. */
	fun decode(text: String?): ReferenceCatalog? {
		if (text.isNullOrBlank()) return null
		val dto = runCatching { json.decodeFromString(CatalogDto.serializer(), text) }.getOrNull() ?: return null
		return ReferenceCatalog(
			version = dto.version,
			groups = dto.groups,
			measurements = dto.measurements.map { CatalogMeasurement(it.key, sexZones(it.zones)) },
			labs = dto.labs.filter { it.code.isNotBlank() && it.names.isNotEmpty() }.map { lab ->
				CatalogLab(
					code = lab.code,
					names = lab.names,
					aliases = lab.aliases,
					group = lab.group,
					unit = lab.unit,
					molarMass = lab.molarMass?.toBigDecimalOrNull()?.takeIf { it.signum() > 0 },
					units = lab.units.mapNotNull { (unit, factor) -> factor.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }?.let { unit to it } }.toMap(),
					zones = sexZones(lab.zones),
				)
			},
		)
	}

	/** Версия без разбора всего файла: для ответа сервера «есть ли новее». */
	fun version(text: String): Int? = runCatching { json.decodeFromString(CatalogDto.serializer(), text).version }.getOrNull()

	private fun sexZones(dto: SexZonesDto) = SexZones(dto.any?.let(::zones), dto.female?.let(::zones), dto.male?.let(::zones))

	private fun zones(dto: ZonesDto): ReferenceZones? {
		val zones = ReferenceZones(range(dto.green) ?: return null, range(dto.yellow) ?: return null, range(dto.orange) ?: return null)
		return zones.takeIf { it.isValid && !it.isEmpty }
	}

	/** «от..до» → диапазон; пусто — граница не задана; `null` — строка не читается. */
	internal fun range(text: String?): ReferenceRange? {
		if (text.isNullOrBlank()) return ReferenceRange()
		val parts = text.split("..").map { it.trim() }.takeIf { it.size == 2 } ?: return null
		val min = if (parts[0].isEmpty()) null else parts[0].toBigDecimalOrNull() ?: return null
		val max = if (parts[1].isEmpty()) null else parts[1].toBigDecimalOrNull() ?: return null
		return ReferenceRange(min, max)
	}
}
