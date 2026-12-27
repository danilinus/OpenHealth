package com.example.openhealth.data

import com.example.openhealth.domain.CatalogLab
import com.example.openhealth.domain.CatalogMeasurement
import com.example.openhealth.domain.LabSpecimen
import com.example.openhealth.domain.NormRule
import com.example.openhealth.domain.Norms
import com.example.openhealth.domain.ReferenceCatalog
import com.example.openhealth.domain.ReferenceRange
import com.example.openhealth.domain.ReferenceZones
import com.example.openhealth.domain.Sex
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Файл справочника норм (`catalog/references.json` в репозитории: встроен в приложение и отдаётся сервером).
 * Зона — строка «от..до», пустая сторона — граница не задана: «90..119», «..5.2», «8000..». Числа без потерь
 * ([java.math.BigDecimal]). Неверные зоны и параметры отбрасываются, а не роняют чтение.
 *
 * Нормы параметра — список `norms`: зоны и условия `sex` (`female` / `male`), `age` (годы «от..до», до — не включая:
 * «18..60», «..1», «0.08..»), `trimester` (0 — любой срок беременности, 1–3), `regions` (коды из `regions` справочника),
 * `note`. Прежний вид `zones` с ключами `any` / `female` / `male` тоже читается.
 */
object CatalogCodec {
	private val json = Json { ignoreUnknownKeys = true }

	@Serializable
	private data class ZonesDto(val green: String? = null, val yellow: String? = null, val orange: String? = null)

	@Serializable
	private data class SexZonesDto(val any: ZonesDto? = null, val female: ZonesDto? = null, val male: ZonesDto? = null)

	@Serializable
	private data class NormDto(
		val green: String? = null,
		val yellow: String? = null,
		val orange: String? = null,
		val sex: String? = null,
		val age: String? = null,
		val trimester: Int? = null,
		val regions: List<String> = emptyList(),
		val note: String = "",
		val noteEn: String = "",
	)

	@Serializable
	private data class MeasurementDto(val key: String, val zones: SexZonesDto = SexZonesDto(), val norms: List<NormDto> = emptyList())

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
		val norms: List<NormDto> = emptyList(),
		val specimen: String? = null,
		val description: Map<String, String> = emptyMap(),
		val normWords: Map<String, List<String>> = emptyMap(),
	)

	@Serializable
	private data class CatalogDto(
		val version: Int = 0,
		val groups: Map<String, Map<String, String>> = emptyMap(),
		val regions: Map<String, Map<String, String>> = emptyMap(),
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
			regions = dto.regions,
			measurements = dto.measurements.map { CatalogMeasurement(it.key, norms(it.zones, it.norms)) },
			labs = dto.labs.filter { it.code.isNotBlank() && it.names.isNotEmpty() }.map { lab ->
				CatalogLab(
					code = lab.code,
					names = lab.names,
					aliases = lab.aliases,
					group = lab.group,
					unit = lab.unit,
					molarMass = lab.molarMass?.toBigDecimalOrNull()?.takeIf { it.signum() > 0 },
					units = lab.units.mapNotNull { (unit, factor) -> factor.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }?.let { unit to it } }.toMap(),
					norms = norms(lab.zones, lab.norms),
					specimen = LabSpecimen.of(lab.specimen),
					description = lab.description,
					normWords = lab.normWords.mapValues { (_, words) -> words.map { it.trim() }.filter { it.isNotEmpty() } }.filterValues { it.isNotEmpty() },
				)
			},
		)
	}

	/** Версия без разбора всего файла: для ответа сервера «есть ли новее». */
	fun version(text: String): Int? = runCatching { json.decodeFromString(CatalogDto.serializer(), text).version }.getOrNull()

	private fun norms(old: SexZonesDto, list: List<NormDto>): List<NormRule> =
		Norms.ofSexZones(old.any?.let(::zones), old.female?.let(::zones), old.male?.let(::zones)) + list.mapNotNull(::rule)

	private fun rule(dto: NormDto): NormRule? {
		val zones = zones(ZonesDto(dto.green, dto.yellow, dto.orange)) ?: return null
		val sex = when (dto.sex?.lowercase()) {
			null, "", "any" -> Sex.UNSPECIFIED
			"female" -> Sex.FEMALE
			"male" -> Sex.MALE
			else -> return null
		}
		val age = range(dto.age) ?: return null
		if (age.min != null && age.max != null && age.min >= age.max) return null
		val trimester = dto.trimester?.takeIf { it in 0..3 } ?: if (dto.trimester != null) return null else null
		return NormRule(zones, sex, age.min, age.max, trimester, dto.regions.filter { it.isNotBlank() }.toSet(), dto.note, dto.noteEn)
	}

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
