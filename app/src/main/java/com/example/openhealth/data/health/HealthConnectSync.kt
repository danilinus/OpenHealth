package com.example.openhealth.data.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.BloodGlucoseRecord
import androidx.health.connect.client.records.BloodPressureRecord
import androidx.health.connect.client.records.BodyTemperatureRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.example.openhealth.App
import com.example.openhealth.data.HealthRepository
import com.example.openhealth.domain.BuiltinRecordType
import com.example.openhealth.domain.HEALTH_CONNECT_NOTE
import com.example.openhealth.domain.RecordEntry
import com.example.openhealth.domain.RecordType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlin.reflect.KClass

/** Состояние Health Connect на устройстве. */
enum class HealthConnectState { AVAILABLE, NEEDS_UPDATE, UNAVAILABLE }

/**
 * Связь профиля с Health Connect (`com.google.android.apps.healthdata`): вес с умных весов, давление, пульс покоя,
 * температура, сахар, сатурация, шаги и сон попадают в записи профиля. Включается для каждого профиля отдельно и только
 * на этом устройстве (разрешение выдаётся устройству, а не профилю). Импорт идемпотентен: у записи из Health Connect
 * постоянный id, поэтому повторное чтение ничего не дублирует, а правка или удаление записи пользователем не отменяется.
 * Шаги — одна запись на день, она обновляется, пока день идёт.
 */
class HealthConnectSync(private val app: App) {
	private val prefs = app.getSharedPreferences("health_connect", Context.MODE_PRIVATE)
	private val mutex = Mutex()
	private val zone: ZoneId get() = ZoneId.systemDefault()

	/** Разрешения на чтение, которые просит приложение. */
	val permissions: Set<String> = listOf<KClass<out Record>>(
		WeightRecord::class, BloodPressureRecord::class, RestingHeartRateRecord::class, BodyTemperatureRecord::class,
		BloodGlucoseRecord::class, OxygenSaturationRecord::class, StepsRecord::class, SleepSessionRecord::class,
	).map { HealthPermission.getReadPermission(it) }.toSet()

	/** Разрешение читать данные, когда приложение закрыто: без него данные подтягиваются только при открытии. */
	val backgroundPermission: String = HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND

	/** Чтение данных старше 30 дней до выдачи доступа; без него Health Connect отдаёт только недавнее. */
	val historyPermission: String = HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY

	suspend fun historyGranted(): Boolean {
		if (state() != HealthConnectState.AVAILABLE) return false
		return historyPermission in HealthConnectClient.getOrCreate(app).permissionController.getGrantedPermissions()
	}

	/** Помечает удалёнными все записи профиля, пришедшие из Health Connect; возвращает их число. Свои записи не трогает. */
	suspend fun removeImported(profileId: String): Int {
		val repo = app.registry.repository(profileId)
		val imported = repo.observeRecords().first().filter { it.fromHealthConnect && !it.deleted }
		imported.forEach { repo.deleteRecord(it.id) }
		if (imported.isNotEmpty()) app.reminders.rescheduleAll()
		return imported.size
	}

	fun state(): HealthConnectState = when (HealthConnectClient.getSdkStatus(app)) {
		HealthConnectClient.SDK_AVAILABLE -> HealthConnectState.AVAILABLE
		HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthConnectState.NEEDS_UPDATE
		else -> HealthConnectState.UNAVAILABLE
	}

	/** Включено ли чтение для профиля [profileId] на этом устройстве. */
	fun enabled(profileId: String): Boolean = prefs.getBoolean("on|$profileId", false)

	fun setEnabled(profileId: String, on: Boolean) {
		prefs.edit().putBoolean("on|$profileId", on).apply()
		if (!on) {
			// При следующем включении всё читается заново, как в первый раз
			val editor = prefs.edit().remove("last|$profileId")
			prefs.all.keys.filter { it.startsWith("read2|$profileId|") }.forEach { editor.remove(it) }
			editor.apply()
		}
	}

	/** Момент последней успешной сверки (epoch millis); 0 — сверки ещё не было. */
	/** Сколько записей каждого вида отдал Health Connect при последней сверке: «Вес — 0», «Шаги — 3». Видно, что он вообще отдаёт. */
	fun lastReport(profileId: String): String = prefs.getString("report|$profileId", null).orEmpty()

	fun lastSync(profileId: String): Long = prefs.getLong("last|$profileId", 0L)

