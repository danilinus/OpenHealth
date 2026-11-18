package com.example.openhealth.data.report

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.openhealth.R
import com.example.openhealth.data.HealthRepository
import com.example.openhealth.domain.DoseActions
import com.example.openhealth.domain.PeriodOverview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Отчёт о здоровье за период для врача: PDF с приёмом лекарств и итогами и графиками измерений. */
class ReportPdf(private val context: Context) {
	/** Собирает данные отчёта профиля [profileName] за [days] дней, кончая сегодняшним. */
	suspend fun load(repository: HealthRepository, profileName: String, days: Int): ReportData = withContext(Dispatchers.Default) {
		val to = LocalDate.now()
		val from = to.minusDays(days - 1L)
		val zone = ZoneId.systemDefault()
		val fromMs = from.atStartOfDay(zone).toInstant().toEpochMilli()
		val toMs = to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
		val threshold = repository.observeNightThreshold().first()
		val doses = repository.plannedDoses(from, to)
		val events = repository.observeDoseEvents(fromMs, toMs).first()
		val scheduleIds = repository.observeSchedules().first().map { it.id }.toSet()
		val manual = DoseActions.unscheduledTaken(events, scheduleIds)
			.groupBy({ it.medicationId }, { Instant.ofEpochMilli(it.takenAt).atZone(zone).toLocalDateTime() })
		val now = LocalDateTime.now()
		val medications = repository.observeMedications().first().mapNotNull { med ->
			val planned = PeriodOverview.medications(doses.filter { it.medicationId == med.id }, from, to, now, threshold).firstOrNull()
			PeriodOverview.withManual(planned, med.id, from, to, manual[med.id].orEmpty())
				?.let { MedicationLine(med.name, it.planned, it.taken, it.failed) }
		}.sortedBy { it.name.lowercase() }
		val records = repository.observeRecords(null, fromMs, toMs).first()
		val measurements = repository.observeRecordTypes(activeOnly = false).first().mapNotNull { type ->
			val own = records.filter { it.typeId == type.id && !it.deleted }
			if (own.isEmpty()) return@mapNotNull null
			val fields = PeriodOverview.series(type, own).mapNotNull { ReportMath.stats(it) }
			if (fields.isEmpty()) null else MeasurementBlock(type.name, own.size, fields)
		}.sortedBy { it.name.lowercase() }
		ReportData(profileName, from, to, medications, measurements)
	}

	/** Рисует отчёт в файл PDF во внутреннем кэше и возвращает адрес для «Поделиться». */
	suspend fun write(data: ReportData): android.net.Uri = withContext(Dispatchers.IO) {
		val dir = File(context.cacheDir, "reports").apply { mkdirs() }
		dir.listFiles()?.forEach { it.delete() }
		val file = File(dir, "openhealth-${data.to}.pdf")
		val document = PdfDocument()
		try {
			Writer(document, context).draw(data)
			file.outputStream().use { document.writeTo(it) }
		} finally {
			document.close()
		}
		FileProvider.getUriForFile(context, "${context.packageName}.files", file)
	}

	/** Постраничное рисование: A4, свои отступы, перенос на новую страницу, когда блок не помещается. */
	private class Writer(private val document: PdfDocument, private val context: Context) {
		private val width = 595
		private val height = 842
		private val margin = 40f
		private val contentWidth = width - 2 * margin
		private var page: PdfDocument.Page? = null
		private var canvas: Canvas? = null
		private var y = 0f
		private var number = 0

		// Документ для печати: цвета заданы здесь, а не темой приложения
		private val ink = Color.rgb(32, 38, 36)
		private val muted = Color.rgb(100, 110, 106)
		private val accent = Color.rgb(14, 107, 79)
		private val line = Color.rgb(210, 218, 214)
		private val title = paint(22f, bold = true, color = ink)
		private val heading = paint(14f, bold = true, color = accent)
		private val body = paint(10.5f, color = ink)
		private val bodyBold = paint(10.5f, bold = true, color = ink)
		private val small = paint(9f, color = muted)

		private fun paint(size: Float, bold: Boolean = false, color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
			textSize = size
			this.color = color
			typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
		}

		private fun newPage() {
			finishPage()
			number++
			page = document.startPage(PdfDocument.PageInfo.Builder(width, height, number).create())
			canvas = page!!.canvas
			y = margin
		}

		private fun finishPage() {
			val current = page ?: return
			canvas!!.drawText(context.getString(R.string.report_footer, number), margin, height - 20f, small)
			document.finishPage(current)
			page = null
		}

		/** Место под блок высотой [needed]: иначе новая страница. */
		private fun ensure(needed: Float) {
			if (page == null || y + needed > height - margin - 12f) newPage()
		}

		private val dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

