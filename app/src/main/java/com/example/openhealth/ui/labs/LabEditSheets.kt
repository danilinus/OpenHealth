@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.labs

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.LabPanel
import com.example.openhealth.domain.LabTrends
import com.example.openhealth.domain.LabValue
import com.example.openhealth.ui.common.DateField
import com.example.openhealth.ui.common.EditSheet
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.rememberDirty
import java.time.LocalDate
import java.util.UUID

/** Лист набора анализов: создание ([initial] = `null`) или правка. Значения добавляются отдельно. */
@Composable
internal fun PanelEditSheet(initial: LabPanel?, onDismiss: () -> Unit, onSave: (LabPanel) -> Unit) {
	var name by remember { mutableStateOf(initial?.name.orEmpty()) }
	var date by remember { mutableStateOf(initial?.date ?: LocalDate.now()) }
	var laboratory by remember { mutableStateOf(initial?.laboratory.orEmpty()) }
	var note by remember { mutableStateOf(initial?.note.orEmpty()) }
	EditSheet(
		title = stringResource(if (initial == null) R.string.labs_panel_new else R.string.labs_panel_edit),
		saveLabel = stringResource(R.string.save),
		saveEnabled = name.isNotBlank(),
		onDismiss = onDismiss,
		onSave = {
			val now = System.currentTimeMillis()
			onSave(
				LabPanel(
					id = initial?.id ?: UUID.randomUUID().toString(),
					date = date,
					name = name.trim(),
					laboratory = laboratory.trim(),
					note = note.trim(),
					createdAt = initial?.createdAt ?: now,
					updatedAt = now,
				),
			)
		},
		dirty = rememberDirty(name, date, laboratory, note),
	) {
		OutlinedTextField(
			value = name,
			onValueChange = { name = it },
			singleLine = true,
			label = { Text(stringResource(R.string.labs_panel_name)) },
			modifier = Modifier.fillMaxWidth(),
		)
		DateField(
			label = stringResource(R.string.labs_date),
			value = date,
			onChange = { date = it },
			modifier = Modifier.fillMaxWidth(),
		)
		OutlinedTextField(
			value = laboratory,
			onValueChange = { laboratory = it },
			singleLine = true,
			label = { Text(stringResource(R.string.labs_laboratory)) },
			modifier = Modifier.fillMaxWidth(),
		)
		OutlinedTextField(
			value = note,
			onValueChange = { note = it },
			minLines = 2,
			label = { Text(stringResource(R.string.note)) },
			modifier = Modifier.fillMaxWidth(),
		)
	}
}

/**
 * Лист значения параметра: название, результат, единица и границы референса (необязательные).
 * Для нового значения сверху — параметры, которые уже вводились: выбор подставляет их единицу и норму.
 * «Ещё» сохраняет значение и сразу открывает следующее для того же набора.
 */
