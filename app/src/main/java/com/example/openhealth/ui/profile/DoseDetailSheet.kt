@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.ItemIcon
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.formatTime
import com.example.openhealth.ui.common.parseAmount
import com.example.openhealth.ui.common.toLocalDateTime
import java.math.BigDecimal

/**
 * Страница приёма: время, доза и заметка меняются до отметки. Внизу — «Пропустить», «Отложить», «Принять».
 * [onReset] есть, только если приём уже отмечен: тогда отметку можно снять.
 */
@Composable
fun DoseDetailSheet(
	dose: PlannedDose,
	onDismiss: () -> Unit,
	onTake: (dosage: BigDecimal, note: String) -> Unit,
	onSkip: (note: String) -> Unit,
	onSnooze: () -> Unit,
	onReset: (() -> Unit)?,
) {
	var dosage by remember { mutableStateOf(formatAmount(dose.event?.dosage ?: dose.schedule.dosage)) }
	var note by remember { mutableStateOf(dose.event?.note.orEmpty()) }
	var attempted by remember { mutableStateOf(false) }
	val parsed = parseAmount(dosage)?.takeIf { it.signum() > 0 }
	val time = formatTime(dose.plannedAt.toLocalDateTime().toLocalTime())
	val unit = stringResource(doseUnitRes(dose.schedule.dosageUnit))

	ModalBottomSheet(onDismissRequest = onDismiss) {
		Column(
			Modifier.navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 16.dp),
			verticalArrangement = Arrangement.spacedBy(16.dp),
		) {
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
				ItemIcon(formIcon(dose.medication.form))
				Column {
					Text(dose.medication.name, style = MaterialTheme.typography.headlineSmall)
					Text(
						stringResource(R.string.dose_at_time, time),
						style = MaterialTheme.typography.bodyMedium,
						color = MaterialTheme.colorScheme.onSurfaceVariant,
					)
				}
			}
			OutlinedTextField(
				value = dosage,
				onValueChange = { dosage = it },
				singleLine = true,
				label = { Text(stringResource(R.string.dose_amount)) },
				suffix = { Text(unit) },
				keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
				isError = attempted && parsed == null,
				supportingText = if (attempted && parsed == null) ({ Text(stringResource(R.string.error_dosage)) }) else null,
				modifier = Modifier.fillMaxWidth(),
			)
			OutlinedTextField(
				value = note,
				onValueChange = { note = it },
				label = { Text(stringResource(R.string.note)) },
				minLines = 2,
				modifier = Modifier.fillMaxWidth(),
			)
			Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
				TextButton(shapes = ButtonDefaults.shapes(), onClick = { onSkip(note.trim()) }) {
					Icon(ActionIcons.skip, contentDescription = null, modifier = Modifier.size(18.dp))
					Spacer(Modifier.size(6.dp))
					Text(stringResource(R.string.dose_skip))
				}
				Spacer(Modifier.weight(1f))
				OutlinedButton(shapes = ButtonDefaults.shapes(), onClick = onSnooze) {
					Icon(ActionIcons.postpone, contentDescription = null, modifier = Modifier.size(18.dp))
					Spacer(Modifier.size(6.dp))
					Text(stringResource(R.string.dose_snooze))
				}
				Spacer(Modifier.size(8.dp))
				Button(
					shapes = ButtonDefaults.shapes(),
					onClick = { val ok = parsed; if (ok == null) attempted = true else onTake(ok, note.trim()) },
				) {
					Icon(ActionIcons.take, contentDescription = null, modifier = Modifier.size(18.dp))
					Spacer(Modifier.size(6.dp))
					Text(stringResource(R.string.dose_take))
				}
			}
			if (onReset != null) {
				TextButton(shapes = ButtonDefaults.shapes(), onClick = onReset, modifier = Modifier.fillMaxWidth()) {
					Text(stringResource(R.string.dose_reset), color = MaterialTheme.colorScheme.error)
				}
			}
		}
	}
}
