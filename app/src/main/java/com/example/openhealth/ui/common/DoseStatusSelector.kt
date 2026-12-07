@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.ui.theme.SuccessGreen

/** Отметка планового приёма в трёх положениях: пропущено, неизвестно (по умолчанию) и принято. */
enum class DoseMark {
	SKIPPED,
	UNKNOWN,
	TAKEN,
	;

	/** Статус события приёма для этой отметки; `null` — события нет (неизвестно). */
	val status: DoseStatus?
		get() = when (this) {
			SKIPPED -> DoseStatus.SKIPPED
			UNKNOWN -> null
			TAKEN -> DoseStatus.TAKEN
		}

	companion object {
		/** Отметка по статусу события: всё, что не «принято» и не «пропущено», для пользователя — «неизвестно». */
		fun of(status: DoseStatus?): DoseMark = when (status) {
			DoseStatus.TAKEN -> TAKEN
			DoseStatus.SKIPPED -> SKIPPED
			else -> UNKNOWN
		}
	}
}

/**
 * Выбор отметки приёма: три связанные кнопки-значка [Close] · «?» · [Check]. Выбранное положение закрашено своим смысловым
 * цветом (красный, нейтральный серый, зелёный), остальные — тихие. Каждое положение — одно касание, повторное касание
 * выбранного ничего не меняет. Ширина фиксирована и мала, поэтому элемент помещается в строку рядом со временем приёма.
 */
@Composable
fun DoseStatusSelector(
	mark: DoseMark,
	onMarkChange: (DoseMark) -> Unit,
	modifier: Modifier = Modifier,
) {
	val colors = MaterialTheme.colorScheme
	val haptics = rememberHaptics()
	val marks = DoseMark.entries
	Row(modifier, horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
		marks.forEachIndexed { i, option ->
			val label = stringResource(
				when (option) {
					DoseMark.SKIPPED -> R.string.dose_skipped
					DoseMark.UNKNOWN -> R.string.calendar_unknown
					DoseMark.TAKEN -> R.string.calendar_taken
				},
			)
			val (checkedContainer, checkedContent) = when (option) {
				DoseMark.SKIPPED -> colors.error to colors.onError
				DoseMark.UNKNOWN -> colors.onSurfaceVariant to colors.surface
				DoseMark.TAKEN -> SuccessGreen to colors.surface
			}
			ToggleButton(
				checked = option == mark,
				onCheckedChange = { if (option != mark) { haptics.confirm(); onMarkChange(option) } },
				modifier = Modifier.width(52.dp).semantics { contentDescription = label; role = Role.RadioButton },
				shapes = when (i) {
					0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
					marks.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
					else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
				},
				colors = ToggleButtonDefaults.colors(
					containerColor = colors.surfaceContainerHighest,
					contentColor = colors.onSurfaceVariant,
					checkedContainerColor = checkedContainer,
					checkedContentColor = checkedContent,
				),
				contentPadding = PaddingValues(0.dp),
			) {
				when (option) {
					DoseMark.SKIPPED -> Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(22.dp))
					DoseMark.UNKNOWN -> MissedMark(LocalContentColor.current, 20.dp)
					DoseMark.TAKEN -> Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(22.dp))
				}
			}
		}
	}
}
