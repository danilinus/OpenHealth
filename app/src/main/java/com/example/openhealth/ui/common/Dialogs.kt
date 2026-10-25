@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import java.time.LocalTime

/**
 * Диалог подтверждения в стиле Material 3 Expressive: значок над заголовком, заголовок по центру, пояснение,
 * кнопки с подписями. Опасное действие ([destructive]) — красная кнопка, отмена — текстовая.
 */
@Composable
fun ConfirmDialog(
	title: String,
	text: String,
	confirmLabel: String,
	onConfirm: () -> Unit,
	onDismiss: () -> Unit,
	destructive: Boolean = true,
	icon: ImageVector = Icons.Default.Delete,
) {
	val haptics = rememberHaptics()
	AlertDialog(
		onDismissRequest = onDismiss,
		icon = {
			Icon(icon, contentDescription = null, tint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
		},
		title = { Text(title, textAlign = TextAlign.Center) },
		text = { Text(text, textAlign = TextAlign.Center) },
		shape = MaterialTheme.shapes.extraLarge,
		confirmButton = {
			Button(
				shapes = ButtonDefaults.shapes(),
				onClick = { if (destructive) haptics.confirm() else haptics.tick(); onConfirm() },
				colors = if (destructive) {
					ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)
				} else {
					ButtonDefaults.buttonColors()
				},
			) { Text(confirmLabel) }
		},
		dismissButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
	)
}

/** Выбор времени суток в диалоге: часы и минуты. [onDelete] — кнопка «Удалить» (для уже добавленного времени). */
@Composable
fun TimeDialog(initial: LocalTime, onConfirm: (LocalTime) -> Unit, onDismiss: () -> Unit, onDelete: (() -> Unit)? = null) {
	val state = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = true)
	AlertDialog(
		onDismissRequest = onDismiss,
		confirmButton = {
			TextButton(shapes = ButtonDefaults.shapes(), onClick = { onConfirm(LocalTime.of(state.hour, state.minute)) }) {
				Text(stringResource(R.string.ok))
			}
		},
		dismissButton = {
			Row {
				if (onDelete != null) {
					TextButton(shapes = ButtonDefaults.shapes(), onClick = onDelete) {
						Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
					}
				}
				TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
			}
		},
		text = { Column(Modifier.fillMaxWidth().padding(top = 8.dp)) { TimePicker(state) } },
	)
}
