package com.example.openhealth.domain

/**
 * Материал анализа. У одного показателя нормы в разных материалах разные (глюкоза в сыворотке и в моче), поэтому
 * материал хранится у значения ([LabValue.specimen] — [code]) и у нормы справочника. [UNKNOWN] — не указан.
 */
enum class LabSpecimen(val code: String, val ru: String) {
	UNKNOWN("", "не указан"),
	SERUM("serum", "сыворотка"),
	PLASMA("plasma", "плазма"),
	BLOOD("blood", "кровь"),
	URINE("urine", "моча"),
	STOOL("stool", "кал"),
	SALIVA("saliva", "слюна"),
	CSF("csf", "ликвор"),
	SWAB("swab", "мазок"),
	SEMEN("semen", "эякулят"),
	;

	/** Кровь, сыворотка и плазма: нормы справочника для «крови вообще» к ним подходят. */
	val isBlood: Boolean get() = this == SERUM || this == PLASMA || this == BLOOD

	companion object {
		fun of(code: String?): LabSpecimen = entries.firstOrNull { it.code == code } ?: UNKNOWN

		private val KEYS = listOf(
			URINE to Regex("(?iu)(?<!\\p{L})(?:моч(?:а|и|е|у|ой|ев(?:ой|ого|ом))|urine|ОАМ)(?!\\p{L})"),
			STOOL to Regex("(?iu)(?<!\\p{L})кал(?!\\p{L})|копрограм|stool|feces"),
			SERUM to Regex("(?iu)сыворот|serum"),
			PLASMA to Regex("(?iu)плазм|plasma"),
			SALIVA to Regex("(?iu)слюн|saliva"),
			CSF to Regex("(?iu)ликвор|спинномозг|csf"),
			// Мазок: «Уретра», «отделяемое мочеполовых органов», «ИППП» — раздел или шапка бланка
			SWAB to Regex("(?iu)мазок|мазк[аеиу]|соскоб|уретр|цервикал|влагалищ|урогенит|отделяем|мочеполов|(?<!\\p{L})ИППП(?!\\p{L})|swab"),
			SEMEN to Regex("(?iu)эякулят|спермограм|semen"),
			BLOOD to Regex("(?iu)кров[ьиая]|(?<!\\p{L})ОАК(?!\\p{L})|blood"),
		)

		/**
		 * Материал по названию показателя («Глюкоза (сыворотка)», «Белок мочи»), иначе по разделу бланка («Общий
		 * анализ мочи»). Название важнее: в разделе биохимии может встретиться «Глюкоза мочи».
		 */
		fun detect(name: String, section: String = ""): LabSpecimen =
			KEYS.firstOrNull { (_, re) -> re.containsMatchIn(name) }?.first
				?: KEYS.firstOrNull { (_, re) -> re.containsMatchIn(section) }?.first
				?: UNKNOWN
	}
}
