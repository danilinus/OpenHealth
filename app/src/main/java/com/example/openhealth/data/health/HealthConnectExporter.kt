package com.example.openhealth.data.health

import android.content.SharedPreferences
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.BloodGlucoseRecord
import androidx.health.connect.client.records.BloodPressureRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.BodyTemperatureRecord
import androidx.health.connect.client.records.BodyWaterMassRecord
import androidx.health.connect.client.records.BoneMassRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.LeanBodyMassRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RespiratoryRateRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.BloodGlucose
import androidx.health.connect.client.units.Length
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Percentage
import androidx.health.connect.client.units.Pressure
import androidx.health.connect.client.units.Temperature
import com.example.openhealth.App
import com.example.openhealth.domain.BuiltinRecordType
import com.example.openhealth.domain.RecordEntry
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.reflect.KClass

/**
 * Отправка записей профиля в Health Connect. Идёт только для видов, которые включил пользователь; записи, пришедшие из
 * Health Connect, обратно не отправляются. У записи в Health Connect тот же id, что у записи профиля (`clientRecordId`), а
 * версия — время правки: правка в профиле обновляет запись там, удаление — удаляет. Что уже отправлено, помнят настройки:
 * `expids` — id отправленных записей вида, `expwm` — время правки последней отправленной.
 */
internal class HealthConnectExporter(private val app: App, private val prefs: SharedPreferences) {
	private class Exporter(val record: KClass<out Record>, val convert: (RecordEntry, ZoneOffset, Metadata) -> Record?)

	private fun num(e: RecordEntry, key: String): Double? = e.values[key]?.toDoubleOrNull()
	private fun at(e: RecordEntry): Instant = Instant.ofEpochMilli(e.recordedAt)

	private val exporters: Map<BuiltinRecordType, Exporter> = linkedMapOf(
		BuiltinRecordType.WEIGHT to Exporter(WeightRecord::class) { e, off, meta ->
			num(e, "weight")?.let { WeightRecord(time = at(e), zoneOffset = off, weight = Mass.kilograms(it), metadata = meta) }
		},
		BuiltinRecordType.BLOOD_PRESSURE to Exporter(BloodPressureRecord::class) { e, off, meta ->
			val sys = num(e, "systolic")
			val dia = num(e, "diastolic")
			if (sys == null || dia == null) null
			else BloodPressureRecord(time = at(e), zoneOffset = off, systolic = Pressure.millimetersOfMercury(sys), diastolic = Pressure.millimetersOfMercury(dia), metadata = meta)
		},
		BuiltinRecordType.PULSE to Exporter(HeartRateRecord::class) { e, off, meta ->
			// Пульс — отдельное измерение: в Health Connect это запись с одним отсчётом (у неё обязательно есть длительность)
			num(e, "pulse")?.let {
				val start = at(e)
				HeartRateRecord(
					startTime = start, startZoneOffset = off, endTime = start.plusSeconds(1), endZoneOffset = off,
					samples = listOf(HeartRateRecord.Sample(start, it.toLong())), metadata = meta,
				)
			}
		},
		BuiltinRecordType.TEMPERATURE to Exporter(BodyTemperatureRecord::class) { e, off, meta ->
			num(e, "temperature")?.let { BodyTemperatureRecord(time = at(e), zoneOffset = off, temperature = Temperature.celsius(it), metadata = meta) }
		},
		BuiltinRecordType.GLUCOSE to Exporter(BloodGlucoseRecord::class) { e, off, meta ->
			num(e, "glucose")?.let { BloodGlucoseRecord(time = at(e), zoneOffset = off, level = BloodGlucose.millimolesPerLiter(it), metadata = meta) }
		},
		BuiltinRecordType.SATURATION to Exporter(OxygenSaturationRecord::class) { e, off, meta ->
			num(e, "saturation")?.let { OxygenSaturationRecord(time = at(e), zoneOffset = off, percentage = Percentage(it), metadata = meta) }
		},
		BuiltinRecordType.BODY_FAT to Exporter(BodyFatRecord::class) { e, off, meta ->
			num(e, "bodyFat")?.let { BodyFatRecord(time = at(e), zoneOffset = off, percentage = Percentage(it), metadata = meta) }
		},
		BuiltinRecordType.BONE_MASS to Exporter(BoneMassRecord::class) { e, off, meta ->
			num(e, "boneMass")?.let { BoneMassRecord(time = at(e), zoneOffset = off, mass = Mass.kilograms(it), metadata = meta) }
		},
		BuiltinRecordType.LEAN_MASS to Exporter(LeanBodyMassRecord::class) { e, off, meta ->
			num(e, "leanMass")?.let { LeanBodyMassRecord(time = at(e), zoneOffset = off, mass = Mass.kilograms(it), metadata = meta) }
		},
		BuiltinRecordType.BODY_WATER to Exporter(BodyWaterMassRecord::class) { e, off, meta ->
			num(e, "bodyWater")?.let { BodyWaterMassRecord(time = at(e), zoneOffset = off, mass = Mass.kilograms(it), metadata = meta) }
		},
		BuiltinRecordType.HEIGHT to Exporter(HeightRecord::class) { e, off, meta ->
			num(e, "height")?.let { HeightRecord(time = at(e), zoneOffset = off, height = Length.meters(it / 100), metadata = meta) }
		},
		BuiltinRecordType.RESPIRATORY_RATE to Exporter(RespiratoryRateRecord::class) { e, off, meta ->
			num(e, "respiratoryRate")?.let { RespiratoryRateRecord(time = at(e), zoneOffset = off, rate = it, metadata = meta) }
		},
	)

