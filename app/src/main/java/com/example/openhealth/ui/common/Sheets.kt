@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.common

import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.Icons
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.openhealth.R

/**
 * Лист редактирования: поля, а внизу кнопки с подписями — «Отмена» и «Сохранить».
 * Есть несохранённые изменения ([dirty]) — закрытие (смахивание, касание вне листа, «назад», «Отмена») спросит подтверждение.
 */
@Composable
fun EditSheet(
	title: String,
	saveLabel: String,
	saveEnabled: Boolean,
	onDismiss: () -> Unit,
	onSave: () -> Unit,
	dirty: Boolean = false,
	/** Дополнительная кнопка слева, например «Ещё» — сохранить и сразу ввести следующее. */
	extraAction: Pair<String, () -> Unit>? = null,
	content: @Composable () -> Unit,
) {
	var confirmDiscard by remember { mutableStateOf(false) }
	val dirtyNow by rememberUpdatedState(dirty)
	val requestClose = { if (dirtyNow) confirmDiscard = true else onDismiss() }
	ModalBottomSheet(
		onDismissRequest = requestClose,
		sheetState = rememberBottomSheetState(
			initialValue = SheetValue.Hidden,
			enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
			// смахивание вниз при несохранённых данных не закрывает лист, а спрашивает
			confirmValueChange = { target -> if (target == SheetValue.Hidden && dirtyNow) { confirmDiscard = true; false } else true },
		),
	) {
		Column(Modifier.navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 16.dp)) {
			// Поля прокручиваются, а кнопки внизу всегда на виду.
			Column(
				Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
				verticalArrangement = Arrangement.spacedBy(16.dp),
			) {
				Text(title, style = MaterialTheme.typography.headlineSmall)
				content()
			}
			Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
				extraAction?.let { (label, action) ->
					TextButton(shapes = ButtonDefaults.shapes(), onClick = action, enabled = saveEnabled) { OneLine(label) }
				}
				Spacer(Modifier.weight(1f))
				TextButton(shapes = ButtonDefaults.shapes(), onClick = requestClose) { OneLine(stringResource(R.string.cancel)) }
				Spacer(Modifier.width(8.dp))
				Button(shapes = ButtonDefaults.shapes(), onClick = onSave, enabled = saveEnabled) { OneLine(saveLabel) }
			}
		}
	}
	if (confirmDiscard) {
		ConfirmDialog(
			title = stringResource(R.string.discard_title),
			text = stringResource(R.string.discard_text),
			confirmLabel = stringResource(R.string.discard_confirm),
			onConfirm = { confirmDiscard = false; onDismiss() },
			onDismiss = { confirmDiscard = false },
			icon = Icons.Default.Warning,
		)
	}
}

/**
 * Лист-«форма» без кнопок сохранения внутри ([IntakeSheet] и подобные): то же, что в [EditSheet], защита от случайного
 * закрытия. Пока [dirty], смахивание вниз, касание вне листа и «назад» не закрывают его, а спрашивают подтверждение.
 */
@Composable
fun DiscardGuardSheet(
	dirty: Boolean,
	onDismiss: () -> Unit,
	/** Закрыть лист самому (с анимацией ухода вниз), например после короткого сообщения. */
	closeRequested: Boolean = false,
	content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
	var confirmDiscard by remember { mutableStateOf(false) }
	val dirtyNow by rememberUpdatedState(dirty)
	val sheetState = rememberBottomSheetState(
		initialValue = SheetValue.Hidden,
		enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
		confirmValueChange = { target -> if (target == SheetValue.Hidden && dirtyNow) { confirmDiscard = true; false } else true },
	)
	val dismiss by rememberUpdatedState(onDismiss)
	LaunchedEffect(closeRequested) {
		if (!closeRequested) return@LaunchedEffect
		sheetState.hide()
		dismiss()
	}
	ModalBottomSheet(
		onDismissRequest = { if (dirtyNow) confirmDiscard = true else onDismiss() },
		sheetState = sheetState,
		content = content,
	)
	if (confirmDiscard) {
		ConfirmDialog(
			title = stringResource(R.string.discard_title),
			text = stringResource(R.string.discard_text),
			confirmLabel = stringResource(R.string.discard_confirm),
			onConfirm = { confirmDiscard = false; onDismiss() },
			onDismiss = { confirmDiscard = false },
			icon = Icons.Default.Warning,
		)
	}
}

/** `true`, если [values] отличаются от тех, что были при первом показе листа (есть несохранённый ввод). */
@Composable
fun rememberDirty(vararg values: Any?): Boolean {
	val initial = remember { values.toList() }
	return values.toList() != initial
}

/** Подпись кнопки: всегда в одну строку. */
@Composable
private fun OneLine(text: String) = Text(text, maxLines = 1, softWrap = false)

/** Лист с одним полем названия: создание и переименование профиля. */
@Composable
fun NameSheet(title: String, initial: String, saveLabel: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
	var name by remember { mutableStateOf(initial) }
	val focus = remember { FocusRequester() }
	LaunchedEffect(Unit) { focus.requestFocus() }
	EditSheet(
		title = title,
		saveLabel = saveLabel,
		saveEnabled = name.isNotBlank(),
		onDismiss = onDismiss,
		onSave = { onSave(name.trim()) },
		dirty = rememberDirty(name),
	) {
		AppTextField(
			value = name,
			onValueChange = { name = it },
			singleLine = true,
			icon = Icons.Rounded.DriveFileRenameOutline,
			label = { Text(stringResource(R.string.name)) },
			keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
			keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) onSave(name.trim()) }),
			modifier = Modifier.fillMaxWidth().focusRequester(focus),
		)
	}
}
