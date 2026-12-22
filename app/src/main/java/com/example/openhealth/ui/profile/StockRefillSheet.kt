@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.StockCalculator
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.AppTextField
import com.example.openhealth.ui.common.EditSheet
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.parseAmount
import com.example.openhealth.ui.common.rememberHaptics
import java.math.BigDecimal

/** Сколько прибавляют к полю быстрые кнопки: обычные размеры блистеров и упаковок. */
private val RefillSteps = listOf(5, 10, 20, 50)

/**
 * Пополнение остатка: сколько добавить — числом в поле, кнопкой «+» справа (по одному) или кнопками под полем. Каждая
 * кнопка прибавляет к числу в поле, а к остатку оно добавляется по «Добавить»; что получится — видно сразу.
 */
@Composable
internal fun StockRefillSheet(medication: Medication, onDismiss: () -> Unit, onAdd: (BigDecimal) -> Unit) {
	var text by rememberSaveable { mutableStateOf("") }
	val haptics = rememberHaptics()
	val unit = stringResource(doseUnitRes(medication.stockUnit))
	val amount = parseAmount(text)
	val valid = amount != null && amount.signum() > 0
	fun plus(step: Int) {
		haptics.tick()
		text = formatAmount((parseAmount(text) ?: BigDecimal.ZERO).add(BigDecimal(step)))
	}
	EditSheet(
		title = stringResource(R.string.stock_refill),
		saveLabel = stringResource(R.string.stock_refill_add),
		saveEnabled = valid,
		onDismiss = onDismiss,
		onSave = { amount?.let(onAdd) },
	) {
		Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
			Text(medication.name, style = MaterialTheme.typography.titleMedium)
			Text(
				stringResource(R.string.stock_refill_now, formatAmount(medication.stockAmount ?: BigDecimal.ZERO), unit),
				style = MaterialTheme.typography.bodyMedium,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)
		}
		Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
			AppTextField(
				value = text,
				onValueChange = { text = it },
				modifier = Modifier.weight(1f),
				placeholder = { Text(stringResource(R.string.stock_refill_amount)) },
				suffix = { Text(unit) },
				isError = text.isNotBlank() && amount == null,
				singleLine = true,
				keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
				keyboardActions = KeyboardActions(onDone = { if (valid) amount?.let(onAdd) }),
			)
			FilledTonalIconButton(onClick = { plus(1) }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(56.dp)) {
				Icon(ActionIcons.add, contentDescription = stringResource(R.string.stock_refill_one))
			}
		}
		Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
			RefillSteps.forEach { step ->
				FilledTonalButton(
					onClick = { plus(step) },
					shapes = ButtonDefaults.shapes(),
					contentPadding = PaddingValues(horizontal = 4.dp),
					modifier = Modifier.weight(1f),
				) { Text("+$step", maxLines = 1, softWrap = false) }
			}
		}
		// Строка есть всегда: окно не прыгает, когда появляется число
		Text(
			stringResource(R.string.stock_refill_result, formatAmount(StockCalculator.afterRefill(medication.stockAmount, amount ?: BigDecimal.ZERO)), unit),
			style = MaterialTheme.typography.titleMedium,
			color = if (valid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
		)
	}
}
