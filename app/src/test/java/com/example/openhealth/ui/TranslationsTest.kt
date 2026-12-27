package com.example.openhealth.ui

import com.example.openhealth.data.CatalogCodec
import com.example.openhealth.domain.BuiltinRecordTypes
import com.example.openhealth.domain.LabUnits
import com.example.openhealth.domain.UnitText
import com.example.openhealth.ui.common.hasBuiltinText
import com.example.openhealth.ui.settings.AppLanguages
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Полнота перевода: ни одна строка не забыта, подстановки те же, встроенные виды и единицы переводятся. */
class TranslationsTest {
	private val res = File("src/main/res")
	private val cyrillic = Regex("[а-яА-ЯёЁ]")
	private val argument = Regex("%(?:\\d\\$)?[sd%]")
	private val others = AppLanguages - "ru"

	/** Английский — язык по умолчанию: он в `values`. */
	private fun folder(language: String) = File(res, if (language == "en") "values" else "values-$language")

	private fun elements(file: File): List<Element> {
		val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement.childNodes
		return (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }
	}

	private fun Element.items(): List<Element> = getElementsByTagName("item").let { n -> (0 until n.length).map { n.item(it) as Element } }

	/** Тексты по ключам; у множественных форм и списков ключ — «имя#форма». */
	private fun texts(language: String): Map<String, String> = elements(File(folder(language), "strings.xml")).flatMap { e ->
		val name = e.getAttribute("name")
		when (e.tagName) {
			"plurals" -> e.items().map { "$name#${it.getAttribute("quantity")}" to it.textContent }
			"string-array" -> e.items().mapIndexed { i, item -> "$name#$i" to item.textContent }
			else -> listOf(name to e.textContent)
		}
	}.toMap()

	private val forms = Regex("#(few|many)$")

	@Test
	fun everyLanguageHasEveryString() {
		val expected = texts("ru").keys.filterNot(forms::containsMatchIn).toSet()
		others.forEach { language -> assertEquals(expected, texts(language).keys.filterNot(forms::containsMatchIn).toSet(), language) }
	}

	@Test
	fun argumentsMatchAndNothingIsLeftInRussian() {
		val russian = texts("ru")
		fun arguments(text: String) = argument.findAll(text).map { it.value }.sorted().toList()
		others.forEach { language ->
			texts(language).forEach { (key, text) ->
				val original = russian[key] ?: russian.getValue(key.replace(forms, "#other"))
				assertEquals(arguments(original), arguments(text), "$language $key")
				assertTrue(text.isNotBlank(), "$language $key")
				assertFalse(cyrillic.containsMatchIn(text), "$language $key: $text")
			}
		}
	}

	@Test
	fun languageListsAgree() {
		val config = elements(File(res, "xml/locales_config.xml")).map { it.getAttribute("android:name") }
		assertEquals(AppLanguages, config)
		val folders = res.listFiles().orEmpty().filter { it.name.startsWith("values") && File(it, "strings.xml").exists() }.map { it.name }.toSet()
		assertEquals(AppLanguages.map { folder(it).name }.toSet(), folders)
		val gradle = Regex("localeFilters \\+= listOf\\((.*?)\\)").find(File("build.gradle.kts").readText())!!.groupValues[1]
		assertEquals(AppLanguages, gradle.split(",").map { it.trim(' ', '"') })
	}

	@Test
	fun builtinRecordTypesAreTranslated() {
		// Международные обозначения («SpO₂», «VO₂ max») одинаковы на всех языках
		fun translated(text: String) = hasBuiltinText(text) || !cyrillic.containsMatchIn(text)
		BuiltinRecordTypes.templates.forEach { type ->
			assertTrue(translated(type.name), type.name)
			type.fields.forEach { field ->
				assertTrue(translated(field.label), "${type.name}: ${field.label}")
				field.unit?.let { assertTrue(hasBuiltinText(it) || !cyrillic.containsMatchIn(UnitText.latin(it)), "${type.name}: $it") }
			}
		}
	}

	@Test
	fun labUnitsAreShownInLatinAndStoredAsBefore() {
		val catalog = CatalogCodec.decode(File("../catalog/references.json").readText())!!
		val units = (LabUnits.all.map { it.symbol } + catalog.labs.flatMap { listOf(it.unit) + it.units.keys }).filter { it.isNotBlank() }.distinct()
		units.forEach { assertFalse(cyrillic.containsMatchIn(UnitText.latin(it)), it) }
		// Одинаковая латинская запись у двух разных единиц подменила бы одну другой при сохранении
		val clashes = units.groupBy(UnitText::latin).values.filter { same -> same.any { !LabUnits.same(it, same.first()) } }
		assertEquals(emptyList(), clashes)
		units.forEach { unit ->
			assertTrue(LabUnits.same(unit, UnitText.stored(UnitText.display(unit, russian = false), units, russian = false)), unit)
			assertEquals(unit, UnitText.display(unit, russian = true))
		}
	}
}
