package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.LocalDate

/**
 * Бланк, переписанный внешним распознавателем (ИИ): строки таблицы как в бланке, без вычислений. [sex] и [ageYears] —
 * пол и возраст из бланка, если указаны; личных данных (ФИО, адреса) распознаватель не возвращает.
 */
data class AiLabReport(
	val date: LocalDate? = null,
	val laboratory: String? = null,
	val sex: Sex = Sex.UNSPECIFIED,
	val ageYears: BigDecimal? = null,
	val rows: List<LabTableRow> = emptyList(),
)

object LabAiReports {
	/**
	 * Значения из ответа распознавателя: каждая строка разбирается так же, как строка таблицы PDF ([LabReportParser.fromRow]) —
	 * число или текст, знак «<»/«>», единица, материал, норма для пола и возраста, параметр справочника. Пол — из бланка,
	 * иначе из профиля ([profileSex]). Повторы одного параметра в одном материале сводятся к первому.
	 */
	fun toReport(ai: AiLabReport, catalog: ReferenceCatalog?, profileSex: Sex = Sex.UNSPECIFIED): LabReport {
		val patient = LabPatient(if (ai.sex != Sex.UNSPECIFIED) ai.sex else profileSex, ai.ageYears)
		val values = LinkedHashMap<String, RecognizedValue>()
		ai.rows.forEach { row ->
			val value = LabReportParser.fromRow(row, catalog, patient) ?: return@forEach
			values.putIfAbsent((value.catalogCode ?: ReferenceCatalog.normalize(value.name)) + "|" + value.specimen.code, value)
		}
		return LabReport(ai.date, ai.laboratory?.trim()?.takeIf { it.isNotEmpty() }, values.values.toList())
	}
}
