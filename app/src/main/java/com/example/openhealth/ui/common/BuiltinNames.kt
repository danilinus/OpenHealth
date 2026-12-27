package com.example.openhealth.ui.common

import android.content.Context
import com.example.openhealth.R
import com.example.openhealth.domain.BuiltinRecordTypes
import com.example.openhealth.domain.RecordTemplate
import com.example.openhealth.domain.RecordType
import com.example.openhealth.domain.UnitText

/**
 * Встроенные виды записей на языке интерфейса. В базе профиля их названия, поля и единицы всегда русские
 * ([BuiltinRecordTypes]): профиль синхронизируется между устройствами с разными языками. Перевод — только для показа,
 * перед сохранением вид возвращается к исходным словам ([withStoredNames]).
 */
private val TEXTS: Map<String, Int> = mapOf(
	"Вес" to R.string.hc_kind_weight,
	"Давление" to R.string.hc_kind_pressure,
	"Систолическое" to R.string.record_systolic,
	"Диастолическое" to R.string.record_diastolic,
	"Пульс" to R.string.record_pulse,
	"Настроение" to R.string.record_mood,
	"Оценка" to R.string.record_score,
	"Заметка" to R.string.note,
	"Упражнения" to R.string.record_exercises,
	"Упражнение" to R.string.record_exercise,
	"Длительность" to R.string.record_duration,
	"Приём лекарства" to R.string.record_intake,
	"Препарат" to R.string.schedule_medication,
	"Доза" to R.string.dose_amount,
	"Температура" to R.string.hc_kind_temperature,
	"Сахар в крови" to R.string.record_blood_sugar,
	"Глюкоза" to R.string.record_glucose,
	"Сатурация" to R.string.hc_kind_saturation,
	"Шаги" to R.string.hc_kind_steps,
	"Сон" to R.string.hc_kind_sleep,
	"Процент жира" to R.string.hc_kind_body_fat,
	"Жир" to R.string.record_fat,
	"Костная масса" to R.string.hc_kind_bone_mass,
	"Мышечная масса" to R.string.hc_kind_lean_mass,
	"Масса без жира" to R.string.record_fat_free_mass,
	"Вода в теле" to R.string.hc_kind_body_water,
	"Вода" to R.string.record_water,
	"Основной обмен" to R.string.hc_kind_bmr,
	"Рост" to R.string.hc_kind_height,
	"Частота дыхания" to R.string.hc_kind_respiratory,
	"Дыхание" to R.string.record_breathing,
	"Активные калории" to R.string.hc_kind_active_calories,
	"Дистанция" to R.string.hc_kind_distance,
	// Единицы, которые в разных языках пишутся по-разному; остальные — UnitText
	"уд/мин" to R.string.unit_bpm,
	"в мин" to R.string.unit_per_minute,
	"шагов" to R.string.unit_steps,
	"ккал/сут" to R.string.unit_kcal_day,
)

private fun Context.builtin(text: String): String = TEXTS[text]?.let(::getString) ?: UnitText.display(text)

/** Все русские названия шаблонов, для которых нужен перевод: проверяется тестом. */
internal fun hasBuiltinText(text: String): Boolean = text in TEXTS

/** Вид для показа; свои виды пользователя и переименованные встроенные не меняются. */
fun RecordType.localized(context: Context): RecordType {
	val template = builtinKey?.let(BuiltinRecordTypes::template) ?: return this
	return copy(
		name = if (name == template.name) context.builtin(name) else name,
		fields = fields.map { field ->
			val original = template.fields.firstOrNull { it.key == field.key } ?: return@map field
			field.copy(
				label = if (field.label == original.label) context.builtin(field.label) else field.label,
				unit = field.unit?.let { if (it == original.unit) context.builtin(it) else it },
			)
		},
	)
}

fun List<RecordType>.localized(context: Context): List<RecordType> = map { it.localized(context) }

fun RecordTemplate.localized(context: Context): RecordTemplate = copy(
	name = context.builtin(name),
	fields = fields.map { it.copy(label = context.builtin(it.label), unit = it.unit?.let(context::builtin)) },
)

/** Обратно к исходным словам шаблона: так вид хранится. Правки пользователя остаются. */
fun RecordType.withStoredNames(context: Context): RecordType {
	val template = builtinKey?.let(BuiltinRecordTypes::template) ?: return this
	return copy(
		name = if (name == context.builtin(template.name)) template.name else name,
		fields = fields.map { field ->
			val original = template.fields.firstOrNull { it.key == field.key } ?: return@map field
			field.copy(
				label = if (field.label == context.builtin(original.label)) original.label else field.label,
				unit = if (field.unit != null && field.unit == original.unit?.let(context::builtin)) original.unit else field.unit,
			)
		},
	)
}
