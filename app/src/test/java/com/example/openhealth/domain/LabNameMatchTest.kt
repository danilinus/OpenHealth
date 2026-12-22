package com.example.openhealth.domain

import com.example.openhealth.data.CatalogCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LabNameMatchTest {
	private val catalog = CatalogCodec.decode(File("../catalog/references.json").readText())!!

	private fun pick(name: String, unit: String, specimen: LabSpecimen = LabSpecimen.BLOOD, text: Boolean = false) =
		LabNameMatch.pick(listOf(name), catalog, specimen, unit, text)?.code

	@Test
	fun abbreviationInParensWinsByUnit() {
		assertEquals("lymph_abs", pick("Лимфоциты (LYMPH)", "×10⁹/л"))
		assertEquals("mono_abs", pick("Моноциты (MONO)", "×10⁹/л"))
		assertEquals("eos_abs", pick("Эозинофилы (EO)", "×10⁹/л"))
		assertEquals("baso_abs", pick("Базофилы (BASO)", "×10⁹/л"))
		assertEquals("lymph_pct", pick("Лимфоциты (LYMPH%)", "%"))
	}

	@Test
	fun spaceBeforePercentIsIgnored() {
		assertEquals("neut_pct", pick("Нейтрофильные гранулоциты (NEUT %)", "%"))
		assertEquals("neut_abs", pick("Нейтрофильные гранулоциты (NEUT)", "×10⁹/л"))
	}

	@Test
	fun bareNameFindsVariantByUnit() {
		assertEquals("lymph_abs", pick("Лимфоциты", "×10⁹/л"))
		assertEquals("lymph_pct", pick("Лимфоциты", "%"))
	}

	@Test
	fun textResultIgnoresUnit() {
		assertEquals("urine_glucose", pick("Глюкоза мочи", "мг/дл", LabSpecimen.URINE, text = true))
		assertEquals("urine_ketones", LabNameMatch.pick(listOf("Кетоновые тела (моча)", "Кетоновые тела"), catalog, LabSpecimen.URINE, "мг/дл", true)?.code)
	}

	@Test
	fun bloodNameDoesNotTakeUrineParameter() {
		assertEquals("glucose", pick("Глюкоза", "ммоль/л"))
	}

	@Test
	fun unknownNameSuggestsClosest() {
		assertNull(pick("Лимфоцитики крови", "×10⁹/л"))
		val similar = LabNameMatch.suggest("Лимфоцитики крови", "×10⁹/л", LabSpecimen.BLOOD, catalog).map { it.code }
		assertTrue(similar.toString(), "lymph_abs" in similar.take(2))
	}

	/** Как в разборе бланка: у значения не из крови сначала ищется написание с материалом. */
	private fun pickIn(name: String, unit: String, specimen: LabSpecimen, text: Boolean = false) =
		LabNameMatch.pick(listOf("$name (${specimen.ru})", name), catalog, specimen, unit, text)?.code

	@Test
	fun wordOrderAndPunctuationDoNotMatter() {
		assertEquals("seg_pct", pick("Нейтрофилы сегментоядерные", "%"))
		assertEquals("band_pct", pick("Нейтрофилы палочкоядерные", "%"))
		assertEquals("cholesterol", pick("Холестерин***", "ммоль/л"))
		assertEquals("ft4", pick("Т4 – свободный", "пмоль/л"))
		assertEquals("urine_casts_hyaline", pickIn("Цилиндры гиалиновые", "ед/мкл", LabSpecimen.URINE))
		assertEquals("urine_casts_path", pickIn("Цилиндры негиалиновые", "ед/мкл", LabSpecimen.URINE))
		assertEquals("urine_rbc_unlysed", pickIn("Эритроциты нелизированные", "ед/мкл", LabSpecimen.URINE))
		assertEquals("urine_ph", pickIn("Реакция, pH", "", LabSpecimen.URINE))
	}

	@Test
	fun abbreviationsWithDot() {
		assertEquals("neut_abs", pick("Нейтрофилы абс.", "x10^9/л"))
		assertEquals("seg_abs", pick("Нейтрофилы сегмент. абс.", "x10^9/л"))
		assertEquals("band_abs", pick("Нейтрофилы палочк. абс.", "x10^9/л"))
		assertEquals("lymph_abs", pick("Лимфоциты абс.", "x10^9/л"))
		assertEquals("mch", pick("Средн. сод. гемоглобина в эр-те (MCH)", "пг"))
	}

	@Test
	fun otherWordingsOfUrineParameters() {
		assertEquals("urine_clarity", pickIn("Мутность", "", LabSpecimen.URINE, text = true))
		assertEquals("urine_sg", pickIn("Относительная плотность", "", LabSpecimen.URINE))
		assertEquals("urine_yeast", pickIn("Дрожжеподобные грибы", "", LabSpecimen.URINE, text = true))
		assertEquals("urine_atypical", pickIn("Атипичные клетки", "ед/мкл", LabSpecimen.URINE))
		assertEquals("urine_oxalate", pickIn("Кристаллы (оксалаты)", "ед/мкл", LabSpecimen.URINE))
		assertEquals("urine_oxalate", pickIn("Кристаллы оксалата кальция", "ед/мкл", LabSpecimen.URINE))
		assertEquals("urine_epith_renal", pickIn("Эпителиальные клетки почечных канальцев", "ед/мкл", LabSpecimen.URINE))
	}

	@Test
	fun swabMicroscopyAndPcr() {
		assertEquals(LabSpecimen.SWAB, LabSpecimen.detect("Лейкоциты, в п/з", "Уретра"))
		assertEquals("swab_wbc", pickIn("Лейкоциты, в п/з", "", LabSpecimen.SWAB, text = true))
		assertEquals("swab_epith", pickIn("Эпителий, в п/з", "", LabSpecimen.SWAB, text = true))
		assertEquals("swab_gonococci", pickIn("Гонококки", "", LabSpecimen.SWAB, text = true))
		assertEquals("pcr_ctr", pick("ДНК Chlamydia trachomatis, ГЭ/мл", "", LabSpecimen.UNKNOWN, text = true))
	}

	@Test
	fun differentWordsAreNotTheSameParameter() {
		// Слово, которого нет в написании, — другой показатель: не «Сегментоядерные нейтрофилы, %»
		assertTrue(LabNameMatch.byWords("Нейтрофилы сегмент. абс.", catalog).none { it.code == "seg_pct" })
		assertTrue(LabNameMatch.byWords("Т3 свободный", catalog).none { it.code == "ft4" })
		assertNull(pick("Комментарий по эритроцитам", ""))
	}

	/** Написания из бланков Инвитро, Гемотест, KDL, Хеликс, CMD (Россия, Беларусь, Казахстан). */
	@Test
	fun russianLabWordings() {
		assertEquals("cholesterol", pick("Холестерол общий", "ммоль/л"))
		assertEquals("hdl", pick("Холестерол-ЛПВП", "ммоль/л"))
		assertEquals("albumin", pick("Альбумин", "г/л"))
		assertEquals("spe_albumin", pick("Альбумин", "%"))
		assertEquals("spe_alpha1", pick("Альфа-1-глобулины", "%"))
		assertEquals("spe_alpha1", pick("Альфа1-глобулины", "%"))
		assertEquals("spe_alpha1", pick("Глобулины альфа-1", "%"))
		assertEquals("spe_gamma", pick("Гамма-глобулины", "%"))
		assertEquals("color_index", pick("Цветовой показатель", ""))
		assertEquals("retic_abs", pick("Ретикулоциты абс.", "x10^9/л"))
		assertEquals("glucose_2h", pick("Глюкоза через 2 часа", "ммоль/л"))
		assertEquals("pti", pick("Протромбиновый индекс", "%"))
		assertEquals("rfmk", pick("РФМК", "мг/100 мл"))
		assertEquals("cd4_pct", pick("Т-хелперы (CD3+CD4+)", "%"))
		assertEquals("cd4_abs", pick("CD4+ абс.", "кл/мкл"))
		assertEquals("ttg_iga", pick("Антитела к тканевой трансглутаминазе IgA", "Ед/мл"))
		assertEquals("anti_hbs", pick("Антитела к HBs-антигену", "мМЕ/мл"))
		assertEquals("lithium", pick("Литий", "ммоль/л"))
		assertEquals("valproate", pick("Вальпроевая кислота", "мкг/мл"))
		assertEquals("vitamin_d", pick("25-OH витамин D (25-гидроксикальциферол)", "нг/мл"))
		assertEquals("urea", pick("Мочевина", "ммоль/л"))
	}

	/** Моча по Нечипоренко, суточная моча, кал, эякулят: параметр того же материала. */
	@Test
	fun otherSpecimens() {
		assertEquals("nech_wbc", pickIn("Лейкоциты (по Нечипоренко)", "/мл", LabSpecimen.URINE))
		assertEquals("urine_amylase", pickIn("Диастаза", "Ед/л", LabSpecimen.URINE))
		assertEquals("urine_ph", pickIn("pH", "", LabSpecimen.URINE))
		assertEquals("urine_calcium", pickIn("Кальций", "ммоль/сут", LabSpecimen.URINE))
		assertEquals("stool_elastase", pickIn("Эластаза-1", "мкг/г", LabSpecimen.STOOL))
		assertEquals("stool_muscle", pickIn("Мышечные волокна", "", LabSpecimen.STOOL, text = true))
		assertEquals("stool_helminths", pickIn("Яйца гельминтов", "", LabSpecimen.STOOL, text = true))
		assertEquals("sperm_concentration", pickIn("Концентрация сперматозоидов", "млн/мл", LabSpecimen.SEMEN))
		assertEquals("semen_volume", pickIn("Объем эякулята", "мл", LabSpecimen.SEMEN))
		assertEquals("sperm_morphology", pickIn("Нормальные формы", "%", LabSpecimen.SEMEN))
		// Кальций в крови остаётся кальцием крови
		assertEquals("calcium", pick("Кальций", "ммоль/л"))
	}

	/** Газы крови: pH, pCO2 в мм рт. ст. и в кПа. */
	@Test
	fun bloodGases() {
		assertEquals("ph_blood", pick("pH", ""))
		assertEquals("pco2", pick("pCO2", "мм рт. ст."))
		assertEquals("pco2", pick("pCO2", "kPa"))
		assertEquals("base_excess", pick("BE(B)", "ммоль/л"))
		assertEquals("so2", pick("sO2", "%"))
	}

	/** Названия LOINC и бланков США, Великобритании, Германии. */
	@Test
	fun internationalWordings() {
		assertEquals("alt", pick("Alanine aminotransferase", "U/L"))
		assertEquals("ast", pick("Aspartate aminotransferase", "U/L"))
		assertEquals("bun", pick("BUN", "mg/dL"))
		assertEquals("bun", pick("Urea nitrogen", "mg/dL"))
		assertEquals("tsh", pick("Thyrotropin", "mIU/L"))
		assertEquals("vitamin_d", pick("25-Hydroxyvitamin D", "ng/mL"))
		assertEquals("esr", pick("Sed rate", "mm/h"))
		assertEquals("wbc", pick("Leukozyten", "10^9/l"))
		assertEquals("creatinine", pick("Kreatinin", "mg/dl"))
		assertEquals("uric_acid", pick("Harnsäure", "mg/dl"))
		assertEquals("total_protein", pick("Gesamteiweiß", "g/dl"))
		assertEquals("ggt", pick("Gamma-GT", "U/l"))
		assertEquals("ige_d1", pick("Dermatophagoides pteronyssinus IgE", "kU/L"))
		assertEquals("ttg_iga", pick("Tissue transglutaminase IgA", "U/mL"))
		assertEquals("kappa_free", pick("Kappa free", "mg/L"))
	}
}
