package com.example.openhealth.data.health

import com.example.openhealth.R
import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BasalMetabolicRateRecord
import androidx.health.connect.client.records.BloodGlucoseRecord
import androidx.health.connect.client.records.BloodPressureRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.BodyTemperatureRecord
import androidx.health.connect.client.records.BodyWaterMassRecord
import androidx.health.connect.client.records.BoneMassRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.LeanBodyMassRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RespiratoryRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.Vo2MaxRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.example.openhealth.App
import com.example.openhealth.data.backup.HealthLink
import com.example.openhealth.data.HealthRepository
import com.example.openhealth.domain.BuiltinRecordType
import com.example.openhealth.domain.HEALTH_CONNECT_NOTE
import com.example.openhealth.domain.RecordEntry
import com.example.openhealth.domain.RecordType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
	private val exporter = HealthConnectExporter(app, prefs)
	private val zone: ZoneId get() = ZoneId.systemDefault()

	/** Разрешения на чтение, которые просит приложение. */
	val permissions: Set<String> = listOf<KClass<out Record>>(
		WeightRecord::class, BloodPressureRecord::class, RestingHeartRateRecord::class, BodyTemperatureRecord::class,
		BloodGlucoseRecord::class, OxygenSaturationRecord::class, StepsRecord::class, SleepSessionRecord::class,
		BodyFatRecord::class, BoneMassRecord::class, LeanBodyMassRecord::class, BodyWaterMassRecord::class, BasalMetabolicRateRecord::class,
		HeightRecord::class, RespiratoryRateRecord::class, Vo2MaxRecord::class, ActiveCaloriesBurnedRecord::class, DistanceRecord::class,
	).map { HealthPermission.getReadPermission(it) }.toSet()

	/** Разрешение читать данные, когда приложение закрыто: без него данные подтягиваются только при открытии. */
	val backgroundPermission: String = HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND

	/** Чтение данных старше 30 дней до выдачи доступа; без него Health Connect отдаёт только недавнее. */
	val historyPermission: String = HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY

	suspend fun historyGranted(): Boolean {
		if (state() != HealthConnectState.AVAILABLE) return false
		return historyPermission in HealthConnectClient.getOrCreate(app).permissionController.getGrantedPermissions()
	}

	/** Виды, которые можно отправлять в Health Connect, и разрешения на запись для них. */
	val exportKinds: List<BuiltinRecordType> get() = exporter.kinds
	val writePermissions: Set<String> get() = exporter.permissions

	suspend fun writeGranted(): Boolean {
		if (state() != HealthConnectState.AVAILABLE) return false
		return HealthConnectClient.getOrCreate(app).permissionController.getGrantedPermissions().containsAll(exporter.permissions)
	}

	/** Отправляется ли вид [kind] профиля [profileId] в Health Connect; по умолчанию ничего. */
	fun exportEnabled(profileId: String, kind: BuiltinRecordType): Boolean = exporter.enabled(profileId, kind)

	fun setExportEnabled(profileId: String, kind: BuiltinRecordType, on: Boolean) = exporter.setEnabled(profileId, kind, on)

	/** Сколько записей каждого вида внёс сам пользователь (без пришедших из Health Connect): их можно отправить. */
	suspend fun ownCounts(profileId: String): Map<BuiltinRecordType, Int> {
		val repo = app.registry.repository(profileId)
		val byType = repo.observeRecordTypes(activeOnly = false).first().associateBy { it.id }
		return repo.observeRecords().first()
			.filter { !it.fromHealthConnect && !it.deleted }
			.mapNotNull { byType[it.typeId]?.builtinKey }
			.groupingBy { it }.eachCount()
	}

	/** Отправляет в Health Connect включённые виды профиля, если связь включена и выдан доступ на запись. */
	suspend fun exportIfEnabled(profileId: String): Int =
		if (enabled(profileId) && exportKinds.any { exporter.enabled(profileId, it) }) mutex.withLock { exporter.export(profileId) } else 0

	/** Виды данных, которые можно брать из Health Connect, в порядке показа. */
	val kinds: List<BuiltinRecordType> get() = readers.map { it.kind }

	/**
	 * Виды, которые берутся из Health Connect для профиля: по умолчанию ни один, их включает пользователь. Профиль, подключённый
	 * раньше, когда брались все виды кроме отключённых, сохраняет прежний набор.
	 */
	private fun importSet(profileId: String): Set<String> =
		prefs.getStringSet("imp|$profileId", null)
			?: if (enabled(profileId)) kinds.map { it.name }.toSet() - prefs.getStringSet("skip|$profileId", emptySet()).orEmpty() else emptySet()

	fun importEnabled(profileId: String, kind: BuiltinRecordType): Boolean = kind.name in importSet(profileId)

	fun setImportEnabled(profileId: String, kind: BuiltinRecordType, on: Boolean) {
		val next = if (on) importSet(profileId) + kind.name else importSet(profileId) - kind.name
		prefs.edit().putStringSet("imp|$profileId", next).apply()
	}

	/**
	 * Удаляет из профиля записи вида [kind], пришедшие из Health Connect, и выключает загрузку этого вида. Включённый снова,
	 * вид читается с нуля, а удалённые записи возвращаются; возвращает число удалённых.
	 */
	suspend fun removeImported(profileId: String, kind: BuiltinRecordType): Int = mutex.withLock {
		val repo = app.registry.repository(profileId)
		val type = repo.observeRecordTypes(activeOnly = false).first().firstOrNull { it.builtinKey == kind && !it.deleted }
		val imported = type?.let { repo.observeRecords(it.id).first().filter { record -> record.fromHealthConnect && !record.deleted } }.orEmpty()
		imported.forEach { repo.deleteRecord(it.id) }
		setImportEnabled(profileId, kind, false)
		val permission = readers.first { it.kind == kind }.permission
		val editor = prefs.edit()
		prefs.all.keys.filter { it.startsWith("read3|$profileId|$permission|") }.forEach { editor.remove(it) }
		editor.putStringSet("revive|$profileId", prefs.getStringSet("revive|$profileId", emptySet()).orEmpty() + kind.name).apply()
		if (imported.isNotEmpty()) app.reminders.rescheduleAll()
		imported.size
	}

	/** Сколько записей каждого вида уже пришло из Health Connect (без удалённых). */
	suspend fun importedCounts(profileId: String): Map<BuiltinRecordType, Int> {
		val repo = app.registry.repository(profileId)
		val byType = repo.observeRecordTypes(activeOnly = false).first().associateBy { it.id }
		return repo.observeRecords().first()
			.filter { it.fromHealthConnect && !it.deleted }
			.mapNotNull { byType[it.typeId]?.builtinKey }
			.groupingBy { it }.eachCount()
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
			prefs.all.keys.filter { it.startsWith("read3|$profileId|") }.forEach { editor.remove(it) }
			editor.apply()
		}
	}

	/** Момент последней успешной сверки (epoch millis); 0 — сверки ещё не было. */
	/** Сколько записей каждого вида отдал Health Connect при последней сверке: «Вес — 0», «Шаги — 3». Видно, что он вообще отдаёт. */
	fun lastReport(profileId: String): String = prefs.getString("report|$profileId", null).orEmpty()

	fun lastSync(profileId: String): Long = prefs.getLong("last|$profileId", 0L)

	/** Настройка связи профиля для резервной копии; `null` — связь не настраивали. */
	fun exportSettings(profileId: String): HealthLink? {
		val link = HealthLink(enabled(profileId), importSet(profileId), exporter.enabledKinds(profileId).map { it.name }.toSet())
		return link.takeIf { it.enabled || it.import.isNotEmpty() || it.export.isNotEmpty() }
	}

	/** Возвращает настройку связи из копии. Доступ к данным система выдаёт заново: без него сверка просто ничего не читает. */
	fun restoreSettings(profileId: String, link: HealthLink) {
		kinds.forEach { setImportEnabled(profileId, it, it.name in link.import) }
		exporter.kinds.forEach { if (exporter.enabled(profileId, it) != it.name in link.export) exporter.setEnabled(profileId, it, it.name in link.export) }
		if (enabled(profileId) != link.enabled) setEnabled(profileId, link.enabled)
	}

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

	/** Приходит ли вид [kind] профиля из Health Connect в фоне: сверка включена, вид загружается, фоновое чтение разрешено. */
	suspend fun importsInBackground(profileId: String, kind: BuiltinRecordType?): Boolean =
		kind != null && enabled(profileId) && importEnabled(profileId, kind) && readers.any { it.kind == kind } &&
			runCatching { backgroundGranted() }.getOrDefault(false)

	/**
	 * Сверка профиля ради уведомления об измерении [kind]: если весы или часы уже записали измерение, напоминание не нужно.
	 * Только когда этот вид приходит в фоне; ограничена по времени, чтобы приёмник будильника успел закончить.
	 */
	suspend fun syncForReminder(profileId: String, kind: BuiltinRecordType) {
		if (!importsInBackground(profileId, kind)) return
		try {
			kotlinx.coroutines.withTimeoutOrNull(REMINDER_SYNC_TIMEOUT_MILLIS) { sync(profileId) }
		} catch (e: Exception) {
			android.util.Log.w("HealthConnect", "Сверка для напоминания не удалась", e)
		}
	}

	/** Сверка включённого профиля: при открытии экрана. Возвращает число новых и обновлённых записей. */
	suspend fun syncIfEnabled(profileId: String): Int = if (enabled(profileId)) sync(profileId) else 0

	/** Читает данные Health Connect с прошлой сверки (первый раз — за 30 дней) и вносит их в записи профиля. */
	suspend fun sync(profileId: String): Int = mutex.withLock {
		if (!enabled(profileId) || state() != HealthConnectState.AVAILABLE) return 0
		val client = HealthConnectClient.getOrCreate(app)
		val granted = client.permissionController.getGrantedPermissions()
		val now = Instant.now()
		val last = lastSync(profileId)
		// С запасом в двое суток: запись могла прийти в Health Connect позже, чем была сделана
		val recent = if (last == 0L) now.minus(Duration.ofDays(30)) else Instant.ofEpochMilli(last).minus(Duration.ofDays(2))
		val historyOk = historyPermission in granted
		val repo = app.registry.repository(profileId)
		val importer = Importer(repo, repo.observeRecordTypes(activeOnly = false).first())
		val report = mutableListOf<String>()
		for (reader in readers) {
			if (reader.permission !in granted || !importEnabled(profileId, reader.kind)) continue
			try {
				// Вид, который ещё ни разу не читался, подтягивается за всё время. Ключ зависит от разрешения на историю: выдали его
				// позже — читаем заново, иначе данные старше 30 дней до первой выдачи доступа так и не появились бы
				// Вид, чьи записи удалял сам пользователь, при повторном включении возвращает их все
				val revive = prefs.getStringSet("revive|$profileId", emptySet()).orEmpty()
				importer.revive = reader.kind.name in revive
				val key = "read3|$profileId|${reader.permission}|${if (historyOk) "h" else "n"}"
				val since = if (prefs.contains(key)) recent else now.minus(Duration.ofDays(ALL_TIME_DAYS))
				android.util.Log.i("HealthConnect", "${reader.permission.substringAfterLast('.')}: глубина ${Duration.between(since, now).toDays()} дн., история $historyOk")
				reader.run(client, importer, since, now)
				prefs.edit().putBoolean(key, true).putStringSet("revive|$profileId", revive - reader.kind.name).apply()
				val total = importer.seen
				android.util.Log.i("HealthConnect", "${reader.permission.substringAfterLast('.')}: ${importer.drainStats()}")
				report += "${LABELS[reader.permission.substringAfterLast('.')]?.let(app::getString) ?: reader.permission} — $total"
				importer.seen = 0
			} catch (e: Exception) {
				android.util.Log.w("HealthConnect", "Не прочитано: ${reader.permission}", e)
			}
		}
		prefs.edit().putLong("last|$profileId", now.toEpochMilli()).putString("report|$profileId", report.joinToString("; ")).apply()
		runCatching { exporter.export(profileId) }
		// Внесённое измерение закрывает плановое: уведомление о нём больше не нужно
		if (importer.changed > 0) app.reminders.rescheduleAll()
		importer.changed
	}

	private class Reader(val kind: BuiltinRecordType, val permission: String, val run: suspend (HealthConnectClient, Importer, Instant, Instant) -> Unit)

	private val readers: List<Reader> = listOf(
		Reader(BuiltinRecordType.WEIGHT, HealthPermission.getReadPermission(WeightRecord::class)) { client, imp, from, to ->
			readAll<WeightRecord>(client, from, to) { r ->
				imp.put(BuiltinRecordType.WEIGHT, "weight|${r.metadata.id}", r.time, mapOf("weight" to dec(r.weight.inKilograms, 1)))
			}
		},
		Reader(BuiltinRecordType.BLOOD_PRESSURE, HealthPermission.getReadPermission(BloodPressureRecord::class)) { client, imp, from, to ->
			readAll<BloodPressureRecord>(client, from, to) { r ->
				imp.put(
					BuiltinRecordType.BLOOD_PRESSURE, "bp|${r.metadata.id}", r.time,
					mapOf("systolic" to dec(r.systolic.inMillimetersOfMercury, 0), "diastolic" to dec(r.diastolic.inMillimetersOfMercury, 0)),
				)
			}
		},
		Reader(BuiltinRecordType.PULSE, HealthPermission.getReadPermission(RestingHeartRateRecord::class)) { client, imp, from, to ->
			readAll<RestingHeartRateRecord>(client, from, to) { r ->
				imp.put(BuiltinRecordType.PULSE, "pulse|${r.metadata.id}", r.time, mapOf("pulse" to r.beatsPerMinute.toString()))
			}
		},
		Reader(BuiltinRecordType.TEMPERATURE, HealthPermission.getReadPermission(BodyTemperatureRecord::class)) { client, imp, from, to ->
			readAll<BodyTemperatureRecord>(client, from, to) { r ->
				imp.put(BuiltinRecordType.TEMPERATURE, "temp|${r.metadata.id}", r.time, mapOf("temperature" to dec(r.temperature.inCelsius, 1)))
			}
		},
		Reader(BuiltinRecordType.GLUCOSE, HealthPermission.getReadPermission(BloodGlucoseRecord::class)) { client, imp, from, to ->
			readAll<BloodGlucoseRecord>(client, from, to) { r ->
				imp.put(BuiltinRecordType.GLUCOSE, "glucose|${r.metadata.id}", r.time, mapOf("glucose" to dec(r.level.inMillimolesPerLiter, 1)))
			}
		},
		Reader(BuiltinRecordType.SATURATION, HealthPermission.getReadPermission(OxygenSaturationRecord::class)) { client, imp, from, to ->
			readAll<OxygenSaturationRecord>(client, from, to) { r ->
				imp.put(BuiltinRecordType.SATURATION, "spo2|${r.metadata.id}", r.time, mapOf("saturation" to dec(r.percentage.value, 0)))
			}
		},
		Reader(BuiltinRecordType.SLEEP, HealthPermission.getReadPermission(SleepSessionRecord::class)) { client, imp, from, to ->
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
		Reader(BuiltinRecordType.BODY_FAT, HealthPermission.getReadPermission(BodyFatRecord::class)) { client, imp, from, to ->
			readAll<BodyFatRecord>(client, from, to) { r -> imp.put(BuiltinRecordType.BODY_FAT, "fat|${r.metadata.id}", r.time, mapOf("bodyFat" to dec(r.percentage.value, 1))) }
		},
		Reader(BuiltinRecordType.BONE_MASS, HealthPermission.getReadPermission(BoneMassRecord::class)) { client, imp, from, to ->
			readAll<BoneMassRecord>(client, from, to) { r -> imp.put(BuiltinRecordType.BONE_MASS, "bone|${r.metadata.id}", r.time, mapOf("boneMass" to dec(r.mass.inKilograms, 2))) }
		},
		Reader(BuiltinRecordType.LEAN_MASS, HealthPermission.getReadPermission(LeanBodyMassRecord::class)) { client, imp, from, to ->
			readAll<LeanBodyMassRecord>(client, from, to) { r -> imp.put(BuiltinRecordType.LEAN_MASS, "lean|${r.metadata.id}", r.time, mapOf("leanMass" to dec(r.mass.inKilograms, 1))) }
		},
		Reader(BuiltinRecordType.BODY_WATER, HealthPermission.getReadPermission(BodyWaterMassRecord::class)) { client, imp, from, to ->
			readAll<BodyWaterMassRecord>(client, from, to) { r -> imp.put(BuiltinRecordType.BODY_WATER, "water|${r.metadata.id}", r.time, mapOf("bodyWater" to dec(r.mass.inKilograms, 1))) }
		},
		Reader(BuiltinRecordType.BASAL_METABOLISM, HealthPermission.getReadPermission(BasalMetabolicRateRecord::class)) { client, imp, from, to ->
			readAll<BasalMetabolicRateRecord>(client, from, to) { r -> imp.put(BuiltinRecordType.BASAL_METABOLISM, "bmr|${r.metadata.id}", r.time, mapOf("bmr" to dec(r.basalMetabolicRate.inKilocaloriesPerDay, 0))) }
		},
		Reader(BuiltinRecordType.HEIGHT, HealthPermission.getReadPermission(HeightRecord::class)) { client, imp, from, to ->
			readAll<HeightRecord>(client, from, to) { r -> imp.put(BuiltinRecordType.HEIGHT, "height|${r.metadata.id}", r.time, mapOf("height" to dec(r.height.inMeters * 100, 1))) }
		},
		Reader(BuiltinRecordType.RESPIRATORY_RATE, HealthPermission.getReadPermission(RespiratoryRateRecord::class)) { client, imp, from, to ->
			readAll<RespiratoryRateRecord>(client, from, to) { r -> imp.put(BuiltinRecordType.RESPIRATORY_RATE, "resp|${r.metadata.id}", r.time, mapOf("respiratoryRate" to dec(r.rate, 0))) }
		},
		Reader(BuiltinRecordType.VO2_MAX, HealthPermission.getReadPermission(Vo2MaxRecord::class)) { client, imp, from, to ->
			readAll<Vo2MaxRecord>(client, from, to) { r -> imp.put(BuiltinRecordType.VO2_MAX, "vo2|${r.metadata.id}", r.time, mapOf("vo2Max" to dec(r.vo2MillilitersPerMinuteKilogram, 1))) }
		},
		Reader(BuiltinRecordType.ACTIVE_CALORIES, HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class)) { client, imp, from, to ->
			dailyTotals(client, imp, from, to, ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL, BuiltinRecordType.ACTIVE_CALORIES, "kcal", "activeKcal") { dec(it.inKilocalories, 0) }
		},
		Reader(BuiltinRecordType.DISTANCE, HealthPermission.getReadPermission(DistanceRecord::class)) { client, imp, from, to ->
			dailyTotals(client, imp, from, to, DistanceRecord.DISTANCE_TOTAL, BuiltinRecordType.DISTANCE, "dist", "distanceKm") { dec(it.inKilometers, 2) }
		},
		Reader(BuiltinRecordType.STEPS, HealthPermission.getReadPermission(StepsRecord::class)) { client, imp, from, to ->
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

	/** Дневные суммы (калории, дистанция): за день отдельный запрос; запись дня ставится на конец дня и обновляется, пока день идёт. */
	private suspend fun <T : Any> dailyTotals(
		client: HealthConnectClient, imp: Importer, from: Instant, to: Instant,
		metric: androidx.health.connect.client.aggregate.AggregateMetric<T>, kind: BuiltinRecordType, sourcePrefix: String, field: String, format: (T) -> String,
	) {
		var day = maxOf(from, to.minus(Duration.ofDays(365))).atZone(zone).toLocalDate() // дальше года не берём
		val today = to.atZone(zone).toLocalDate()
		while (!day.isAfter(today)) {
			val start = day.atStartOfDay(zone).toInstant()
			val end = day.plusDays(1).atStartOfDay(zone).toInstant()
			val total = client.aggregate(AggregateRequest(setOf(metric), TimeRangeFilter.between(start, minOf(end, to))))[metric]
			if (total != null) {
				val text = format(total)
				if (text.toBigDecimalOrNull()?.signum() == 1) imp.put(kind, "$sourcePrefix|$day", minOf(end.minusSeconds(60), to), mapOf(field to text), update = true)
			}
			day = day.plusDays(1)
		}
	}

	private suspend inline fun <reified T : Record> readAll(client: HealthConnectClient, from: Instant, to: Instant, each: (T) -> Unit) {
		var token: String? = null
		do {
			val response = client.readRecords(ReadRecordsRequest(T::class, TimeRangeFilter.between(from, to), pageSize = 1000, pageToken = token))
			// То, что приложение само отправило в Health Connect, обратно не читается
			response.records.forEach { if (it.metadata.dataOrigin.packageName != app.packageName) each(it) }
			android.util.Log.i("HealthConnect", "страница: ${response.records.size}, дальше ${response.pageToken != null}")
			token = response.pageToken
		} while (token != null)
	}

	private fun dec(value: Double, scale: Int): String =
		BigDecimal(value).setScale(scale, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

	/** Вносит записи: создаёт вид, если его ещё не было, и не трогает то, что пользователь удалил или правил. */
	private class Importer(private val repo: HealthRepository, types: List<RecordType>) {
		private val types = types.filter { !it.deleted }.toMutableList()
		var changed = 0
		/** Возвращать записи, которые пользователь удалил: вид включили заново после удаления его данных. */
		var revive = false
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
				existing.deleted && revive -> repo.saveRecord(existing.copy(values = values, recordedAt = at.toEpochMilli(), updatedAt = now, deleted = false))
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

		/** Сколько ждать сверки перед уведомлением измерения: приёмнику будильника отведено около десяти секунд. */
		const val REMINDER_SYNC_TIMEOUT_MILLIS = 6_000L

		val LABELS = mapOf(
			"READ_WEIGHT" to R.string.hc_kind_weight, "READ_BLOOD_PRESSURE" to R.string.hc_kind_pressure, "READ_RESTING_HEART_RATE" to R.string.hc_kind_pulse,
			"READ_BODY_TEMPERATURE" to R.string.hc_kind_temperature, "READ_BLOOD_GLUCOSE" to R.string.hc_kind_glucose, "READ_OXYGEN_SATURATION" to R.string.hc_kind_saturation,
			"READ_SLEEP" to R.string.hc_kind_sleep, "READ_STEPS" to R.string.hc_kind_steps,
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
