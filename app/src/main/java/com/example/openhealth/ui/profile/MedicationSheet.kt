@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.DoseUnit
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.MedicationForm
import com.example.openhealth.ui.common.DateField
import com.example.openhealth.ui.common.WizardDialog
import com.example.openhealth.ui.common.wizardSlide
import androidx.compose.animation.AnimatedContent
import com.example.openhealth.ui.common.HapticSwitch
import com.example.openhealth.ui.common.LocalImage
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.isOptionalAmount
import com.example.openhealth.ui.common.parseAmount
import com.example.openhealth.ui.common.removeImage
import com.example.openhealth.ui.common.storeImage
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.launch

private const val PAGES = 3

/**
 * Мастер препарата в три страницы: основное → заметки, срок годности и картинка → остаток.
 * Остаток: поля появляются, только если включено «Уведомлять о низком остатке»; на последней странице
 * можно пропустить остаток. Последняя страница может сразу перейти к созданию графика ([onSave] получает флаг).
 */
@Composable
fun MedicationSheet(existing: Medication?, onDismiss: () -> Unit, onSave: (Medication, Boolean) -> Unit) {
	val id = remember { existing?.id ?: UUID.randomUUID().toString() }
	val context = LocalContext.current
	val scope = rememberCoroutineScope()
	var page by rememberSaveable { mutableStateOf(0) }
	var name by remember { mutableStateOf(existing?.name.orEmpty()) }
	var form by remember { mutableStateOf(existing?.form ?: MedicationForm.TABLET) }
	var strength by remember { mutableStateOf(existing?.strength.orEmpty()) }
	var unit by remember { mutableStateOf(existing?.unit ?: DoseUnit.TABLET) }
	var note by remember { mutableStateOf(existing?.note.orEmpty()) }
	var expiryOn by remember { mutableStateOf(existing?.expiryDate != null) }
	var expiry by remember { mutableStateOf(existing?.expiryDate ?: LocalDate.now().plusYears(1)) }
	var imagePath by remember { mutableStateOf(existing?.imagePath) }
	var notify by remember { mutableStateOf(existing?.lowStockNotify ?: false) }
	var stock by remember { mutableStateOf(formatAmount(existing?.stockAmount)) }
	var stockUnit by remember { mutableStateOf(existing?.stockUnit ?: unit) }
	var threshold by remember { mutableStateOf(formatAmount(existing?.lowStockThreshold)) }
	var attempted by remember { mutableStateOf(false) }

	val picture = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
		if (uri != null) {
			scope.launch {
				val old = imagePath
				imagePath = storeImage(context, "medications", id, uri)
				removeImage(old)
			}
		}
	}

	val nameOk = name.isNotBlank()
	val amountsOk = isOptionalAmount(stock) && isOptionalAmount(threshold)

	/** Препарат из текущих полей. [skipStock] — остаток не ведётся. */
	fun build(skipStock: Boolean) = Medication(
		id = id,
		name = name.trim(),
		form = form,
		strength = strength.trim(),
		unit = unit,
		note = note.trim(),
		stockAmount = if (skipStock || !notify) null else parseAmount(stock),
		stockUnit = stockUnit,
		lowStockThreshold = if (skipStock || !notify) null else parseAmount(threshold),
		lowStockNotify = !skipStock && notify,
		expiryDate = if (expiryOn) expiry else null,
		imagePath = imagePath,
		createdAt = existing?.createdAt ?: 0,
	)

	/** Сохранение: при ошибке переходит на страницу с полем, где она. */
	fun save(skipStock: Boolean, withSchedule: Boolean) {
		when {
			!nameOk -> { attempted = true; page = 0 }
			!skipStock && notify && !amountsOk -> { attempted = true; page = 2 }
			else -> onSave(build(skipStock), withSchedule)
		}
	}

	WizardDialog(onDismiss) {
		Column(
			Modifier
				.navigationBarsPadding()
				.padding(horizontal = 24.dp)
				.padding(bottom = 16.dp)
				.verticalScroll(rememberScrollState()),
			verticalArrangement = Arrangement.spacedBy(16.dp),
		) {
			Text(stringResource(if (existing == null) R.string.medication_new else R.string.medication_edit), style = MaterialTheme.typography.headlineSmall)
			Text(
				stringResource(R.string.wizard_step, page + 1, PAGES) + " · " + stringResource(pageTitle(page)),
				style = MaterialTheme.typography.labelLarge,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)

			AnimatedContent(targetState = page, transitionSpec = wizardSlide(), label = "wizard page") { shownPage ->
				Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
			when (shownPage) {
				0 -> {
					OutlinedTextField(
						value = name,
						onValueChange = { name = it },
						singleLine = true,
						label = { Text(stringResource(R.string.name)) },
						isError = attempted && !nameOk,
						supportingText = if (attempted && !nameOk) ({ Text(stringResource(R.string.error_name_empty)) }) else null,
						modifier = Modifier.fillMaxWidth(),
					)
					Text(stringResource(R.string.medication_form), style = MaterialTheme.typography.labelLarge)
					FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
						MedicationForm.entries.forEach { option ->
							FilterChip(selected = option == form, onClick = { form = option }, label = { Text(stringResource(formLabel(option))) })
						}
					}
					OutlinedTextField(
						value = strength,
						onValueChange = { strength = it },
						singleLine = true,
						label = { Text(stringResource(R.string.medication_strength)) },
						modifier = Modifier.fillMaxWidth(),
					)
					Text(stringResource(R.string.medication_unit), style = MaterialTheme.typography.labelLarge)
					DoseUnitChips(selected = unit, onSelect = { unit = it })
				}
				1 -> {
					OutlinedTextField(
						value = note,
						onValueChange = { note = it },
						label = { Text(stringResource(R.string.note)) },
						modifier = Modifier.fillMaxWidth(),
					)
					Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
						Text(stringResource(R.string.med_expiry_enable), modifier = Modifier.weight(1f))
						HapticSwitch(checked = expiryOn, onCheckedChange = { expiryOn = it })
					}
					if (expiryOn) {
						DateField(stringResource(R.string.med_expiry), expiry, onChange = { expiry = it }, modifier = Modifier.fillMaxWidth())
					}
					Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
						LocalImage(imagePath, 64.dp) {
							Icon(formIcon(form), contentDescription = null, modifier = Modifier.size(32.dp))
						}
						OutlinedButton(shapes = ButtonDefaults.shapes(), onClick = { picture.launch("image/*") }) {
							Text(stringResource(R.string.med_photo_pick))
						}
						if (imagePath != null) {
							TextButton(shapes = ButtonDefaults.shapes(), onClick = {
								scope.launch {
									val old = imagePath
									imagePath = null
									removeImage(old)
								}
							}) {
								Icon(Icons.Default.Delete, contentDescription = null)
								Text(stringResource(R.string.med_photo_remove))
							}
						}
					}
				}
				else -> {
					Text(stringResource(R.string.med_stock_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
					Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
						Text(stringResource(R.string.medication_low_notify), modifier = Modifier.weight(1f))
						HapticSwitch(checked = notify, onCheckedChange = { notify = it })
					}
					// Поля остатка — только когда уведомление включено
					if (notify) {
						Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
							OutlinedTextField(
								value = stock,
								onValueChange = { stock = it },
								singleLine = true,
								label = { Text(stringResource(R.string.medication_stock)) },
								keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
								isError = attempted && !isOptionalAmount(stock),
								modifier = Modifier.weight(1f),
							)
							OutlinedTextField(
								value = threshold,
								onValueChange = { threshold = it },
								singleLine = true,
								label = { Text(stringResource(R.string.medication_threshold)) },
								keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
								isError = attempted && !isOptionalAmount(threshold),
								modifier = Modifier.weight(1f),
							)
						}
						Text(stringResource(R.string.medication_stock_unit), style = MaterialTheme.typography.labelLarge)
						DoseUnitChips(selected = stockUnit, onSelect = { stockUnit = it })
					}
				}
			}

			}
			}
			// Навигация мастера
			Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
				if (page > 0) {
					TextButton(shapes = ButtonDefaults.shapes(), onClick = { page-- }) { Text(stringResource(R.string.back)) }
				}
				Spacer(Modifier.weight(1f))
				if (page < PAGES - 1) {
					Button(shapes = ButtonDefaults.shapes(), onClick = { page++ }, enabled = page != 0 || nameOk) {
						Text(stringResource(R.string.next_step))
					}
				} else {
					TextButton(shapes = ButtonDefaults.shapes(), onClick = { save(skipStock = true, withSchedule = false) }) {
						Text(stringResource(R.string.med_skip_stock))
					}
					Spacer(Modifier.size(8.dp))
					Button(shapes = ButtonDefaults.shapes(), onClick = { save(skipStock = false, withSchedule = false) }) {
						Text(stringResource(R.string.save))
					}
				}
			}
			if (page == PAGES - 1) {
				OutlinedButton(shapes = ButtonDefaults.shapes(), onClick = { save(skipStock = false, withSchedule = true) }, modifier = Modifier.fillMaxWidth()) {
					Text(stringResource(R.string.med_save_with_schedule))
				}
			}
		}
	}
}

private fun pageTitle(page: Int): Int = when (page) {
	0 -> R.string.med_page_basic
	1 -> R.string.med_page_note
	else -> R.string.med_page_stock
}