	/** Виды, которые можно отправлять, в порядке показа. */
	val kinds: List<BuiltinRecordType> = exporters.keys.toList()

	/** Разрешения на запись: все сразу, чтобы пользователь выдавал их одним окном. */
	val permissions: Set<String> = exporters.values.map { HealthPermission.getWritePermission(it.record) }.toSet()

	fun enabled(profileId: String, kind: BuiltinRecordType): Boolean = kind.name in prefs.getStringSet("export|$profileId", emptySet()).orEmpty()

	fun enabledKinds(profileId: String): List<BuiltinRecordType> = kinds.filter { enabled(profileId, it) }

	fun setEnabled(profileId: String, kind: BuiltinRecordType, on: Boolean) {
		val set = prefs.getStringSet("export|$profileId", emptySet()).orEmpty().toMutableSet()
		if (on) set += kind.name else set -= kind.name
		val editor = prefs.edit().putStringSet("export|$profileId", set)
		// Включённый вид отправляется заново с самого начала: уже отправленное Health Connect не задвоит (тот же id и версия)
		if (on) editor.remove("expwm|$profileId|${kind.name}")
		editor.apply()
	}

	/** Отчёт последней отправки: «Давление — 3». */
	fun report(profileId: String): String = prefs.getString("exreport|$profileId", null).orEmpty()

	/** Отправляет новое, изменённое и удалённое по включённым видам; возвращает число записанных записей. */
	suspend fun export(profileId: String): Int {
		val kinds = enabledKinds(profileId)
		if (kinds.isEmpty()) return 0
		val client = HealthConnectClient.getOrCreate(app)
		val granted = client.permissionController.getGrantedPermissions()
		val repo = app.registry.repository(profileId)
		val types = repo.observeRecordTypes(activeOnly = false).first()
		val zone = ZoneId.systemDefault()
		var total = 0
		val report = mutableListOf<String>()
		for (kind in kinds) {
			val exporter = exporters[kind] ?: continue
			if (HealthPermission.getWritePermission(exporter.record) !in granted) continue
			val type = types.firstOrNull { it.builtinKey == kind && !it.deleted } ?: continue
			try {
				val own = repo.observeRecords(type.id).first().filter { !it.fromHealthConnect }
				val wmKey = "expwm|$profileId|${kind.name}"
				val idsKey = "expids|$profileId|${kind.name}"
				val watermark = prefs.getLong(wmKey, 0L)
				val before = prefs.getStringSet(idsKey, emptySet()).orEmpty()
				val currentIds = own.map { it.id }.toSet()
				val fresh = own.filter { it.updatedAt > watermark }.mapNotNull { entry ->
					val offset = zone.rules.getOffset(Instant.ofEpochMilli(entry.recordedAt))
					exporter.convert(entry, offset, Metadata.manualEntry(clientRecordId = entry.id, clientRecordVersion = entry.updatedAt))
				}
				val written = insert(client, fresh)
				// Удалённое в профиле удаляется и в Health Connect
				val gone = (before - currentIds).toList()
				gone.chunked(CHUNK).forEach { client.deleteRecords(exporter.record, emptyList(), it) }
				prefs.edit()
					.putStringSet(idsKey, (before intersect currentIds) + written)
					.putLong(wmKey, own.maxOfOrNull { it.updatedAt } ?: watermark)
					.apply()
				total += written.size
				report += "${kind.name.lowercase()} — ${written.size}"
				android.util.Log.i("HealthConnect", "экспорт ${kind.name}: записано ${written.size}, удалено ${gone.size}")
			} catch (e: Exception) {
				android.util.Log.w("HealthConnect", "Не отправлено: ${kind.name}", e)
			}
		}
		prefs.edit().putString("exreport|$profileId", report.joinToString("; ")).apply()
		return total
	}

	/** Пишет записи пачками; если пачку не приняли (значение вне допустимого), пробует по одной. Возвращает id записанных. */
	private suspend fun insert(client: HealthConnectClient, records: List<Record>): Set<String> {
		val done = mutableSetOf<String>()
		for (chunk in records.chunked(CHUNK)) {
			try {
				client.insertRecords(chunk)
				chunk.forEach { r -> r.metadata.clientRecordId?.let(done::add) }
			} catch (e: Exception) {
				for (record in chunk) {
					try {
						client.insertRecords(listOf(record))
						record.metadata.clientRecordId?.let(done::add)
					} catch (inner: Exception) {
						android.util.Log.w("HealthConnect", "Запись не принята Health Connect", inner)
					}
				}
			}
		}
		return done
	}

	private companion object {
		const val CHUNK = 500
	}
}