@Composable
internal fun ValueEditSheet(
	panelId: String,
	initial: LabValue?,
	knownValues: List<LabValue>,
	/** Справочник норм профиля: подсказывает параметры, их единицы и нормы, если параметр ещё не вводился. */
	references: com.example.openhealth.domain.ReferenceBook = com.example.openhealth.domain.ReferenceBook(),
	onDismiss: () -> Unit,
	/** Сохранить значение; `more` — сразу открыть ввод следующего значения этого набора. */
	onSave: (LabValue, more: Boolean) -> Unit,
) {
	// Сначала то, что уже вводилось, затем параметры справочника
	val knownNames = remember(knownValues, references) {
		val entered = LabTrends.parameterNames(knownValues)
		entered + references.labs.map { it.name }.filter { name -> entered.none { it.equals(name.trim(), ignoreCase = true) } }
	}
	// Последнее значение каждого параметра: из него подставляются единица и границы нормы
	val lastByName = remember(knownValues) {
		knownValues.sortedBy { it.updatedAt }.associateBy { it.parameterName.trim().lowercase() }
	}
	var name by remember { mutableStateOf(initial?.parameterName.orEmpty()) }
	val nameFocus = remember { FocusRequester() }
	LaunchedEffect(Unit) { if (initial == null) nameFocus.requestFocus() }
	var value by remember { mutableStateOf(initial?.value?.let { formatAmount(it) }.orEmpty()) }
	var unit by remember { mutableStateOf(initial?.unit.orEmpty()) }
	var refMin by remember { mutableStateOf(formatAmount(initial?.refMin)) }
	var refMax by remember { mutableStateOf(formatAmount(initial?.refMax)) }

	val parsedValue = value.toLabAmount()
	val parsedMin = refMin.toLabAmount()
	val parsedMax = refMax.toLabAmount()
	val minOk = refMin.isBlank() || parsedMin != null
	val maxOk = refMax.isBlank() || parsedMax != null
	val orderOk = parsedMin == null || parsedMax == null || parsedMin <= parsedMax

	fun build(): LabValue? {
		val result = parsedValue ?: return null
		val now = System.currentTimeMillis()
		return LabValue(
			id = initial?.id ?: UUID.randomUUID().toString(),
			panelId = panelId,
			parameterName = name.trim(),
			value = result,
			unit = unit.trim(),
			refMin = parsedMin,
			refMax = parsedMax,
			createdAt = initial?.createdAt ?: now,
			updatedAt = now,
		)
	}

	fun pick(known: String) {
		name = known
		val last = lastByName[known.trim().lowercase()]
		if (last != null) {
			if (unit.isBlank()) unit = last.unit
			if (refMin.isBlank()) refMin = formatAmount(last.refMin)
			if (refMax.isBlank()) refMax = formatAmount(last.refMax)
		} else {
			references.lab(known)?.let { ref ->
				if (unit.isBlank()) unit = ref.unit
				if (refMin.isBlank()) refMin = formatAmount(ref.zones.green.min)
				if (refMax.isBlank()) refMax = formatAmount(ref.zones.green.max)
			}
		}
	}

	EditSheet(
		title = stringResource(if (initial == null) R.string.labs_value_new else R.string.labs_value_edit),
		saveLabel = stringResource(R.string.save),
		saveEnabled = name.isNotBlank() && parsedValue != null && minOk && maxOk && orderOk,
		onDismiss = onDismiss,
		onSave = { build()?.let { onSave(it, false) } },
		dirty = rememberDirty(name, value, unit, refMin, refMax),
		extraAction = if (initial != null) null else stringResource(R.string.labs_save_more) to { build()?.let { onSave(it, true) } },
	) {
		val typed = name.trim().lowercase()
		val suggestions = knownNames.filter { typed.isEmpty() || (it.lowercase().contains(typed) && it.lowercase() != typed) }
		if (initial == null && suggestions.isNotEmpty()) {
			Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
				suggestions.forEach { known ->
					SuggestionChip(onClick = { pick(known) }, label = { Text(known) })
					Spacer(Modifier.width(8.dp))
				}
			}
		}
		OutlinedTextField(
			value = name,
			onValueChange = { name = it },
			singleLine = true,
			label = { Text(stringResource(R.string.labs_param)) },
			modifier = Modifier.fillMaxWidth().focusRequester(nameFocus),
		)
		Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
			OutlinedTextField(
				value = value,
				onValueChange = { value = it },
				singleLine = true,
				isError = value.isNotBlank() && parsedValue == null,
				supportingText = if (value.isNotBlank() && parsedValue == null) ({ Text(stringResource(R.string.error_number)) }) else null,
				keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
				label = { Text(stringResource(R.string.labs_value)) },
				modifier = Modifier.weight(1f),
			)
			OutlinedTextField(
				value = unit,
				onValueChange = { unit = it },
				singleLine = true,
				label = { Text(stringResource(R.string.labs_unit)) },
				modifier = Modifier.weight(1f),
			)
		}
		Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
			OutlinedTextField(
				value = refMin,
				onValueChange = { refMin = it },
				singleLine = true,
				isError = !minOk || !orderOk,
				keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
				label = { Text(stringResource(R.string.labs_ref_min)) },
				modifier = Modifier.weight(1f),
			)
			OutlinedTextField(
				value = refMax,
				onValueChange = { refMax = it },
				singleLine = true,
				isError = !maxOk || !orderOk,
				supportingText = if (!orderOk) ({ Text(stringResource(R.string.labs_ref_error)) }) else null,
				keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
				label = { Text(stringResource(R.string.labs_ref_max)) },
				modifier = Modifier.weight(1f),
			)
		}
	}
}