		fun draw(data: ReportData) {
			newPage()
			canvas!!.drawText(context.getString(R.string.report_title), margin, y + 22f, title)
			y += 34f
			canvas!!.drawText(data.profileName, margin, y + 12f, bodyBold)
			y += 16f
			canvas!!.drawText(
				context.getString(R.string.report_period, dateFormat.format(data.from), dateFormat.format(data.to)),
				margin, y + 12f, body,
			)
			y += 30f

			if (data.medications.isNotEmpty()) {
				section(context.getString(R.string.report_medications))
				medicationRows(data.medications)
			}
			data.measurements.forEach { measurement(it) }
			if (data.medications.isEmpty() && data.measurements.isEmpty()) {
				canvas!!.drawText(context.getString(R.string.report_empty), margin, y + 12f, body)
			}
			finishPage()
		}

		private fun section(text: String) {
			ensure(40f)
			canvas!!.drawText(text, margin, y + 14f, heading)
			y += 22f
			rule()
		}

		private fun rule() {
			canvas!!.drawLine(margin, y, width - margin, y, Paint().apply { color = line; strokeWidth = 0.8f })
			y += 6f
		}

		private fun medicationRows(rows: List<MedicationLine>) {
			val colTaken = margin + contentWidth * 0.58f
			val colPercent = margin + contentWidth * 0.80f
			ensure(20f)
			canvas!!.drawText(context.getString(R.string.report_col_medication), margin, y + 10f, small)
			canvas!!.drawText(context.getString(R.string.report_col_taken), colTaken, y + 10f, small)
			canvas!!.drawText(context.getString(R.string.report_col_missed), colPercent, y + 10f, small)
			y += 18f
			for (row in rows) {
				ensure(20f)
				canvas!!.drawText(ellipsize(row.name, colTaken - margin - 8f, body), margin, y + 11f, body)
				canvas!!.drawText(
					if (row.planned == 0) context.getString(R.string.report_no_plan)
					else context.getString(R.string.report_taken_of, row.taken, row.planned, row.percent ?: 0),
					colTaken, y + 11f, body,
				)
				canvas!!.drawText(row.failed.toString(), colPercent, y + 11f, if (row.failed > 0) bodyBold else body)
				y += 20f
			}
			y += 14f
		}

		private fun measurement(block: MeasurementBlock) {
			section(context.getString(R.string.report_measurement, block.name, block.records))
			val cols = listOf(0.30f, 0.45f, 0.58f, 0.72f, 0.86f).map { margin + contentWidth * it }
			ensure(20f)
			listOf(R.string.report_col_min, R.string.report_col_max, R.string.report_col_avg, R.string.report_col_last).forEachIndexed { i, id ->
				canvas!!.drawText(context.getString(id), cols[i + 1], y + 10f, small)
			}
			y += 18f
			for (field in block.fields) {
				ensure(20f)
				canvas!!.drawText(listOfNotNull(field.label, field.unit?.let { "($it)" }).joinToString(" "), margin, y + 11f, bodyBold)
				listOf(field.min, field.max, field.average, field.last).forEachIndexed { i, v ->
					canvas!!.drawText(v.stripTrailingZeros().toPlainString(), cols[i + 1], y + 11f, body)
				}
				y += 20f
			}
			y += 4f
			for (field in block.fields.filter { it.points.size >= 2 }) chart(field)
			y += 10f
		}

		/** График значений за период: ось времени слева направо, подписи минимума и максимума. */
		private fun chart(field: FieldStats) {
			val h = 90f
			ensure(h + 26f)
			canvas!!.drawText(field.label, margin, y + 9f, small)
			y += 14f
			val left = margin + 34f
			val right = width - margin
			val top = y
			val bottom = y + h
			val frame = Paint().apply { color = line; strokeWidth = 0.8f }
			canvas!!.drawLine(left, top, left, bottom, frame)
			canvas!!.drawLine(left, bottom, right, bottom, frame)
			val min = field.min.toDouble()
			val max = field.max.toDouble().let { if (it == min) it + 1 else it }
			val t0 = field.points.first().at.toDouble()
			val t1 = field.points.last().at.toDouble().let { if (it == t0) it + 1 else it }
			fun px(t: Long) = (left + (t - t0) / (t1 - t0) * (right - left)).toFloat()
			fun py(v: Double) = (bottom - 6f - (v - min) / (max - min) * (h - 12f)).toFloat()
			canvas!!.drawText(field.max.stripTrailingZeros().toPlainString(), margin, top + 9f, small)
			canvas!!.drawText(field.min.stripTrailingZeros().toPlainString(), margin, bottom, small)
			val path = Path()
			field.points.forEachIndexed { i, p ->
				if (i == 0) path.moveTo(px(p.at), py(p.value.toDouble())) else path.lineTo(px(p.at), py(p.value.toDouble()))
			}
			canvas!!.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent; style = Paint.Style.STROKE; strokeWidth = 1.6f; strokeJoin = Paint.Join.ROUND })
			val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
			if (field.points.size <= 60) field.points.forEach { canvas!!.drawCircle(px(it.at), py(it.value.toDouble()), 2.2f, dot) }
			y = bottom + 14f
		}

		private fun ellipsize(text: String, max: Float, paint: Paint): String {
			if (paint.measureText(text) <= max) return text
			var cut = text.length
			while (cut > 1 && paint.measureText(text, 0, cut) + paint.measureText("…") > max) cut--
			return text.substring(0, cut) + "…"
		}
	}
}
