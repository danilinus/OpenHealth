@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Medication
import com.example.openhealth.ui.common.AppTextField
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import com.example.openhealth.ui.common.CornerTrash
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.DoseUnit
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.MedicationForm
import com.example.openhealth.ui.common.DateField
import com.example.openhealth.ui.common.FormScreen
import com.example.openhealth.ui.common.FormSection
import com.example.openhealth.ui.common.HorizontalNumberWheel
import com.example.openhealth.ui.common.MedicationIcon
import com.example.openhealth.ui.common.MedicationFormIcon
import com.example.openhealth.ui.common.SwitchLine
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.isOptionalAmount
import com.example.openhealth.ui.common.parseAmount
import com.example.openhealth.ui.common.rememberDirty
import com.example.openhealth.ui.common.releaseImage
import com.example.openhealth.ui.common.storeImage
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.launch

/** Единица приёма, которая обычно подходит к форме препарата: подставляется, пока пользователь не выбрал свою. */
internal fun defaultUnit(form: MedicationForm): DoseUnit = when (form) {
	MedicationForm.TABLET -> DoseUnit.TABLET
	MedicationForm.CAPSULE -> DoseUnit.CAPSULE
	MedicationForm.DROP -> DoseUnit.DROP
	MedicationForm.INJECTION -> DoseUnit.AMPOULE
	MedicationForm.SYRUP -> DoseUnit.ML
	MedicationForm.POWDER -> DoseUnit.SACHET
	MedicationForm.OINTMENT, MedicationForm.CREAM, MedicationForm.GEL, MedicationForm.SHAMPOO -> DoseUnit.APPLICATION
	MedicationForm.SERUM -> DoseUnit.DROP
	MedicationForm.LOZENGE, MedicationForm.SUPPOSITORY -> DoseUnit.PIECE
	MedicationForm.SPRAY, MedicationForm.INHALER -> DoseUnit.PUFF
	MedicationForm.PATCH, MedicationForm.OTHER -> DoseUnit.PIECE
}

/**
 * Форма препарата на одном экране: название, форма и единица, остаток (по желанию — с уведомлением о низком
 * остатке), срок годности, картинка и заметка. Остаток ведётся в единицах приёма: приём списывает ровно свою дозу.
 * Для нового препарата есть «Сохранить и назначить приём» — сразу открывается график ([onSave] получает флаг).
 */
