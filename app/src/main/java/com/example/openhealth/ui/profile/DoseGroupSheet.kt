@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.SnoozePolicy
import com.example.openhealth.ui.common.MedicationIcon
import com.example.openhealth.ui.common.TimeField
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.formatTime
import com.example.openhealth.ui.common.toLocalDateTime
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Окно подтверждения сразу нескольких приёмов (объединённая карточка «Дневника» или уведомление). У каждого лекарства
 * галочка — по умолчанию отмечены все; снятые не затрагиваются. Время приёма общее. Внизу: «Пропустить», «Перенести»
 * (на выбор срока) и «Подтвердить» — все три действуют только на отмеченные лекарства.
 */
@Composable
fun DoseGroupSheet(
	doses: List<PlannedDose>,
	day: LocalDate,
	onDismiss: () -> Unit,
	onTake: (doses: List<PlannedDose>, takenAt: Long) -> Unit,
	onSkip: (doses: List<PlannedDose>) -> Unit,
	onSnooze: (doses: List<PlannedDose>, minutes: Int) -> Unit,
) {
	fun keyOf(dose: PlannedDose) = "${dose.schedule.id}@${dose.plannedAt}"
	var selected by remember { mutableStateOf(doses.map(::keyOf).toSet()) }
	var time by remember { mutableStateOf(LocalTime.now().withSecond(0).withNano(0)) }
	var snoozeMenu by remember { mutableStateOf(false) }
	val chosen = doses.filter { keyOf(it) in selected }
	val count = chosen.size
	ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
		Column(
			Modifier.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp).verticalScroll(rememberScrollState()),
			verticalArrangement = Arrangement.spacedBy(8.dp),
		) {
			Text(stringResource(R.string.dose_group_title), style = MaterialTheme.typography.headlineSmall)
			doses.forEachIndexed { index, dose ->
				val key = keyOf(dose)
				Row(
					Modifier
						.fillMaxWidth()
						.clickable { selected = if (key in selected) selected - key else selected + key }
						.padding(vertical = 6.dp),
					verticalAlignment = Alignment.CenterVertically,
				) {
					MedicationIcon(dose.medication, size = 44.dp)
					Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
						Text(dose.medication.name, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
						Text(
							formatTime(dose.plannedAt.toLocalDateTime().toLocalTime()) + " · " + formatAmount(dose.schedule.dosage) + " " + stringResource(doseUnitRes(dose.schedule.dosageUnit)),
							style = MaterialTheme.typography.bodyMedium,
							color = MaterialTheme.colorScheme.onSurfaceVariant,
						)
					}
					Checkbox(checked = key in selected, onCheckedChange = { selected = if (it) selected + key else selected - key })
				}
				if (index < doses.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
			}
			TimeField(stringResource(R.string.dose_group_time), time, onChange = { time = it }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
			Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				OutlinedButton(
					shapes = ButtonDefaults.shapes(),
					enabled = count > 0,
					onClick = { onSkip(chosen) },
					modifier = Modifier.weight(1f),
				) { Text(stringResource(R.string.dose_group_skip, count)) }
				Box(Modifier.weight(1f)) {
					OutlinedButton(shapes = ButtonDefaults.shapes(), enabled = count > 0, onClick = { snoozeMenu = true }, modifier = Modifier.fillMaxWidth()) {
						Text(stringResource(R.string.dose_group_snooze, count))
					}
					DropdownMenu(expanded = snoozeMenu, onDismissRequest = { snoozeMenu = false }) {
						SnoozePolicy.MINUTES.forEach { minutes ->
							DropdownMenuItem(
								text = { Text(pluralStringResource(R.plurals.notify_action_snooze, minutes, minutes)) },
								onClick = { snoozeMenu = false; onSnooze(chosen, minutes) },
							)
						}
					}
				}
			}
			Button(
				shapes = ButtonDefaults.shapes(),
				enabled = count > 0,
				onClick = { onTake(chosen, day.atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()) },
				modifier = Modifier.fillMaxWidth(),
			) { Text(stringResource(R.string.dose_group_confirm, count)) }
		}
	}
}
