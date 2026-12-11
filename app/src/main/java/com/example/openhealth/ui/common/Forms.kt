@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.common

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.ui.theme.Motion

/**
 * Полноэкранная форма поверх экрана (не отдельное окно — поэтому системные панели остаются в цветах темы).
 * Сверху — «Закрыть», заголовок и «Сохранить»; поля прокручиваются и поднимаются над клавиатурой.
 * С несохранёнными изменениями ([dirty]) «Закрыть» и системное «назад» спрашивают подтверждение.
 * Рисуется последним в контейнере экрана, чтобы перекрыть его целиком.
 */
@Composable
fun FormScreen(
	title: String,
	onDismiss: () -> Unit,
	onSave: () -> Unit,
	dirty: Boolean,
	saveLabel: String = stringResource(R.string.save),
	canSave: Boolean = true,
	content: @Composable ColumnScope.() -> Unit,
) {
	var confirmDiscard by remember { mutableStateOf(false) }
	val dirtyNow by rememberUpdatedState(dirty)
	val requestClose = { if (dirtyNow) confirmDiscard = true else onDismiss() }
	val enter = remember { Animatable(0f) }
	LaunchedEffect(Unit) { enter.animateTo(1f, Motion.spatialFast()) }
	val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
	BackHandler(onBack = requestClose)
	Surface(
		color = MaterialTheme.colorScheme.background,
		modifier = Modifier
			.fillMaxSize()
			.graphicsLayer {
				val k = enter.value
				alpha = k.coerceIn(0f, 1f)
				translationY = (1f - k) * 48.dp.toPx()
			}
			// касания не проходят к экрану под формой
			.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
	) {
		Scaffold(
			modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
			containerColor = MaterialTheme.colorScheme.background,
			topBar = {
				TopAppBar(
					title = { Text(title, maxLines = 1) },
					navigationIcon = { TooltipIconButton(stringResource(R.string.close), ActionIcons.close, requestClose) },
					actions = {
						Button(onClick = onSave, enabled = canSave, shapes = ButtonDefaults.shapes(), modifier = Modifier.padding(end = 12.dp)) {
							Text(saveLabel, maxLines = 1)
						}
					},
					scrollBehavior = scrollBehavior,
				)
			},
		) { padding ->
			Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center) {
				Column(
					Modifier
						.widthIn(max = ContentMaxWidth)
						.fillMaxWidth()
						.padding(top = padding.calculateTopPadding())
						.imePadding()
						.verticalScroll(rememberScrollState())
						.padding(horizontal = 20.dp)
						.padding(top = 8.dp, bottom = padding.calculateBottomPadding() + 32.dp),
					verticalArrangement = Arrangement.spacedBy(20.dp),
					content = content,
				)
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

/** Блок формы: заголовок-подпись и содержимое под ним. */
@Composable
fun FormSection(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
	Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
		Text(title, style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.primary)
		content()
	}
}

/** Строка «подпись — переключатель»: касание всей строки переключает. */
@Composable
fun SwitchLine(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, supporting: String? = null) {
	Row(
		modifier
			.fillMaxWidth()
			.clickable { onCheckedChange(!checked) }
			.padding(vertical = 4.dp),
		verticalAlignment = Alignment.CenterVertically,
	) {
		Column(Modifier.weight(1f)) {
			Text(title, style = MaterialTheme.typography.bodyLarge)
			if (supporting != null) {
				Text(supporting, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
			}
		}
		HapticSwitch(checked = checked, onCheckedChange = onCheckedChange)
	}
}