	/** Все ли разрешения выданы. */
	suspend fun permissionsGranted(): Boolean {
		if (state() != HealthConnectState.AVAILABLE) return false
		return HealthConnectClient.getOrCreate(app).permissionController.getGrantedPermissions().containsAll(permissions)
	}

	/** Выдано ли разрешение на фоновое чтение. */
	suspend fun backgroundGranted(): Boolean {
		if (state() != HealthConnectState.AVAILABLE) return false
		return backgroundPermission in HealthConnectClient.getOrCreate(app).permissionController.getGrantedPermissions()
	}

	/**
	 * Фоновая сверка всех включённых профилей: вызывается страховочным будильником напоминаний раз в несколько часов. Идёт
	 * только если выдано разрешение на фоновое чтение; новое измерение закрывает плановое и гасит его уведомление.
	 */
	suspend fun syncAllInBackground() {
		if (!backgroundGranted()) return
		for (profile in app.registry.profiles.first()) {
			if (!enabled(profile.id)) continue
			try {
				sync(profile.id)
			} catch (e: Exception) {
				android.util.Log.w("HealthConnect", "Фоновая сверка не удалась", e)
			}
		}
	}

	/** Сверка включённого профиля: при открытии экрана. Возвращает число новых и обновлённых записей. */
	suspend fun syncIfEnabled(profileId: String): Int = if (enabled(profileId)) sync(profileId) else 0

	/** Читает данные Health Connect с прошлой сверки (первый раз — за 30 дней) и вносит их в записи профиля. */
	suspend fun sync(profileId: String): Int = mutex.withLock {
		if (state() != HealthConnectState.AVAILABLE) return 0
		val client = HealthConnectClient.getOrCreate(app)
		val granted = client.permissionController.getGrantedPermissions()
		val now = Instant.now()
		val last = lastSync(profileId)
		// С запасом в двое суток: запись могла прийти в Health Connect позже, чем была сделана
		val recent = if (last == 0L) now.minus(Duration.ofDays(30)) else Instant.ofEpochMilli(last).minus(Duration.ofDays(2))
		val repo = app.registry.repository(profileId)
		val importer = Importer(repo, repo.observeRecordTypes(activeOnly = false).first())
		val report = mutableListOf<String>()
		for (reader in readers) {
			if (reader.permission !in granted) continue
			try {
				// Вид, который ещё ни разу не читался (разрешение выдали позже первой сверки), подтягивается за 90 дней
				val key = "read2|$profileId|${reader.permission}"
				val since = if (prefs.contains(key)) recent else now.minus(Duration.ofDays(ALL_TIME_DAYS))
				reader.run(client, importer, since, now)
				prefs.edit().putBoolean(key, true).apply()
				val total = importer.seen
				android.util.Log.i("HealthConnect", "${reader.permission.substringAfterLast('.')}: ${importer.drainStats()}")
				report += "${LABELS[reader.permission.substringAfterLast('.')] ?: reader.permission} — $total"
				importer.seen = 0
			} catch (e: Exception) {
				android.util.Log.w("HealthConnect", "Не прочитано: ${reader.permission}", e)
			}
		}
		prefs.edit().putLong("last|$profileId", now.toEpochMilli()).putString("report|$profileId", report.joinToString("; ")).apply()
		// Внесённое измерение закрывает плановое: уведомление о нём больше не нужно
		if (importer.changed > 0) app.reminders.rescheduleAll()
		importer.changed
	}

	private class Reader(val permission: String, val run: suspend (HealthConnectClient, Importer, Instant, Instant) -> Unit)

