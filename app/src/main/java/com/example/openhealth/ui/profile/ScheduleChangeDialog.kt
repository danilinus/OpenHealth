@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.rememberHaptics

/**
 * Вопрос при правке графика, по которому уже принимали: завершить его и начать новый с изменениями ([onReplace]),
 * изменить этот же график ([onEdit]) или вернуться к форме ([onDismiss]).
 */
@Composable
fun ScheduleChangeDialog(onReplace: () -> Unit, onEdit: () -> Unit, onDismiss: () -> Unit) {
	val haptics = rememberHaptics()
	AlertDialog(
		onDismissRequest = onDismiss,
		icon = { Icon(ActionIcons.archive, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
		title = { Text(stringResource(R.string.schedule_change_title), textAlign = TextAlign.Center) },
		text = { Text(stringResource(R.string.schedule_change_text), textAlign = TextAlign.Center) },
		shape = MaterialTheme.shapes.extraLarge,
		confirmButton = {
			Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
				Button(shapes = ButtonDefaults.shapes(), onClick = { haptics.confirm(); onReplace() }, modifier = Modifier.fillMaxWidth()) {
					Text(stringResource(R.string.schedule_change_new))
				}
				OutlinedButton(shapes = ButtonDefaults.shapes(), onClick = { haptics.tick(); onEdit() }, modifier = Modifier.fillMaxWidth()) {
					Text(stringResource(R.string.schedule_change_edit))
				}
				TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
					Text(stringResource(R.string.cancel))
				}
			}
		},
	)
}
