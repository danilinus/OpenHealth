package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.LocalDate
import java.time.Period
import java.time.temporal.ChronoUnit

/**
 * Для кого подбирается норма справочника: пол, возраст в годах (дробный: 0,5 — полгода), триместр беременности
 * (`null` — не беременна) и регион справочника (`null` — общий). Возраст неизвестен — считается взрослым.
 */
data class NormContext(
	val sex: Sex = Sex.UNSPECIFIED,
	val ageYears: BigDecimal? = null,
	val trimester: Int? = null,
	val region: String? = null,
) {
	companion object {
		/** Взрослый неизвестного возраста — для правил с возрастом. */
		val ASSUMED_AGE: BigDecimal = BigDecimal(35)

		/**
		 * Контекст профиля [profile] на дату [on]: возраст по дате рождения, триместр по предполагаемой дате родов
		 * (через две недели после неё беременность больше не учитывается — отметку не нужно снимать вручную).
		 */
		fun of(profile: Profile, region: String?, on: LocalDate = LocalDate.now()): NormContext =
			NormContext(profile.sex, age(profile.birthDate, on), trimester(profile.pregnancyDue, on), region?.takeIf { it.isNotBlank() })

		fun age(birth: LocalDate?, on: LocalDate): BigDecimal? {
			if (birth == null || birth > on) return null
			val p = Period.between(birth, on)
			return BigDecimal(p.years).add(BigDecimal(p.months).divide(BigDecimal(12), 2, java.math.RoundingMode.DOWN))
		}

		/** Триместр (1–3) по дате родов [due]: срок — 40 недель минус недели до родов. */
		fun trimester(due: LocalDate?, on: LocalDate): Int? {
			if (due == null) return null
			val daysLeft = ChronoUnit.DAYS.between(on, due)
			if (daysLeft < -14 || daysLeft > 280) return null
			val week = 40 - daysLeft / 7
			return when {
				week < 14 -> 1
				week < 28 -> 2
				else -> 3
			}
		}
	}
}

/**
 * Норма справочника с условиями: пол ([Sex.UNSPECIFIED] — любой), возраст в годах [ageFrom] включительно до [ageTo]
 * не включая, беременность ([trimester]: `null` — не о беременности, 0 — любой срок, 1–3 — триместр), регионы
 * ([regions]: пусто — везде). [note] — пояснение («желательный уровень»).
 */
data class NormRule(
	val zones: ReferenceZones,
	val sex: Sex = Sex.UNSPECIFIED,
	val ageFrom: BigDecimal? = null,
	val ageTo: BigDecimal? = null,
	val trimester: Int? = null,
	val regions: Set<String> = emptySet(),
	val note: String = "",
	val noteEn: String = "",
) {
	/** Пояснение на языке [language] справочника. */
	fun note(language: String): String = if (language == "ru") note else noteEn.ifBlank { note }

	fun matches(context: NormContext): Boolean {
		if (sex != Sex.UNSPECIFIED && sex != context.sex) return false
		val age = context.ageYears ?: NormContext.ASSUMED_AGE
		if (ageFrom != null && age < ageFrom) return false
		if (ageTo != null && age >= ageTo) return false
		if (trimester != null && (context.trimester == null || (trimester != 0 && trimester != context.trimester))) return false
		if (regions.isNotEmpty() && context.region !in regions) return false
		return true
	}

	/** Насколько правило точное: регион, беременность, возраст (узкий диапазон точнее), пол. Детская норма важнее «мужской» без возраста. */
	internal val specificity: Int
		get() = (if (regions.isNotEmpty()) 1000 else 0) +
			(when (trimester) { null -> 0; 0 -> 300; else -> 400 }) +
			(if (sex != Sex.UNSPECIFIED) 100 else 0) +
			(if (ageFrom != null || ageTo != null) 150 - ((ageTo ?: BigDecimal(150)) - (ageFrom ?: BigDecimal.ZERO)).toInt().coerceIn(0, 49) else 0)
}

object Norms {
	/** Самое точное подходящее правило; `null` — для этого человека в справочнике нормы нет. */
	fun pick(rules: List<NormRule>, context: NormContext): NormRule? =
		rules.filter { it.matches(context) }.maxByOrNull { it.specificity }

	/** Правила из прежнего вида справочника: «для всех», «для женщин», «для мужчин». */
	fun ofSexZones(any: ReferenceZones?, female: ReferenceZones?, male: ReferenceZones?): List<NormRule> = listOfNotNull(
		any?.let { NormRule(it) },
		female?.let { NormRule(it, Sex.FEMALE) },
		male?.let { NormRule(it, Sex.MALE) },
	)
}
