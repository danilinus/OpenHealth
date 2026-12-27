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
import com.example.openhealth.ui.common.localized
import com.example.openhealth.data.HealthRepository
import com.example.openhealth.domain.DoseActions
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.domain.ReferenceCatalog
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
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

/** Отчёт за период для врача: PDF с таблицами записей, приёмов и анализов, а по желанию — с итогами и графиками. */
class ReportPdf(private val context: Context) {
	/** Читает всё, что есть в профиле за дни [from]..[to] включительно: из этого выбирают содержимое отчёта. */
	suspend fun load(repository: HealthRepository, catalog: ReferenceCatalog?, from: LocalDate, to: LocalDate): ReportSource = withContext(Dispatchers.Default) {
		val zone = ZoneId.systemDefault()
		val fromMs = from.atStartOfDay(zone).toInstant().toEpochMilli()
		val toMs = to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
		val threshold = repository.observeNightThreshold().first()
		val planned = repository.plannedDoses(from, to)
		val events = repository.observeDoseEvents(fromMs, toMs).first()
		val schedules = repository.observeSchedules().first()
		val byId = schedules.associateBy { it.id }
		val marks = events.mapNotNull { e -> e.scheduleId?.let { s -> e.plannedAt?.let { (s to Instant.ofEpochMilli(it).atZone(zone).toLocalDateTime()) to e } } }.toMap()
		val manual = DoseActions.unscheduledTaken(events, schedules, zone).groupBy { it.medicationId }
		val now = LocalDateTime.now()
		fun moment(millis: Long) = Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime()
		val medications = repository.observeMedications().first().mapNotNull { med ->
			val own = planned.filter { it.medicationId == med.id }
			val extra = manual[med.id].orEmpty()
			val overview = PeriodOverview.medications(own, from, to, now, threshold).firstOrNull()
			val line = PeriodOverview.withManual(overview, med.id, from, to, extra.map { moment(it.takenAt) })
				?.let { MedicationLine(med.name, it.planned, it.taken, it.failed) } ?: return@mapNotNull null
			val doses = own.mapNotNull { d ->
				val event = marks[d.scheduleId to d.moment]
				val outcome = when (d.status) {
					DoseStatus.TAKEN -> DoseOutcome.TAKEN
					DoseStatus.SKIPPED -> DoseOutcome.SKIPPED
					// Приём ещё впереди — не в отчёт
					else -> if (d.moment.isAfter(now)) return@mapNotNull null else DoseOutcome.UNMARKED
				}
				val time = event?.takeIf { outcome == DoseOutcome.TAKEN }?.let { moment(it.takenAt).toLocalTime() } ?: d.moment.toLocalTime()
				val schedule = byId[d.scheduleId]
				ReportDose(d.moment.toLocalDate(), time, event?.dosage ?: schedule?.dosage, schedule?.dosageUnit ?: med.unit, outcome, event?.note.orEmpty())
			} + extra.map { e -> moment(e.takenAt).let { ReportDose(it.toLocalDate(), it.toLocalTime(), e.dosage, med.unit, DoseOutcome.MANUAL, e.note) } }
			ReportMedication(med, doses, line)
		}.sortedBy { it.medication.name.lowercase() }
		val records = repository.observeRecords(null, fromMs, toMs).first().filter { !it.deleted }.groupBy { it.typeId }
		val types = repository.observeRecordTypes(activeOnly = false).first().filter { !records[it.id].isNullOrEmpty() }.localized(context)
			.sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() })).map { it to records.getValue(it.id) }
		val panels = repository.observeLabPanels().first().filter { !it.deleted && it.date in from..to }.sortedBy { it.date }
		val panelIds = panels.map { it.id }.toSet()
		ReportSource(
			from, to, medications, types, panels,
			labValues = repository.observeLabValues().first().filter { it.panelId in panelIds },
			symptoms = repository.observeSymptoms(from, to).first(),
			references = repository.observeReferences().first(),
			catalog = catalog,
		)
	}

	/** Отчёт по выбранному в [options]. */
	suspend fun build(source: ReportSource, options: ReportOptions, labels: ReportLabels, profileName: String): ReportData = withContext(Dispatchers.Default) {
		val details = options.totals || options.charts
		ReportData(
			profileName = profileName.takeIf { options.name }.orEmpty(),
			from = source.from,
			to = source.to,
			medications = if (options.totals) source.medications.filter { it.medication.id in options.medications }.map { it.line } else emptyList(),
			measurements = if (!details) emptyList() else source.records.filter { it.first.id in options.types }.mapNotNull { (type, own) ->
				val fields = PeriodOverview.series(type, own).mapNotNull { ReportMath.stats(it) }
				if (fields.isEmpty()) null else MeasurementBlock(type.name, own.size, fields)
			},
			tables = ReportTables(labels).build(source, options),
			totals = options.totals,
			charts = options.charts,
			large = options.large,
			title = options.title,
			footer = options.footer,
		)
	}

	/** Рисует отчёт в файл PDF во внутреннем кэше и возвращает адрес для «Поделиться». */
	suspend fun write(data: ReportData): android.net.Uri = withContext(Dispatchers.IO) {
		val root = File(context.cacheDir, "reports")
		root.deleteRecursively()
		// Своя папка у каждого отчёта: по прежнему адресу просмотрщик показал бы старый файл из своего кэша
		val dir = File(root, System.currentTimeMillis().toString()).apply { mkdirs() }
		val file = File(dir, "openhealth-${data.to}.pdf")
		val document = PdfDocument()
		try {
			Writer(document, context, data.footer).draw(data)
			file.outputStream().use { document.writeTo(it) }
		} finally {
			document.close()
		}
		FileProvider.getUriForFile(context, "${context.packageName}.files", file)
	}

	/** Постраничное рисование: A4, свои отступы, перенос на новую страницу, когда блок не помещается. */
	private class Writer(private val document: PdfDocument, private val context: Context, private val footer: Boolean) {
		private val width = 595
		private val height = 842
		private val margin = 40f
		private val contentWidth = width - 2 * margin
		/** Нижняя граница содержимого: под колонтитул, если он есть, оставлено место. */
		private val bottom = height - margin - if (footer) 12f else 0f
		private var page: PdfDocument.Page? = null
		private var canvas: Canvas? = null
		private var y = 0f
		private var number = 0

		// Документ для печати: цвета заданы здесь, а не темой приложения
		private val ink = Color.rgb(32, 38, 36)
		private val muted = Color.rgb(100, 110, 106)
		private val accent = Color.rgb(14, 107, 79)
		private val line = Color.rgb(210, 218, 214)
		private val grid = Color.rgb(90, 98, 94)
		private val shade = Color.rgb(240, 244, 242)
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
			if (footer) canvas!!.drawText(context.getString(R.string.report_footer, number), margin, height - 20f, small)
			document.finishPage(current)
			page = null
		}

		/** Место под блок высотой [needed]: иначе новая страница. */
		private fun ensure(needed: Float) {
			if (page == null || y + needed > bottom) newPage()
		}

		private val dateFormat get() = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

		fun draw(data: ReportData) {
			newPage()
			if (data.title) {
				canvas!!.drawText(context.getString(R.string.report_title), margin, y + 22f, title)
				y += 34f
			}
			if (data.profileName.isNotBlank()) {
				canvas!!.drawText(data.profileName, margin, y + 12f, bodyBold)
				y += 16f
			}
			canvas!!.drawText(
				context.getString(R.string.report_period, dateFormat.format(data.from), dateFormat.format(data.to)),
				margin, y + 12f, body,
			)
			y += 30f

			if (data.medications.isNotEmpty()) {
				section(context.getString(R.string.report_medications))
				medicationRows(data.medications)
			}
			data.measurements.forEach { measurement(it, data.totals, data.charts) }
			val size = if (data.large) 14f else 10.5f
			data.tables.forEach { table(it, size) }
			if (data.medications.isEmpty() && data.measurements.isEmpty() && data.tables.isEmpty()) {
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

		private fun measurement(block: MeasurementBlock, totals: Boolean, charts: Boolean) {
			section(context.getString(R.string.report_measurement, block.name, block.records))
			if (totals) totals(block)
			y += 4f
			if (charts) for (field in block.fields.filter { it.points.size >= 2 }) chart(field)
			y += 10f
		}

		private fun totals(block: MeasurementBlock) {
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
		}

		/** Готовая к рисованию строка таблицы: тексты ячеек, перенесённые по ширине столбцов, и высота. */
		private inner class TableRow(val cells: List<StaticLayout>, val height: Float, val group: Boolean = false)

		/**
		 * Таблица с рамкой: название на всю ширину, шапка и строки. Столбцы — по содержимому, широкие тексты переносятся.
		 * Если всё помещается до конца страницы одной таблицей (при необходимости — с чуть меньшими отступами строк), она одна,
		 * с просторной шапкой. Не помещается — узкая таблица (дата, давление, пульс) идёт в несколько колонок, чтобы год
		 * записей не занял десять листов; на каждой колонке и странице шапка повторяется.
		 */
		private fun table(table: ReportTable, size: Float) {
			val pad = size * 0.55f
			var vertical = size * 0.32f
			val gap = 14f
			val text = TextPaint(body).apply { textSize = size }
			val strong = TextPaint(bodyBold).apply { textSize = size }
			val head = TextPaint(bodyBold).apply { textSize = size * 0.92f }
			val rows = table.rows.filter { !it.group }
			// Ширина столбца — по самой длинной ячейке; шапка переносится по словам, поэтому от неё — самое длинное слово
			fun natural(whole: Boolean) = table.columns.mapIndexed { c, title ->
				val word = if (whole) title.split('\n').maxOf { head.measureText(it) } else title.split(' ', '\n').maxOf { head.measureText(it) }
				maxOf(word, rows.maxOfOrNull { r -> r.cells.getOrNull(c)?.let { cell -> (if (cell.strong) strong else text).measureText(cell.text) } ?: 0f } ?: 0f, size * 2.6f) + 2 * pad + 1f
			}
			// Выравнивание — по ширине содержимого: столбец, широкий только из-за шапки, остаётся по центру
			val base = fit(natural(whole = false), contentWidth)
			var widths = base
			var total = widths.sum()
			var columns = ((contentWidth + gap) / (total + gap)).toInt().coerceIn(1, 3)

			fun layout(value: String, paint: TextPaint, width: Float, center: Boolean) =
				StaticLayout.Builder.obtain(value, 0, value.length, paint, (width - 2 * pad).toInt().coerceAtLeast(1))
					.setAlignment(if (center) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).build()
			// Первый столбец — слева, если это текст (показатель), остальные — по центру; длинные тексты читаются слева
			fun centered(c: Int) = base[c] < contentWidth * 0.32f && !(c == 0 && base[c] > contentWidth * 0.2f)
			fun row(cells: List<Pair<String, TextPaint>>): TableRow {
				val made = cells.mapIndexed { c, (value, paint) -> layout(value, paint, widths[c], centered(c)) }
				return TableRow(made, made.maxOf { it.height } + 2 * vertical)
			}
			fun wide(value: String, paint: TextPaint, group: Boolean) = layout(value, paint, total, center = !group).let { TableRow(listOf(it), it.height + 2 * vertical, group = true) }

			fun top() = listOfNotNull(table.title.takeIf { it.isNotBlank() }?.let { wide(it, strong, group = false) }, row(table.columns.map { it to head }))
			fun lines() = table.rows.map { r -> if (r.group) wide(r.cells.first().text, strong, group = true) else row(r.cells.map { it.text to if (it.strong) strong else text }) }
			fun List<TableRow>.sum() = sumOf { it.height.toDouble() }.toFloat()
			// Одной таблицей: шапка не переносится, если есть место; строки сжимаются, только когда без этого не войти
			fun single(): Boolean {
				val normal = Triple(widths, total, vertical)
				natural(whole = true).takeIf { it.sum() <= contentWidth }?.let { widths = it; total = it.sum() }
				for (part in listOf(0.32f, 0.26f, 0.2f, 0.14f)) {
					vertical = size * part
					if (y + top().sum() + lines().sum() <= bottom) return true
				}
				widths = normal.first
				total = normal.second
				vertical = normal.third
				return false
			}
			ensure(top().sum() + lines().take(2).sum() + 8f)
			var one = single()
			// Осталась нижняя треть листа, и таблица не входит в неё даже колонками — целиком на следующем листе читается лучше
			if (!one && y > margin) {
				val room = bottom - y
				if (room < (bottom - margin) / 3 && lines().sum() > columns * (room - top().sum())) {
					newPage()
					one = single()
				}
			}
			if (one) {
				columns = 1
			} else if (columns > 1) {
				// Колонками — тоже чуть плотнее, если тогда пара последних строк не уйдёт на новый лист
				val normal = vertical
				val fits = listOf(0.32f, 0.26f, 0.2f, 0.14f).any { part ->
					vertical = size * part
					val rows = lines()
					y + top().sum() + rows.sum() / columns + rows.maxOf { it.height } <= bottom
				}
				if (!fits) vertical = normal
			}
			val top = top()
			val topHeight = top.sum()
			val lines = lines()
			var next = 0
			while (next < lines.size) {
				if (y + topHeight + lines[next].height > bottom && y > margin) newPage()
				val start = y
				// Строк в колонке: сколько войдёт, а на последней странице — поровну, чтобы колонки кончались вместе
				val rest = lines.size - next
				// Остаток, который входит одной таблицей, не делится
				if (start + topHeight + lines.drop(next).sum() <= bottom) columns = 1
				val even = (rest + columns - 1) / columns
				var lowest = start
				for (column in 0 until columns) {
					if (next >= lines.size) break
					val left = margin + if (columns == 1) (contentWidth - total) / 2 else column * (total + gap)
					var at = start
					val placed = top.toMutableList()
					var used = topHeight
					var count = 0
					// Хотя бы одна строка — всегда, даже если она выше страницы; подзаголовок не остаётся последним
					while (next < lines.size && (count == 0 || (start + used + lines[next].height <= bottom && (columns == 1 || count < even)))) {
						val lone = lines[next].group && next + 1 < lines.size && start + used + lines[next].height + lines[next + 1].height > bottom
						val lastInColumn = lines[next].group && columns > 1 && count == even - 1 && next + 1 < lines.size
						if ((lone || lastInColumn) && count > 0) break
						placed += lines[next]
						used += lines[next].height
						next++
						count++
					}
					placed.forEachIndexed { i, r ->
						box(r, left, at, widths, total, pad, vertical, shaded = i < top.size || r.group)
						at += r.height
					}
					lowest = maxOf(lowest, at)
				}
				y = lowest
				if (next < lines.size) newPage()
			}
			y += 18f
		}

		/** Ширины столбцов в пределах [limit]: узкие остаются как есть, место отдают самые широкие. */
		private fun fit(natural: List<Float>, limit: Float): List<Float> {
			if (natural.sum() <= limit) return natural
			// Наибольшая ширина, при которой всё помещается
			var low = limit / natural.size
			var high = limit
			repeat(20) { val mid = (low + high) / 2; if (natural.sumOf { minOf(it, mid).toDouble() } <= limit) low = mid else high = mid }
			return natural.map { minOf(it, low) }
		}

		private fun box(row: TableRow, left: Float, top: Float, widths: List<Float>, total: Float, pad: Float, vertical: Float, shaded: Boolean) {
			val c = canvas!!
			if (shaded) c.drawRect(left, top, left + total, top + row.height, Paint().apply { color = shade })
			val frame = Paint().apply { color = grid; strokeWidth = 0.8f; style = Paint.Style.STROKE }
			var x = left
			row.cells.forEachIndexed { i, cell ->
				val width = if (row.group) total else widths[i]
				c.drawRect(x, top, x + width, top + row.height, frame)
				c.save()
				c.translate(x + pad, top + (row.height - cell.height) / 2)
				cell.draw(c)
				c.restore()
				x += width
			}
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
