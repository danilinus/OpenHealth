@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.common

import com.example.openhealth.domain.UiLanguage
import java.util.Locale
import android.text.format.DateFormat
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Close
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// Все моменты приложения — epoch millis в часовом поясе устройства (docs/DOMAIN.md).

fun LocalDate.startOfDayMillis(zone: ZoneId = ZoneId.systemDefault()): Long = atStartOfDay(zone).toInstant().toEpochMilli()

fun LocalDateTime.toEpochMillis(zone: ZoneId = ZoneId.systemDefault()): Long = atZone(zone).toInstant().toEpochMilli()

fun Long.toLocalDateTime(zone: ZoneId = ZoneId.systemDefault()): LocalDateTime = Instant.ofEpochMilli(this).atZone(zone).toLocalDateTime()

fun formatDate(date: LocalDate): String = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

/** Полная дата: «10 декабря 2026 г.». */
fun formatFullDate(date: LocalDate): String = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))

/**
 * Формат даты на языке интерфейса: по-русски — [russian], в остальных языках порядок и знаки подбирает Android по набору
 * полей [skeleton] («dMMM» — «Dec 27» и «27 déc.»).
 */
fun localFormat(russian: String, skeleton: String): DateTimeFormatter {
	val locale = Locale.getDefault()
	return DateTimeFormatter.ofPattern(if (UiLanguage.isRussian) russian else DateFormat.getBestDateTimePattern(locale, skeleton), locale)
}

/** Короткая дата без года: «19 окт.». */
fun formatShortDate(date: LocalDate): String = date.format(localFormat("d MMM", "dMMM"))

fun formatTime(time: LocalTime): String = time.format(DateTimeFormatter.ofPattern("HH:mm"))

/** DatePicker хранит дату как полночь UTC. */
private fun LocalDate.toPickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toPickerDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

/** Строка-поле с подписью и значением; касание открывает выбор. */
@Composable
fun PickerRow(label: String, value: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
	Surface(onClick = onClick, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier.fillMaxWidth()) {
		Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
			// Значок — на месте значка поля ввода (AppTextField), чтобы поля формы стояли ровно
			if (icon != null) {
				Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
				Spacer(Modifier.width(16.dp))
			}
			Column {
				Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
				Text(value, style = MaterialTheme.typography.bodyLarge)
			}
		}
	}
}

/** Дата: поле и диалог выбора дня. */
@Composable
fun DateField(label: String, value: LocalDate, onChange: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
	var open by remember { mutableStateOf(false) }
	PickerRow(label, formatDate(value), onClick = { open = true }, modifier = modifier, icon = Icons.Rounded.Event)
	if (open) DayDialog(value, onConfirm = { onChange(it); open = false }, onDismiss = { open = false })
}

/**
 * Необязательная дата: «[empty]», пока не выбрана; крестик очищает. Диалог открывается на [initial], если даты нет.
 */
@Composable
fun OptionalDateField(
	label: String,
	value: LocalDate?,
	empty: String,
	initial: LocalDate,
	onChange: (LocalDate?) -> Unit,
	modifier: Modifier = Modifier,
	icon: ImageVector = Icons.Rounded.Event,
) {
	var open by remember { mutableStateOf(false) }
	Box(modifier.fillMaxWidth()) {
		PickerRow(label, value?.let(::formatDate) ?: empty, onClick = { open = true }, icon = icon)
		if (value != null) {
			androidx.compose.material3.IconButton(onClick = { onChange(null) }, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp)) {
				Icon(Icons.Rounded.Close, contentDescription = stringResource(com.example.openhealth.R.string.date_clear))
			}
		}
	}
	if (open) DayDialog(value ?: initial, onConfirm = { onChange(it); open = false }, onDismiss = { open = false })
}

/** Выбор дня в диалоге с календарём. */
@Composable
fun DayDialog(initial: LocalDate, onConfirm: (LocalDate) -> Unit, onDismiss: () -> Unit) {
	val state = rememberDatePickerState(initialSelectedDateMillis = initial.toPickerMillis())
	DatePickerDialog(
		onDismissRequest = onDismiss,
		confirmButton = {
			TextButton(shapes = ButtonDefaults.shapes(), onClick = { state.selectedDateMillis?.let { onConfirm(it.toPickerDate()) } ?: onDismiss() }) { Text(stringResource(R.string.ok)) }
		},
		dismissButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
	) {
		DatePicker(state)
	}
}

/** Время суток: поле и диалог выбора часов и минут. */
@Composable
fun TimeField(label: String, value: LocalTime, onChange: (LocalTime) -> Unit, modifier: Modifier = Modifier) {
	var open by remember { mutableStateOf(false) }
	PickerRow(label, formatTime(value), onClick = { open = true }, modifier = modifier, icon = Icons.Rounded.Schedule)
	if (open) {
		TimeDialog(initial = value, onConfirm = { onChange(it); open = false }, onDismiss = { open = false })
	}
}