	private val readers: List<Reader> = listOf(
		Reader(HealthPermission.getReadPermission(WeightRecord::class)) { client, imp, from, to ->
			readAll<WeightRecord>(client, from, to) { r ->
				imp.put(BuiltinRecordType.WEIGHT, "weight|${r.metadata.id}", r.time, mapOf("weight" to dec(r.weight.inKilograms, 1)))
			}
		},
		Reader(HealthPermission.getReadPermission(BloodPressureRecord::class)) { client, imp, from, to ->
			readAll<BloodPressureRecord>(client, from, to) { r ->
				imp.put(
					BuiltinRecordType.BLOOD_PRESSURE, "bp|${r.metadata.id}", r.time,
					mapOf("systolic" to dec(r.systolic.inMillimetersOfMercury, 0), "diastolic" to dec(r.diastolic.inMillimetersOfMercury, 0)),
				)
			}
		},
		Reader(HealthPermission.getReadPermission(RestingHeartRateRecord::class)) { client, imp, from, to ->
			readAll<RestingHeartRateRecord>(client, from, to) { r ->
				imp.put(BuiltinRecordType.PULSE, "pulse|${r.metadata.id}", r.time, mapOf("pulse" to r.beatsPerMinute.toString()))
			}
		},
		Reader(HealthPermission.getReadPermission(BodyTemperatureRecord::class)) { client, imp, from, to ->
			readAll<BodyTemperatureRecord>(client, from, to) { r ->
				imp.put(BuiltinRecordType.TEMPERATURE, "temp|${r.metadata.id}", r.time, mapOf("temperature" to dec(r.temperature.inCelsius, 1)))
			}
		},
		Reader(HealthPermission.getReadPermission(BloodGlucoseRecord::class)) { client, imp, from, to ->
			readAll<BloodGlucoseRecord>(client, from, to) { r ->
				imp.put(BuiltinRecordType.GLUCOSE, "glucose|${r.metadata.id}", r.time, mapOf("glucose" to dec(r.level.inMillimolesPerLiter, 1)))
			}
		},
		Reader(HealthPermission.getReadPermission(OxygenSaturationRecord::class)) { client, imp, from, to ->
			readAll<OxygenSaturationRecord>(client, from, to) { r ->
				imp.put(BuiltinRecordType.SATURATION, "spo2|${r.metadata.id}", r.time, mapOf("saturation" to dec(r.percentage.value, 0)))
			}
		},
		Reader(HealthPermission.getReadPermission(SleepSessionRecord::class)) { client, imp, from, to ->
			// Mi Fitness и подобные пишут один и тот же сон несколькими вложенными отрезками: берём объединение, а не сумму
			val sessions = mutableListOf<Pair<Instant, Instant>>()
			readAll<SleepSessionRecord>(client, from, to) { r -> sessions += r.startTime to r.endTime }
			val merged = mergeIntervals(sessions)
			merged.forEach { (start, end) ->
				val minutes = Duration.between(start, end).toMinutes()
				if (minutes > 0) imp.put(BuiltinRecordType.SLEEP, "sleep|${start.toEpochMilli()}", end, mapOf("sleepMin" to minutes.toString()), update = true)
			}
			imp.retireOverlappingSleep(merged, from)
		},
		Reader(HealthPermission.getReadPermission(StepsRecord::class)) { client, imp, from, to ->
			// Шаги — сумма за каждый день: записей-приращений в Health Connect сотни
			var day = maxOf(from, to.minus(Duration.ofDays(365))).atZone(zone).toLocalDate() // за день отдельный запрос: дальше года шаги не берём
			val today = to.atZone(zone).toLocalDate()
			while (!day.isAfter(today)) {
				val start = day.atStartOfDay(zone).toInstant()
				val end = day.plusDays(1).atStartOfDay(zone).toInstant()
				val total = client.aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL), TimeRangeFilter.between(start, minOf(end, to))))[StepsRecord.COUNT_TOTAL]
				if (total != null && total > 0) {
					// Запись дня ставится на конец дня (или на сейчас) и обновляется, пока шаги прибавляются
					imp.put(BuiltinRecordType.STEPS, "steps|$day", minOf(end.minusSeconds(60), to), mapOf("steps" to total.toString()), update = true)
				}
				day = day.plusDays(1)
			}
		},
	)

	private suspend inline fun <reified T : Record> readAll(client: HealthConnectClient, from: Instant, to: Instant, each: (T) -> Unit) {
		var token: String? = null
		do {
			val response = client.readRecords(ReadRecordsRequest(T::class, TimeRangeFilter.between(from, to), pageSize = 1000, pageToken = token))
			response.records.forEach(each)
			token = response.pageToken
		} while (token != null)
	}

	private fun dec(value: Double, scale: Int): String =
		BigDecimal(value).setScale(scale, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

	/** Вносит записи: создаёт вид, если его ещё не было, и не трогает то, что пользователь удалил или правил. */
	private class Importer(private val repo: HealthRepository, types: List<RecordType>) {
		private val types = types.filter { !it.deleted }.toMutableList()
		var changed = 0
		/** Записей, прочитанных из Health Connect текущим чтением (до отбора). */
		var seen = 0
		private val stats = linkedMapOf<String, Int>()

		private fun count(reason: String) { stats[reason] = (stats[reason] ?: 0) + 1 }

		/** Сводка причин по последнему чтению (только числа, без значений) — для диагностики. */
		fun drainStats(): String = stats.toString().also { stats.clear() }

		suspend fun put(key: BuiltinRecordType, sourceId: String, at: Instant, values: Map<String, String>, update: Boolean = false) {
			seen++
			val type = typeFor(key) ?: return count("нет вида")
			// Значения вне границ поля (сбой датчика) не вносим: иначе запись не прошла бы собственную проверку
			for (field in type.fields) {
				val v = values[field.key]?.toBigDecimalOrNull() ?: continue
				if ((field.min != null && v < field.min) || (field.max != null && v > field.max)) return count("вне границ")
			}
			val id = idOf(sourceId)
			val existing = repo.findRecord(id)
			val now = System.currentTimeMillis()
			when {
				existing == null -> repo.saveRecord(RecordEntry(id, type.id, at.toEpochMilli(), values, HEALTH_CONNECT_NOTE, now, now))
				existing.deleted || !update || existing.values == values -> return count(if (existing.deleted) "удалено" else "уже есть")
				else -> repo.saveRecord(existing.copy(values = values, recordedAt = at.toEpochMilli(), updatedAt = now))
			}
			changed++
			count("внесено")
		}

		/**
		 * Убирает записи сна из Health Connect, оказавшиеся внутри объединённых отрезков [merged] под другим ключом: остатки
		 * прежних вложенных отрезков и отрезков до расширения. Записи пользователя не трогает.
		 */
		suspend fun retireOverlappingSleep(merged: List<Pair<Instant, Instant>>, from: Instant) {
			val type = typeFor(BuiltinRecordType.SLEEP) ?: return
			val keep = merged.map { (start, _) -> idOf("sleep|${start.toEpochMilli()}") }.toSet()
			val since = from.minus(Duration.ofDays(1)).toEpochMilli()
			repo.observeRecords(type.id, since, Long.MAX_VALUE).first()
				.filter { it.fromHealthConnect && !it.deleted && it.id !in keep }
				.forEach { record ->
					val minutes = record.values["sleepMin"]?.toLongOrNull() ?: return@forEach
					val end = Instant.ofEpochMilli(record.recordedAt)
					val start = end.minus(Duration.ofMinutes(minutes))
					if (merged.any { (s, e) -> start < e && end > s }) {
						repo.deleteRecord(record.id)
						changed++
					}
				}
		}

		private fun idOf(sourceId: String): String = UUID.nameUUIDFromBytes("hc|$sourceId".toByteArray()).toString()

		/** Вид записи: уже есть — берём; нет совсем — создаём из шаблона; выключенный пользователем не включаем. */
		private suspend fun typeFor(key: BuiltinRecordType): RecordType? {
			val existing = types.firstOrNull { it.builtinKey == key }
			if (existing != null) return existing.takeIf { it.active }
			return repo.activateTemplate(key).also { types += it }
		}
	}

	private companion object {
		/** Первое чтение вида: «за всё время» — десять лет; сколько отдаст Health Connect, решает разрешение на историю. */
		const val ALL_TIME_DAYS = 3650L

		val LABELS = mapOf(
			"READ_WEIGHT" to "Вес", "READ_BLOOD_PRESSURE" to "Давление", "READ_RESTING_HEART_RATE" to "Пульс покоя",
			"READ_BODY_TEMPERATURE" to "Температура", "READ_BLOOD_GLUCOSE" to "Сахар", "READ_OXYGEN_SATURATION" to "Сатурация",
			"READ_SLEEP" to "Сон", "READ_STEPS" to "Шаги",
		)
	}
}

/** Объединение пересекающихся и соприкасающихся отрезков времени: вложенные и повторные отрезки сливаются, раздельные остаются отдельными. */
internal fun mergeIntervals(intervals: List<Pair<Instant, Instant>>): List<Pair<Instant, Instant>> {
	val result = mutableListOf<Pair<Instant, Instant>>()
	for ((start, end) in intervals.filter { it.second.isAfter(it.first) }.sortedBy { it.first }) {
		val last = result.lastOrNull()
		if (last != null && !start.isAfter(last.second)) result[result.lastIndex] = last.first to maxOf(last.second, end)
		else result += start to end
	}
	return result
}
