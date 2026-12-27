@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.common

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openhealth.R
import com.example.openhealth.ui.theme.Motion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Полноэкранная форма поверх экрана (не отдельное окно — поэтому системные панели остаются в цветах темы).
 * Сверху — «Закрыть», заголовок и «Сохранить»; поля прокручиваются и поднимаются над клавиатурой.
 * С несохранёнными изменениями ([dirty]) «Закрыть» и системное «назад» спрашивают подтверждение.
 * Жест «назад» ведёт форму за пальцем так же, как экраны навигации; при несохранённых изменениях она возвращается на место.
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
	FormFrame(title, onDismiss, onSave, dirty, saveLabel, canSave) { modifier, bottom ->
		val scroll = rememberScrollState()
		ReleaseFocusOnScroll(scroll.interactionSource)
		Column(
			modifier.verticalScroll(scroll).padding(horizontal = FormEdge).padding(top = 8.dp, bottom = bottom),
			verticalArrangement = Arrangement.spacedBy(20.dp),
			content = content,
		)
	}
}

/**
 * [FormScreen] для форм, где строк может быть сколько угодно (дни своего цикла): список ленивый, на экране создаётся только
 * видимое. Отступы между блоками и боковые поля ([FormEdge]) задают сами блоки: строка списка занимает всю ширину, иначе при
 * анимации блок рисуется в слой размером с себя и всё, что выходит за поля (ряд чипов, сдвиг вбок), срезается.
 */
@Composable
fun LazyFormScreen(
	title: String,
	onDismiss: () -> Unit,
	onSave: () -> Unit,
	dirty: Boolean,
	list: LazyListState = rememberLazyListState(),
	content: LazyListScope.() -> Unit,
) {
	FormFrame(title, onDismiss, onSave, dirty, stringResource(R.string.save), canSave = true) { modifier, bottom ->
		ReleaseFocusOnScroll(list.interactionSource)
		LazyColumn(modifier, state = list, contentPadding = PaddingValues(top = 8.dp, bottom = bottom), content = content)
	}
}

/** Рамка формы: шапка, закрытие и жест «назад». [body] получает место под шапкой и над клавиатурой и нижний отступ содержимого. */
@Composable
private fun FormFrame(
	title: String,
	onDismiss: () -> Unit,
	onSave: () -> Unit,
	dirty: Boolean,
	saveLabel: String,
	canSave: Boolean,
	body: @Composable (modifier: Modifier, bottom: Dp) -> Unit,
) {
	var confirmDiscard by remember { mutableStateOf(false) }
	val dirtyNow by rememberUpdatedState(dirty)
	val dismiss by rememberUpdatedState(onDismiss)
	val scope = rememberCoroutineScope()
	val enter = remember { Animatable(0f) }
	LaunchedEffect(Unit) { enter.animateTo(1f, Motion.spatialFast()) }
	val back = remember { FormBack() }
	/** Закрыть с анимацией: после жеста форма улетает дальше в ту же сторону, кнопкой — уходит вниз, откуда появилась. */
	val close = {
		if (!back.closing) {
			val from = back.shift.value
			back.release()
			scope.launch {
				if (from > 0f) back.shift.animateTo(1f, tween((BackMs * (1f - from)).toInt(), easing = BackRelease)) else enter.animateTo(0f, Motion.exit())
				dismiss()
			}
		}
	}
	val requestClose = { if (dirtyNow) confirmDiscard = true else close() }
	val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
	PredictiveBackHandler { events ->
		back.begin()
		try {
			events.collect { back.follow(it) }
			// Спросить подтверждение можно только на месте: форма возвращается под окно вопроса
			if (dirtyNow && !back.closing) scope.launch { back.shift.animateTo(0f, tween(BackMs / 2, easing = BackRelease)) }
			requestClose()
		} catch (e: CancellationException) {
			if (!back.closing) scope.launch { back.shift.animateTo(0f, tween(BackMs / 2, easing = BackRelease)) }
			throw e
		}
	}
	val scrim = MaterialTheme.colorScheme.scrim
	Box(
		Modifier
			.fillMaxSize()
			.drawBehind { if (back.shift.value > 0f) drawRect(scrim, alpha = BackScrimAlpha * (1f - back.shift.value).coerceIn(0f, 1f)) }
			// касания не проходят к экрану под формой
			.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
	) {
	Surface(
		color = MaterialTheme.colorScheme.background,
		modifier = Modifier
			.fillMaxSize()
			.graphicsLayer {
				val shift = back.shift.value
				if (shift > 0f) {
					backLayer(shift, back.grip(), back.direction, back.dragY)
				} else {
					val k = enter.value
					alpha = k.coerceIn(0f, 1f)
					translationY = (1f - k) * 48.dp.toPx()
				}
			},
	) {
		Scaffold(
			modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
			containerColor = MaterialTheme.colorScheme.background,
			topBar = {
				TopAppBar(
					title = { FitText(title, minFontSize = 14.sp) },
					navigationIcon = { TooltipIconButton(stringResource(R.string.close), ActionIcons.close, requestClose) },
					actions = {
						Button(onClick = onSave, enabled = canSave, shapes = ButtonDefaults.shapes(), modifier = Modifier.padding(end = 12.dp)) {
							Text(saveLabel, maxLines = 1, softWrap = false)
						}
					},
					scrollBehavior = scrollBehavior,
				)
			},
		) { padding ->
			Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center) {
				body(
					Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth().padding(top = padding.calculateTopPadding()).imePadding(),
					padding.calculateBottomPadding() + 32.dp,
				)
			}
		}
	}
	}
	if (confirmDiscard) {
		ConfirmDialog(
			title = stringResource(R.string.discard_title),
			text = stringResource(R.string.discard_text),
			confirmLabel = stringResource(R.string.discard_confirm),
			onConfirm = { confirmDiscard = false; close() },
			onDismiss = { confirmDiscard = false },
			icon = Icons.Default.Warning,
		)
	}
}

