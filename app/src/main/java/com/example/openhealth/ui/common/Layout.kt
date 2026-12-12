@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.common

import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.openhealth.R

/** Окно шире 600 dp (планшет, альбомная ориентация): навигация переезжает в боковую панель. */
@Composable
fun isWideWindow(): Boolean = LocalConfiguration.current.screenWidthDp >= 600

/** Окно ниже 480 dp (телефон в альбомной ориентации): крупный заголовок заменяется компактным. */
@Composable
fun isShortWindow(): Boolean = LocalConfiguration.current.screenHeightDp < 480

/** Отступы прокручиваемого списка: сверху и снизу — место под панели, снизу дополнительно — под «+». */
fun listPadding(padding: PaddingValues, bottomExtra: Dp = 96.dp): PaddingValues = PaddingValues(
	start = 16.dp,
	end = 16.dp,
	top = padding.calculateTopPadding() + 8.dp,
	bottom = padding.calculateBottomPadding() + bottomExtra,
)

/** Значок в круге — начало строки списка. Цвет значка — основной цвет темы: он живее тёмного и не пропадает на чёрном. */
@Composable
fun ItemIcon(icon: ImageVector, modifier: Modifier = Modifier) {
	Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = modifier.size(48.dp)) {
		Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
			Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
		}
	}
}

/**
 * Связанная группа переключаемых кнопок: одна выбрана из [options]. [fillWidth] — кнопки делят ширину поровну;
 * [icons] — значки перед подписями, по одному на вариант.
 */
@Composable
fun <T> ConnectedChoice(
	options: List<Pair<T, String>>,
	selected: T?,
	onSelect: (T) -> Unit,
	modifier: Modifier = Modifier,
	fillWidth: Boolean = true,
	icons: List<ImageVector>? = null,
) {
	Row(modifier, horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
		options.forEachIndexed { i, (value, label) ->
			ToggleButton(
				checked = value == selected,
				onCheckedChange = { onSelect(value) },
				modifier = if (fillWidth) Modifier.weight(1f) else Modifier,
				shapes = when (i) {
					0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
					options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
					else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
				},
			) {
				icons?.getOrNull(i)?.let {
					Icon(it, contentDescription = null, modifier = Modifier.size(ToggleButtonDefaults.IconSize))
					Spacer(Modifier.size(ToggleButtonDefaults.IconSpacing))
				}
				Text(label, maxLines = 1, softWrap = false)
			}
		}
	}
}

/** Значок «⋮» в конце строки; по нему и по удержанию открывается одно и то же меню. */
@Composable
fun RowActions(groups: List<List<MenuAction>>, open: Boolean, onOpenChange: (Boolean) -> Unit) {
	Box {
		TooltipIconButton(stringResource(R.string.actions), Icons.Default.MoreVert, { onOpenChange(true) })
		ActionMenu(expanded = open, onDismiss = { onOpenChange(false) }, groups = groups)
	}
}

/** Заглушка на время загрузки данных. Индикатор появляется не сразу: быстрая загрузка не мелькает им. */
@Composable
fun LoadingPane(padding: PaddingValues) {
	var show by remember { mutableStateOf(false) }
	LaunchedEffect(Unit) {
		delay(LoadingDelayMs)
		show = true
	}
	Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
		if (show) LoadingIndicator()
	}
}

/** Через сколько миллисекунд загрузки показывать индикатор. */
private const val LoadingDelayMs = 300L

/**
 * Видимость плавающей кнопки: прячется при прокрутке вниз (чтобы не закрывать строки) и возвращается при прокрутке вверх.
 * Подключается как `Modifier.nestedScroll(fab.connection)` на контейнер со списком.
 */
class FabVisibility {
	var visible by mutableStateOf(true)
		private set

	/** Вернуть кнопку: например, при смене раздела, где список короткий и прокрутить вверх нечем. */
	fun show() {
		visible = true
	}

	val connection = object : NestedScrollConnection {
		override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
			if (available.y < -12f) visible = false else if (available.y > 12f) visible = true
			return Offset.Zero
		}
	}
}

@Composable
fun rememberFabVisibility(): FabVisibility = remember { FabVisibility() }
