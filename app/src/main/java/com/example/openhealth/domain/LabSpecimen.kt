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

		private val TITLE = Regex("(?iu)анализ|исследовани|копрограм|спермограм|(?<!\\p{L})ОА[МК](?!\\p{L})|urinalysis|analysis")

		/**
		 * Материал бланка по заголовку («Анализ мочи общий») среди строк [lines]; только не кровь — для крови он и так
		 * подразумевается. В заголовках разные материалы (два бланка в одном файле) — [UNKNOWN]: решают разделы.
		 */
		fun ofDocument(lines: List<String>): LabSpecimen {
			val found = lines.filter { it.length <= 80 && TITLE.containsMatchIn(it) }.map { detect(it) }.filter { it != UNKNOWN }.toSet()
			return found.singleOrNull()?.takeIf { !it.isBlood } ?: UNKNOWN
		}

		/** Материал строки бланка: название, раздел, затем весь бланк [document]. «Кровь» в анализе мочи — показатель мочи. */
		fun ofRow(name: String, section: String, document: LabSpecimen): LabSpecimen {
			val rest = detect("", section).takeIf { it != UNKNOWN } ?: document
			val own = detect(name)
			if (own.isBlood && rest != UNKNOWN && !rest.isBlood && BARE_BLOOD.matches(name.trim())) return rest
			return own.takeIf { it != UNKNOWN } ?: rest
		}

		private val BARE_BLOOD = Regex("(?iu)(?:скрытая\\s+)?кровь(?:\\s+скрытая)?|blood")
	}
}
