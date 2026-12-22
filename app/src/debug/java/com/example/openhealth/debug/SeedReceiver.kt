package com.example.openhealth.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.openhealth.app
import com.example.openhealth.domain.BuiltinRecordType
import com.example.openhealth.domain.DoseKey
import com.example.openhealth.domain.LabFile
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.PeriodType
import com.example.openhealth.domain.Schedule
import com.example.openhealth.domain.ScheduleCalculator
import com.example.openhealth.domain.LabPanel
import com.example.openhealth.domain.LabValue
import com.example.openhealth.domain.RecordEntry
import com.example.openhealth.domain.Sex
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Только для debug-сборки: загружает выдуманные тестовые данные из JSON одной командой, без ручного ввода в интерфейсе.
 * Файл кладётся во внешнюю папку приложения (`adb push`, без `run-as`), профиль — только с именем «[test] …»:
 * реальные профили этот приёмник не трогает. Формат и команды — в docs/TESTING.md.
 */
class SeedReceiver : BroadcastReceiver() {
	override fun onReceive(context: Context, intent: Intent) {
		val pending = goAsync()
		val file = intent.getStringExtra("file") ?: "seed.json"
		CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
			try {
				val dir = context.getExternalFilesDir(null) ?: error("Нет внешней папки приложения")
				val result = seed(context, File(dir, file))
				Log.i(TAG, result)
				pending.resultData = result
			} catch (e: Exception) {
				Log.e(TAG, "Ошибка загрузки", e)
				pending.resultData = "Ошибка: ${e.message}"
			} finally {
				pending.finish()
			}
		}
	}

	private suspend fun seed(context: Context, source: File): String {
		val seed = json.decodeFromString(Seed.serializer(), source.readText())
		require(seed.profile.startsWith("[test]")) { "Имя профиля должно начинаться с «[test]»" }
		val app = context.app
		val registry = app.registry
		val existing = registry.profiles.first().filter { it.name == seed.profile }
		if (seed.replace) existing.forEach { registry.delete(it.id) }
		val id = existing.firstOrNull()?.takeIf { !seed.replace }?.id ?: registry.create(seed.profile)
		seed.sex?.let { s -> registry.setSex(id, Sex.valueOf(s)) }
		val repo = registry.repository(id)
		val zone = ZoneId.systemDefault()
		val now = System.currentTimeMillis()

		val types = HashMap<String, String>()
		for (r in seed.records) {
			val typeId = types.getOrPut(r.type) { repo.activateTemplate(BuiltinRecordType.valueOf(r.type)).id }
			val at = LocalDateTime.parse(r.at).atZone(zone).toInstant().toEpochMilli()
			repo.saveRecord(RecordEntry(UUID.randomUUID().toString(), typeId, at, r.values, r.note, now, now))
		}
		// Нормы профиля с настораживающими зонами — чтобы проверить зоны на графиках
		if (seed.references.isNotEmpty()) {
			var book = repo.observeReferences().first()
			for (r in seed.references) {
				fun range(pair: List<String?>) = com.example.openhealth.domain.ReferenceRange(pair.getOrNull(0)?.let(::BigDecimal), pair.getOrNull(1)?.let(::BigDecimal))
				val zones = com.example.openhealth.domain.ReferenceZones(range(listOf(r.min, r.max)), r.outer.map(::range))
				book = com.example.openhealth.domain.ReferenceRules.withLab(book, r.name, com.example.openhealth.domain.LabReference(r.name, r.unit, zones, custom = true))
			}
			repo.saveReferences(book)
		}
		// Препараты с графиком: прошлые приёмы отмечены принятыми, кроме дней из skipped и unmarked
		for (m in seed.medications) {
			val medication = Medication(UUID.randomUUID().toString(), m.name, strength = m.strength, stockAmount = m.stock?.let(::BigDecimal), createdAt = now, updatedAt = now)
			repo.saveMedication(medication)
			val schedule = Schedule(
				UUID.randomUUID().toString(), medication.id, BigDecimal(m.dosage), times = m.times.map(LocalTime::parse),
				periodType = if (m.take != null) PeriodType.CYCLE else PeriodType.DAILY, takeDays = m.take, pauseDays = m.pause,
				startDate = LocalDate.parse(m.start), endDate = m.end?.let(LocalDate::parse), remindersEnabled = false, createdAt = now, updatedAt = now,
			)
			repo.saveSchedule(schedule)
			for (moment in ScheduleCalculator.plannedMoments(schedule, schedule.startDate, LocalDate.now()).filter { it.isBefore(LocalDateTime.now()) }) {
				val day = moment.toLocalDate().toString()
				if (day in m.unmarked) continue
				val at = moment.atZone(zone).toInstant().toEpochMilli()
				val key = DoseKey(schedule.id, medication.id, at)
				if (day in m.skipped) repo.markSkipped(key) else repo.markTaken(key, at, schedule.dosage, "")
			}
		}
		var values = 0
		var files = 0
		for (p in seed.labs) {
			val panel = LabPanel(UUID.randomUUID().toString(), LocalDate.parse(p.date), p.name, p.laboratory, p.note, now, now)
			repo.saveLabPanel(panel)
			for (v in p.values) {
				repo.saveLabValue(
					LabValue(
						UUID.randomUUID().toString(), panel.id, v.name, BigDecimal(v.value), v.unit,
						v.min?.let(::BigDecimal), v.max?.let(::BigDecimal), now, now,
					),
				)
				values++
			}
			for (name in p.files) {
				val from = File(source.parentFile, name)
				val fileId = UUID.randomUUID().toString()
				val target = File(File(context.filesDir, "labfiles").apply { mkdirs() }, "$fileId.${from.extension.ifBlank { "bin" }}")
				from.copyTo(target)
				val mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(from.extension.lowercase()) ?: "application/octet-stream"
				repo.saveLabFile(LabFile(fileId, panel.id, from.name, mime, target.absolutePath, target.length(), now, now))
				files++
			}
		}
		return "Профиль «${seed.profile}» ($id): записей ${seed.records.size}, наборов ${seed.labs.size}, значений $values, файлов $files"
	}

	@Serializable
	private data class Seed(
		val profile: String,
		/** Удалить профиль с таким именем и создать заново (иначе данные добавляются в существующий). */
		val replace: Boolean = true,
		val sex: String? = null,
		val records: List<SeedRecord> = emptyList(),
		val labs: List<SeedPanel> = emptyList(),
		val references: List<SeedReference> = emptyList(),
		val medications: List<SeedMedication> = emptyList(),
	)

	/** Препарат с одним графиком: каждый день или курс [take] через [pause]; дни [skipped] пропущены, [unmarked] — без отметки. */
	@Serializable
	private data class SeedMedication(
		val name: String, val strength: String = "", val stock: String? = null, val dosage: String = "1", val times: List<String>,
		val start: String, val end: String? = null, val take: Int? = null, val pause: Int? = null,
		val skipped: List<String> = emptyList(), val unmarked: List<String> = emptyList(),
	)

	/** Норма профиля: [min]–[max] и настораживающие зоны изнутри наружу, каждая — пара границ (null — как у зоны внутри). */
	@Serializable
	private data class SeedReference(val name: String, val unit: String = "", val min: String? = null, val max: String? = null, val outer: List<List<String?>> = emptyList())

	/** Запись: [type] — [BuiltinRecordType], [at] — локальное время `2026-12-01T08:30`, [values] — ключ поля → значение. */
	@Serializable
	private data class SeedRecord(val type: String, val at: String, val values: Map<String, String>, val note: String = "")

	@Serializable
	private data class SeedPanel(
		val date: String,
		val name: String = "",
		val laboratory: String = "",
		val note: String = "",
		val values: List<SeedValue> = emptyList(),
		/** Файлы рядом с JSON во внешней папке приложения: копируются в набор. */
		val files: List<String> = emptyList(),
	)

	@Serializable
	private data class SeedValue(val name: String, val value: String, val unit: String = "", val min: String? = null, val max: String? = null)

	private companion object {
		const val TAG = "OpenHealthSeed"
		val json = Json { ignoreUnknownKeys = true }
	}
}
