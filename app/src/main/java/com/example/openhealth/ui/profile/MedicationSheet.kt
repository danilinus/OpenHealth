@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.MedicationForm
import com.example.openhealth.ui.common.EditSheet
import com.example.openhealth.ui.common.HapticSwitch
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.isOptionalAmount
import com.example.openhealth.ui.common.parseAmount
import com.example.openhealth.ui.common.rememberDirty
import java.util.UUID

/** Лист препарата: создание и правка. Остаток и порог необязательны. */
@Composable
fun MedicationSheet(existing: Medication?, onDismiss: () -> Unit, onSave: (Medication) -> Unit) {
	val id = remember { existing?.id ?: UUID.randomUUID().toString() }
	var name by remember { mutableStateOf(existing?.name.orEmpty()) }
	var form by remember { mutableStateOf(existing?.form ?: MedicationForm.TABLET) }
	var strength by remember { mutableStateOf(existing?.strength.orEmpty()) }
	var unit by remember { mutableStateOf(existing?.unit.orEmpty()) }
	var stock by remember { mutableStateOf(formatAmount(existing?.stockAmount)) }
	var stockUnit by remember { mutableStateOf(existing?.stockUnit.orEmpty()) }
	var threshold by remember { mutableStateOf(formatAmount(existing?.lowStockThreshold)) }
	var lowStockNotify by remember { mutableStateOf(existing?.lowStockNotify ?: false) }
	var note by remember { mutableStateOf(existing?.note.orEmpty()) }
	var attempted by remember { mutableStateOf(false) }

	val nameError = name.isBlank()
	val amountsValid = isOptionalAmount(stock) && isOptionalAmount(threshold)

	EditSheet(
		title = stringResource(if (existing == null) R.string.medication_new else R.string.medication_edit),
		saveLabel = stringResource(R.string.save),
		saveEnabled = true,
		onDismiss = onDismiss,
		onSave = {
			if (nameError || !amountsValid) {
				attempted = true
			} else {
				onSave(
					Medication(
						id = id,
						name = name.trim(),
						form = form,
						strength = strength.trim(),
						unit = unit.trim(),
						note = note.trim(),
						stockAmount = parseAmount(stock),
						stockUnit = stockUnit.trim(),
						lowStockThreshold = parseAmount(threshold),
						lowStockNotify = lowStockNotify,
						createdAt = existing?.createdAt ?: 0,
					),
				)
			}
		},
		dirty = rememberDirty(name, form, strength, unit, stock, stockUnit, threshold, lowStockNotify, note),
	) {
		OutlinedTextField(
			value = name,
			onValueChange = { name = it },
			singleLine = true,
			label = { Text(stringResource(R.string.name)) },
			isError = attempted && nameError,
			supportingText = if (attempted && nameError) ({ Text(stringResource(R.string.error_name_empty)) }) else null,
			modifier = Modifier.fillMaxWidth(),
		)
		Text(stringResource(R.string.medication_form), style = MaterialTheme.typography.labelLarge)
		FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
			MedicationForm.entries.forEach { option ->
				FilterChip(
					selected = option == form,
					onClick = { form = option },
					label = { Text(stringResource(formLabel(option))) },
				)
			}
		}
		OutlinedTextField(
			value = strength,
			onValueChange = { strength = it },
			singleLine = true,
			label = { Text(stringResource(R.string.medication_strength)) },
			modifier = Modifier.fillMaxWidth(),
		)
		OutlinedTextField(
			value = unit,
			onValueChange = { unit = it },
			singleLine = true,
			label = { Text(stringResource(R.string.medication_unit)) },
			modifier = Modifier.fillMaxWidth(),
		)
		OutlinedTextField(
			value = stock,
			onValueChange = { stock = it },
			singleLine = true,
			label = { Text(stringResource(R.string.medication_stock)) },
			keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
			isError = attempted && !isOptionalAmount(stock),
			supportingText = if (attempted && !isOptionalAmount(stock)) ({ Text(stringResource(R.string.error_amount)) }) else null,
			modifier = Modifier.fillMaxWidth(),
		)
		OutlinedTextField(
			value = stockUnit,
			onValueChange = { stockUnit = it },
			singleLine = true,
			label = { Text(stringResource(R.string.medication_stock_unit)) },
			modifier = Modifier.fillMaxWidth(),
		)
		OutlinedTextField(
			value = threshold,
			onValueChange = { threshold = it },
			singleLine = true,
			label = { Text(stringResource(R.string.medication_threshold)) },
			keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
			isError = attempted && !isOptionalAmount(threshold),
			supportingText = if (attempted && !isOptionalAmount(threshold)) ({ Text(stringResource(R.string.error_amount)) }) else null,
			modifier = Modifier.fillMaxWidth(),
		)
		Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
			Text(stringResource(R.string.medication_low_notify), modifier = Modifier.weight(1f))
			HapticSwitch(checked = lowStockNotify, onCheckedChange = { lowStockNotify = it })
		}
		OutlinedTextField(
			value = note,
			onValueChange = { note = it },
			label = { Text(stringResource(R.string.note)) },
			modifier = Modifier.fillMaxWidth(),
		)
	}
}
