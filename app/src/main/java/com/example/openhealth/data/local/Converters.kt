package com.example.openhealth.data.local

import androidx.room.TypeConverter
import com.example.openhealth.domain.FieldKind
import com.example.openhealth.domain.RecordField
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime

private val json = Json { ignoreUnknownKeys = true }

/** Поле вида в JSON: BigDecimal-границы — строками, вид — именем enum. */
@Serializable
private data class RecordFieldJson(
	val key: String,
	val label: String,
	val kind: String,
	val unit: String? = null,
	val min: String? = null,
	val max: String? = null,
	val required: Boolean = false,
)

private val timesSerializer: KSerializer<List<String>> = ListSerializer(String.serializer())
private val rotationSerializer = ListSerializer(timesSerializer)
private val fieldsSerializer = ListSerializer(RecordFieldJson.serializer())
private val valuesSerializer = MapSerializer(String.serializer(), String.serializer())

/** Конвертеры Room: BigDecimal и даты — строкой/числом, списки и карты — JSON. */
class Converters {
	@TypeConverter fun bigDecimalToString(v: BigDecimal?): String? = v?.toPlainString()
	@TypeConverter fun stringToBigDecimal(v: String?): BigDecimal? = v?.let(::BigDecimal)

	@TypeConverter fun dateToEpochDay(v: LocalDate?): Long? = v?.toEpochDay()
	@TypeConverter fun epochDayToDate(v: Long?): LocalDate? = v?.let(LocalDate::ofEpochDay)

	@TypeConverter fun timeToString(v: LocalTime): String = v.toString()
	@TypeConverter fun stringToTime(v: String): LocalTime = LocalTime.parse(v)

	@TypeConverter fun timesToJson(v: List<LocalTime>): String =
		json.encodeToString(timesSerializer, v.map(LocalTime::toString))

	@TypeConverter fun jsonToTimes(v: String): List<LocalTime> =
		json.decodeFromString(timesSerializer, v).map(LocalTime::parse)

	@TypeConverter fun rotationToJson(v: List<List<LocalTime>>): String =
		json.encodeToString(rotationSerializer, v.map { day -> day.map(LocalTime::toString) })

	@TypeConverter fun jsonToRotation(v: String): List<List<LocalTime>> =
		json.decodeFromString(rotationSerializer, v).map { day -> day.map(LocalTime::parse) }

	@TypeConverter fun fieldsToJson(v: List<RecordField>): String =
		json.encodeToString(fieldsSerializer, v.map { RecordFieldJson(it.key, it.label, it.kind.name, it.unit, it.min?.toPlainString(), it.max?.toPlainString(), it.required) })

	@TypeConverter fun jsonToFields(v: String): List<RecordField> =
		json.decodeFromString(fieldsSerializer, v).map {
			RecordField(it.key, it.label, FieldKind.valueOf(it.kind), it.unit, it.min?.let(::BigDecimal), it.max?.let(::BigDecimal), it.required)
		}

	@TypeConverter fun valuesToJson(v: Map<String, String>): String = json.encodeToString(valuesSerializer, v)
	@TypeConverter fun jsonToValues(v: String): Map<String, String> = json.decodeFromString(valuesSerializer, v)
}