/** Боковые поля полноэкранной формы. */
val FormEdge = 20.dp

/** Положение формы при жесте «назад». */
private class FormBack {
	/** Сдвиг в долях ширины: 0 — на месте, 1 — ушла. */
	val shift = Animatable(0f)
	var direction by mutableFloatStateOf(1f)
		private set
	var dragY by mutableFloatStateOf(0f)
		private set

	/** Форма уже закрывается: новые жесты и нажатия её не трогают. */
	var closing by mutableStateOf(false)
		private set
	private var startY = Float.NaN
	private var releasedAt = 1f

	fun begin() {
		startY = Float.NaN
	}

	suspend fun follow(event: BackEventCompat) {
		if (closing) return
		// Первое событие жеста: откуда и с какого края тянут
		if (startY.isNaN()) {
			startY = event.touchY
			direction = if (event.swipeEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
		}
		dragY = event.touchY - startY
		shift.snapTo(event.progress)
	}

	fun release() {
		releasedAt = shift.value
		closing = true
	}

	/** Уменьшение растёт под пальцем, а после отпускания замирает. */
	fun grip(): Float = backGrip(minOf(shift.value, releasedAt))
}

/** Блок формы: заголовок-подпись и содержимое под ним; [action] — небольшая кнопка справа от заголовка. */
@Composable
fun FormSection(title: String, modifier: Modifier = Modifier, action: @Composable (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
	Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
		if (action == null) {
			FormSectionTitle(title)
		} else {
			// Высота с запасом под кнопку: её появление ничего не сдвигает
			Row(Modifier.fillMaxWidth().heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically) {
				FormSectionTitle(title, Modifier.weight(1f))
				action()
			}
		}
		content()
	}
}

@Composable
private fun FormSectionTitle(title: String, modifier: Modifier = Modifier) {
	Text(title, style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.primary, modifier = modifier)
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
		Column(Modifier.weight(1f).padding(end = 12.dp)) {
			Text(title, style = MaterialTheme.typography.bodyLarge)
			if (supporting != null) {
				Text(supporting, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
			}
		}
		HapticSwitch(checked = checked, onCheckedChange = onCheckedChange)
	}
}
