package com.example.openhealth.domain

/** Какими единицами можно задать дозу графика препарата. */
object DoseUnitOptions {
	/** Формы, у которых доза всегда в штуках своей формы: таблетки, капсулы, пастилки. */
	private val fixedForms = setOf(MedicationForm.TABLET, MedicationForm.CAPSULE, MedicationForm.LOZENGE)

	/**
	 * Единицы дозы для препарата формы [form] с единицей по умолчанию [unit]: сама [unit] и «применение».
	 * У таблеток, капсул и пастилок, а также у форм, где [unit] уже «применение» (мазь, крем, гель), выбора нет.
	 */
	fun options(form: MedicationForm, unit: DoseUnit): List<DoseUnit> =
		if (form in fixedForms) listOf(unit) else listOf(unit, DoseUnit.APPLICATION).distinct()

	/** Списывает ли приём по графику с единицей [scheduleUnit] остаток препарата, который ведётся в [stockUnit]. */
	fun countsAgainstStock(scheduleUnit: DoseUnit, stockUnit: DoseUnit): Boolean = scheduleUnit == stockUnit
}
