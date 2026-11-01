package com.example.openhealth.domain

import java.time.LocalDate

/** Группа симптомов в выборе. [femaleOnly] — только для профилей женского пола; [exclusive] — в группе можно выбрать один. */
enum class SymptomCategory(val femaleOnly: Boolean = false, val exclusive: Boolean = false) {
	HEAD, GENERAL, DIGESTIVE, RESPIRATORY, HEART, PAIN, SKIN, MOOD, LIFESTYLE, INTIMACY, CYCLE(femaleOnly = true, exclusive = true), DISCHARGE(femaleOnly = true), WOMEN(femaleOnly = true),
}

/** Симптом каталога: ключ сохраняется в базе, название и значок берёт UI по ключу. */
/** [countable] — отметку можно ставить несколько раз за день (кофе, интимная жизнь): тогда у неё есть количество. */
data class Symptom(val key: String, val category: SymptomCategory, val countable: Boolean = false)

/** Каталог симптомов. Новые симптомы добавляются в конец своей группы: сохранённые ключи не меняются. */
object Symptoms {
	val all: List<Symptom> = listOf(
		Symptom("headache", SymptomCategory.HEAD),
		Symptom("migraine", SymptomCategory.HEAD),
		Symptom("dizziness", SymptomCategory.HEAD),
		Symptom("fainting", SymptomCategory.HEAD),
		Symptom("light_sensitivity", SymptomCategory.HEAD),
		Symptom("tinnitus", SymptomCategory.HEAD),
		Symptom("brain_fog", SymptomCategory.HEAD),
		Symptom("ear_pain", SymptomCategory.HEAD),
		Symptom("fatigue", SymptomCategory.GENERAL),
		Symptom("weakness", SymptomCategory.GENERAL),
		Symptom("fever", SymptomCategory.GENERAL),
		Symptom("chills", SymptomCategory.GENERAL),
		Symptom("sweating", SymptomCategory.GENERAL),
		Symptom("appetite_loss", SymptomCategory.GENERAL),
		Symptom("increased_appetite", SymptomCategory.GENERAL),
		Symptom("insomnia", SymptomCategory.GENERAL),
		Symptom("sleepiness", SymptomCategory.GENERAL),
		Symptom("swelling", SymptomCategory.GENERAL),
		Symptom("thirst", SymptomCategory.GENERAL),
		Symptom("nausea", SymptomCategory.DIGESTIVE),
		Symptom("vomiting", SymptomCategory.DIGESTIVE),
		Symptom("heartburn", SymptomCategory.DIGESTIVE),
		Symptom("bloating", SymptomCategory.DIGESTIVE),
		Symptom("diarrhea", SymptomCategory.DIGESTIVE),
		Symptom("constipation", SymptomCategory.DIGESTIVE),
		Symptom("stomach_pain", SymptomCategory.DIGESTIVE),
		Symptom("gas", SymptomCategory.DIGESTIVE),
		Symptom("belching", SymptomCategory.DIGESTIVE),
		Symptom("cough", SymptomCategory.RESPIRATORY),
		Symptom("runny_nose", SymptomCategory.RESPIRATORY),
		Symptom("nasal_congestion", SymptomCategory.RESPIRATORY),
		Symptom("sore_throat", SymptomCategory.RESPIRATORY),
		Symptom("shortness_of_breath", SymptomCategory.RESPIRATORY),
		Symptom("sneezing", SymptomCategory.RESPIRATORY),
		Symptom("palpitations", SymptomCategory.HEART),
		Symptom("arrhythmia", SymptomCategory.HEART),
		Symptom("chest_pain", SymptomCategory.HEART),
		Symptom("chest_tightness", SymptomCategory.HEART),
		Symptom("back_pain", SymptomCategory.PAIN),
		Symptom("lower_back_pain", SymptomCategory.PAIN),
		Symptom("neck_pain", SymptomCategory.PAIN),
		Symptom("joint_pain", SymptomCategory.PAIN),
		Symptom("muscle_pain", SymptomCategory.PAIN),
		Symptom("muscle_cramp", SymptomCategory.PAIN),
		Symptom("leg_pain", SymptomCategory.PAIN),
		Symptom("tooth_pain", SymptomCategory.PAIN),
		Symptom("rash", SymptomCategory.SKIN),
		Symptom("itching", SymptomCategory.SKIN),
		Symptom("acne", SymptomCategory.SKIN),
		Symptom("dry_skin", SymptomCategory.SKIN),
		Symptom("hives", SymptomCategory.SKIN),
		Symptom("skin_redness", SymptomCategory.SKIN),
		Symptom("hair_loss", SymptomCategory.SKIN),
		Symptom("dandruff", SymptomCategory.SKIN),
		Symptom("irritability", SymptomCategory.MOOD),
		Symptom("anxiety", SymptomCategory.MOOD),
		Symptom("low_mood", SymptomCategory.MOOD),
		Symptom("mood_swings", SymptomCategory.MOOD),
		Symptom("apathy", SymptomCategory.MOOD),
		Symptom("stress", SymptomCategory.MOOD),
		Symptom("panic", SymptomCategory.MOOD),
		Symptom("coffee", SymptomCategory.LIFESTYLE, countable = true),
		Symptom("alcohol", SymptomCategory.LIFESTYLE, countable = true),
		Symptom("cigarettes", SymptomCategory.LIFESTYLE, countable = true),
		Symptom("workout", SymptomCategory.LIFESTYLE),
		Symptom("poor_sleep", SymptomCategory.LIFESTYLE),
		Symptom("travel", SymptomCategory.LIFESTYLE),
		Symptom("sex_protected", SymptomCategory.INTIMACY, countable = true),
		Symptom("sex_unprotected", SymptomCategory.INTIMACY, countable = true),
		Symptom("masturbation", SymptomCategory.INTIMACY, countable = true),
		Symptom("period", SymptomCategory.CYCLE),
		Symptom("flow_light", SymptomCategory.CYCLE),
		Symptom("flow_medium", SymptomCategory.CYCLE),
		Symptom("flow_heavy", SymptomCategory.CYCLE),
		Symptom("spotting", SymptomCategory.DISCHARGE),
		Symptom("brown_discharge", SymptomCategory.DISCHARGE),
		Symptom("discharge_creamy", SymptomCategory.DISCHARGE),
		Symptom("discharge_watery", SymptomCategory.DISCHARGE),
		Symptom("discharge_eggwhite", SymptomCategory.DISCHARGE),
		Symptom("discharge_sticky", SymptomCategory.DISCHARGE),
		Symptom("discharge_curdy", SymptomCategory.DISCHARGE),
		Symptom("discharge_dry", SymptomCategory.DISCHARGE),
		Symptom("cramps", SymptomCategory.WOMEN),
		Symptom("pelvic_pain", SymptomCategory.WOMEN),
		Symptom("breast_tenderness", SymptomCategory.WOMEN),
		Symptom("pms", SymptomCategory.WOMEN),
		Symptom("ovulation_pain", SymptomCategory.WOMEN),
		Symptom("libido_high", SymptomCategory.WOMEN),
		Symptom("libido_low", SymptomCategory.WOMEN),
		Symptom("hot_flashes", SymptomCategory.WOMEN),
	)