@Composable
fun MedicationSheet(
	existing: Medication?,
	onDismiss: () -> Unit,
	onSave: (Medication, Boolean) -> Unit,
	/** Картинки других препаратов и наборов анализов: их файлы не удаляются, когда препарат от них отказывается. */
	usedElsewhere: Collection<String> = emptyList(),
) {
	val id = remember { existing?.id ?: UUID.randomUUID().toString() }
	val context = LocalContext.current
	val scope = rememberCoroutineScope()
	var name by remember { mutableStateOf(existing?.name.orEmpty()) }
	var form by remember { mutableStateOf(existing?.form ?: MedicationForm.TABLET) }
	// Единица приёма следует за формой (табл., капс., применение…); у существующего препарата без смены формы остаётся прежней
	val unit = if (existing != null && form == existing.form) existing.unit else defaultUnit(form)
	var note by remember { mutableStateOf(existing?.note.orEmpty()) }
	var expiryOn by remember { mutableStateOf(existing?.expiryDate != null) }
	var expiry by remember { mutableStateOf(existing?.expiryDate ?: LocalDate.now().plusYears(1)) }
	var imagePath by remember { mutableStateOf(existing?.imagePath) }
	var trackStock by remember { mutableStateOf(existing?.stockAmount != null) }
	var stock by remember { mutableStateOf(formatAmount(existing?.stockAmount)) }
	var notify by remember { mutableStateOf(existing?.lowStockNotify ?: false) }
	var threshold by remember { mutableStateOf(formatAmount(existing?.lowStockThreshold)) }
	var lowDays by remember { mutableStateOf(existing?.lowStockDays?.toString() ?: "3") }
	var daysOn by remember { mutableStateOf(existing?.lowStockDays != null) }
	var attempted by remember { mutableStateOf(false) }
	// «Дополнительно» раскрыто сразу, если там уже что-то заполнено
	var advanced by remember {
		mutableStateOf(existing != null && (existing.stockAmount != null || existing.expiryDate != null || existing.note.isNotBlank()))
	}
	val nameFocus = remember { FocusRequester() }
	LaunchedEffect(Unit) { if (existing == null) nameFocus.requestFocus() }

	val picture = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
		if (uri != null) {
			scope.launch {
				val old = imagePath
				imagePath = storeImage(context, "medications", id, uri)
				// прежний файл удаляем, только если это не сохранённая картинка препарата: её удалит сохранение
				if (old != existing?.imagePath) releaseImage(old, usedElsewhere)
			}
		}
	}

	val nameOk = name.isNotBlank()
	val stockValue = parseAmount(stock)
	val stockOk = !trackStock || stockValue != null
	val thresholdValue = parseAmount(threshold)
	val daysValue = lowDays.trim().toIntOrNull()?.takeIf { daysOn && it > 0 }
	// Нужно хотя бы одно условие — по остатку или по дням; пустое поле не ошибка, если заполнено другое
	val thresholdOk = !trackStock || !notify ||
		((thresholdValue != null || daysValue != null) && (threshold.isBlank() || thresholdValue != null) && (!daysOn || daysValue != null))

	fun build() = Medication(
		id = id,
		name = name.trim(),
		form = form,
		strength = existing?.strength.orEmpty(),
		unit = unit,
		note = note.trim(),
		stockAmount = stockValue.takeIf { trackStock },
		stockUnit = unit,
		lowStockThreshold = thresholdValue.takeIf { trackStock && notify },
		lowStockNotify = trackStock && notify,
		lowStockDays = daysValue.takeIf { trackStock && notify },
		expiryDate = if (expiryOn) expiry else null,
		imagePath = imagePath,
		createdAt = existing?.createdAt ?: 0,
	)

	fun save(withSchedule: Boolean) {
		if (!nameOk || !stockOk || !thresholdOk) {
			attempted = true
			return
		}
		if (existing?.imagePath != null && existing.imagePath != imagePath) scope.launch { releaseImage(existing.imagePath, usedElsewhere) }
		onSave(build(), withSchedule)
	}

	FormScreen(
		title = stringResource(if (existing == null) R.string.medication_new else R.string.medication_edit),
		onDismiss = {
			// несохранённая новая картинка не нужна
			if (imagePath != existing?.imagePath) scope.launch { releaseImage(imagePath, usedElsewhere) }
			onDismiss()
		},
		onSave = { save(withSchedule = false) },
		dirty = rememberDirty(name, form, note, expiryOn, expiry, imagePath, trackStock, stock, notify, threshold, lowDays, daysOn),
	) {
		// Картинка препарата по центру: касание выбирает своё изображение, корзина справа сверху удаляет его
		Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
			Box {
				MedicationIcon(
					Medication(id = id, name = name, form = form, imagePath = imagePath),
					Modifier.clip(CircleShape).clickable(onClickLabel = stringResource(R.string.med_photo_pick)) { picture.launch("image/*") },
					size = 112.dp,
				)
				if (imagePath != null) {
					CornerTrash(
						description = stringResource(R.string.med_photo_remove),
						onClick = {
							val old = imagePath
							imagePath = null
							if (old != existing?.imagePath) scope.launch { releaseImage(old, usedElsewhere) }
						},
						modifier = Modifier.align(Alignment.TopEnd),
					)
				}
			}
		}
		AppTextField(
			value = name,
			onValueChange = { name = it },
			singleLine = true,
			icon = Icons.Rounded.Medication,
			label = { Text(stringResource(R.string.name)) },
			isError = attempted && !nameOk,
			supportingText = if (attempted && !nameOk) ({ Text(stringResource(R.string.error_name_empty)) }) else null,
			keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
			modifier = Modifier.fillMaxWidth().focusRequester(nameFocus),
		)
		FormSection(stringResource(R.string.medication_form)) {
			ChipRow {
				MedicationForm.entries.forEach { option ->
					FilterChip(
						selected = option == form,
						onClick = { form = option },
						label = { Text(stringResource(formLabel(option))) },
						leadingIcon = { MedicationFormIcon(option, size = FilterChipDefaults.IconSize) },
					)
				}
			}
		}
		TextButton(shapes = ButtonDefaults.shapes(), onClick = { advanced = !advanced }, modifier = Modifier.fillMaxWidth()) {
			Text(stringResource(R.string.med_page_note), modifier = Modifier.weight(1f))
			Icon(if (advanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
		}
		AnimatedVisibility(visible = advanced) {
			Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
				FormSection(stringResource(R.string.med_page_stock)) {
					SwitchLine(
						title = stringResource(R.string.med_track_stock),
						supporting = stringResource(R.string.med_track_stock_hint),
						checked = trackStock,
						onCheckedChange = { trackStock = it },
					)
					if (trackStock) {
						val unitLabel = stringResource(doseUnitRes(unit))
						AppTextField(
							value = stock,
							onValueChange = { stock = it },
							singleLine = true,
							icon = Icons.Rounded.Inventory2,
							label = { Text(stringResource(R.string.medication_stock)) },
							suffix = { Text(unitLabel) },
							keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
							isError = attempted && !stockOk,
							supportingText = if (attempted && !stockOk) ({ Text(stringResource(R.string.error_amount)) }) else null,
							modifier = Modifier.fillMaxWidth(),
						)
						SwitchLine(title = stringResource(R.string.medication_low_notify), checked = notify, onCheckedChange = { notify = it })
						if (notify) {
							AppTextField(
								value = threshold,
								onValueChange = { threshold = it },
								singleLine = true,
								icon = Icons.Rounded.NotificationsActive,
								label = { Text(stringResource(R.string.medication_threshold)) },
								suffix = { Text(unitLabel) },
								keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
								isError = attempted && !thresholdOk,
								supportingText = if (attempted && !thresholdOk) ({ Text(stringResource(R.string.error_amount)) }) else null,
								modifier = Modifier.fillMaxWidth(),
							)
							SwitchLine(title = stringResource(R.string.medication_low_days_on), checked = daysOn, onCheckedChange = { daysOn = it })
							if (daysOn) HorizontalNumberWheel(stringResource(R.string.medication_low_days), lowDays, { lowDays = it }, 1..120)
						}
					}
				}
				FormSection(stringResource(R.string.med_expiry)) {
					SwitchLine(title = stringResource(R.string.med_expiry_enable), checked = expiryOn, onCheckedChange = { expiryOn = it })
					if (expiryOn) {
						DateField(stringResource(R.string.med_expiry), expiry, onChange = { expiry = it }, modifier = Modifier.fillMaxWidth())
					}
				}
				AppTextField(
					value = note,
					onValueChange = { note = it },
					icon = Icons.Rounded.EditNote,
					label = { Text(stringResource(R.string.note)) },
					keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
					modifier = Modifier.fillMaxWidth(),
				)
			}
		}
		if (existing == null) {
			OutlinedButton(shapes = ButtonDefaults.shapes(), onClick = { save(withSchedule = true) }, modifier = Modifier.fillMaxWidth()) {
				Text(stringResource(R.string.med_save_with_schedule))
			}
		}
	}
}

/** Ряд чипов с горизонтальной прокруткой: длинный список вариантов занимает одну строку. */
@Composable
internal fun ChipRow(content: @Composable () -> Unit) {
	Row(
		Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
		horizontalArrangement = Arrangement.spacedBy(8.dp),
	) { content() }
}
