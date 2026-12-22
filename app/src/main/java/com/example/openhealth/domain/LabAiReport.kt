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
	 * иначе из профиля ([profileSex]). Точные повторы сводятся к одному; всё, что не разобралось или спорит с уже взятым
	 * значением, попадает в [LabReport.skipped] — ни одна строка с результатом не пропадает молча.
	 */
	fun toReport(ai: AiLabReport, catalog: ReferenceCatalog?, profileSex: Sex = Sex.UNSPECIFIED): LabReport {
		val patient = LabPatient(if (ai.sex != Sex.UNSPECIFIED) ai.sex else profileSex, ai.ageYears)
		val values = LabValueMerge()
		val skipped = ArrayList<SkippedLine>()
		LabReportParser.withPairUnits(ai.rows).forEach { (row, hint) ->
			val value = LabReportParser.fromRow(row, catalog, patient, hint)
			if (value != null) values.add(value) else LabReportParser.skippedRow(row)?.let(skipped::add)
		}
		return LabReport(ai.date, ai.laboratory?.trim()?.takeIf { it.isNotEmpty() }, values.values, (skipped + values.repeated).distinctBy { it.text })
	}
}