	private val byKey = all.associateBy { it.key }

	fun find(key: String): Symptom? = byKey[key]

	/** Ключи месячных: «период» (без интенсивности) и интенсивность выделений; день с любым из них — день менструации. */
	val flowKeys: Set<String> = setOf("period", "flow_light", "flow_medium", "flow_heavy")

	/** Симптомы, доступные профилю: женские группы — только для [Sex.FEMALE]. */
	fun availableFor(sex: Sex): List<Symptom> = all.filter { !it.category.femaleOnly || sex == Sex.FEMALE }

	/** Что показывать в «частых», пока своих отметок мало. */
	val defaultFavorites: List<String> = listOf("headache", "nausea", "dizziness", "fatigue", "weakness", "cough")

	/**
	 * Частые симптомы: сначала самые отмечаемые по [usage] (ключ — сколько раз отмечали), затем недостающие из [defaultFavorites].
	 * Только из [available]; не больше [limit].
	 */
	fun favorites(usage: Map<String, Int>, available: List<Symptom>, limit: Int = 8): List<Symptom> {
		val allowed = available.associateBy { it.key }
		val used = usage.entries.sortedByDescending { it.value }.mapNotNull { allowed[it.key] }
		val filler = defaultFavorites.mapNotNull { allowed[it] }
		return (used + filler).distinct().take(limit)
	}

	/** Дни, в которые отмечены месячные. */
	fun flowDays(entries: List<SymptomEntry>): Set<LocalDate> = entries.filter { !it.deleted && it.key in flowKeys }.map { it.day }.toSet()
}
