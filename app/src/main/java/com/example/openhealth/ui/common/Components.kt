package com.example.openhealth.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.ui.theme.Motion

/** Кнопка-значок с подсказкой: по долгому нажатию показывает [label]; подпись служит описанием для TalkBack. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TooltipIconButton(
	label: String,
	icon: ImageVector,
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
	enabled: Boolean = true,
	above: Boolean = false,
	tint: Color = LocalContentColor.current,
) {
	TooltipBox(
		positionProvider = TooltipDefaults.rememberTooltipPositionProvider(if (above) TooltipAnchorPosition.Above else TooltipAnchorPosition.Below),
		tooltip = { PlainTooltip { Text(label) } },
		state = rememberTooltipState(),
	) {
		IconButton(onClick = onClick, modifier = modifier, enabled = enabled, shapes = IconButtonDefaults.shapes()) {
			Icon(icon, contentDescription = label, tint = tint)
		}
	}
}

/** Кнопка «назад» в верхней панели. */
@Composable
fun BackButton(onClick: () -> Unit) {
	TooltipIconButton(stringResource(R.string.back), Icons.AutoMirrored.Filled.ArrowBack, onClick)
}

/** Пустое состояние: крупный значок, заголовок, пояснение и необязательное действие. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun EmptyState(
	icon: ImageVector,
	title: String,
	text: String,
	modifier: Modifier = Modifier,
	primaryAction: Pair<String, () -> Unit>? = null,
) {
	val enter = remember { Animatable(0f) }
	LaunchedEffect(Unit) { enter.animateTo(1f, Motion.spatial()) }
	Column(
		modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp).graphicsLayer { alpha = enter.value.coerceIn(0f, 1f) },
		horizontalAlignment = Alignment.CenterHorizontally,
		verticalArrangement = Arrangement.spacedBy(12.dp),
	) {
		Surface(
			shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer,
			modifier = Modifier.size(96.dp).graphicsLayer { val k = 0.6f + 0.4f * enter.value; scaleX = k; scaleY = k },
		) {
			Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
				Icon(icon, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
			}
		}
		Text(title, style = MaterialTheme.typography.titleLargeEmphasized, textAlign = TextAlign.Center)
		Text(
			text,
			style = MaterialTheme.typography.bodyMedium,
			color = MaterialTheme.colorScheme.onSurfaceVariant,
			textAlign = TextAlign.Center,
		)
		primaryAction?.let { (label, onClick) ->
			Row(modifier = Modifier.padding(top = 8.dp)) { Button(shapes = ButtonDefaults.shapes(), onClick = onClick) { Text(label) } }
		}
	}
}

/** Заголовок раздела списка с необязательным действием справа. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SectionHeader(
	title: String,
	modifier: Modifier = Modifier,
	action: Pair<String, () -> Unit>? = null,
) {
	Row(
		modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 4.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(10.dp),
	) {
		Text(
			title,
			style = MaterialTheme.typography.titleMediumEmphasized,
			color = MaterialTheme.colorScheme.primary,
			modifier = Modifier.weight(1f),
		)
		action?.let { (label, onClick) -> TextButton(shapes = ButtonDefaults.shapes(), onClick = onClick) { Text(label) } }
	}
}

/** Цвета строки сегментированного списка: контейнер заметно отличается от фона и в светлой, и в тёмной/AMOLED-теме. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun rowColors() = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)

/** Максимальная ширина содержимого: на планшетах и в альбомной ориентации списки не растягиваются на весь экран. */
val ContentMaxWidth = 720.dp

/** Центрирует содержимое и ограничивает его ширину [ContentMaxWidth]. */
@Composable
fun ContentWidth(
	modifier: Modifier = Modifier,
	max: Dp = ContentMaxWidth,
	content: @Composable BoxScope.() -> Unit,
) {
	Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
		Box(Modifier.widthIn(max = max).fillMaxSize(), content = content)
	}
}
