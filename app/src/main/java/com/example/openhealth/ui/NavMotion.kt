package com.example.openhealth.ui

import androidx.compose.animation.core.snap
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sign

/**
 * Движение экранов при переходах (в духе Telegram и Material predictive back).
 *
 * Всё рисуется одним слоем ([NavScreen]) из одного числа — «насколько экран сдвинут со своего места» (0…1):
 *  - **Верхний** экран (новый при открытии, закрываемый при возврате) едет по горизонтали, скругляет углы, отбрасывает тень,
 *    к краю немного гаснет. Пока палец на экране, он ещё и чуть уменьшается и следует за пальцем по вертикали — так жест
 *    ощущается «живым»; отпустили — экран с инерцией улетает или пружинисто возвращается на место.
 *  - **Нижний** экран сдвинут влево на четверть (параллакс) и затемнён; по мере ухода верхнего — выезжает и светлеет.
 *
 * Открытие — пружина. Возврат — линейный tween, который жест «перематывает» (NavHost двигает его по прогрессу жеста), а
 * форму кривой задаём сами: под пальцем — 1:1, после отпускания — с замедлением от текущего места, кнопкой — целиком
 * с замедлением. Пружины при перемотке замирают, поэтому для «назад» их нет.
 */
internal class NavMotion {
	/** Текущий переход — возврат. Пишется из лямбд переходов NavHost в момент их выбора, читается при отрисовке. */
	var pop = false
		private set

	/** Запись стека закрываемой страницы при возврате (`null` при открытии новой). */
	var closingId: String? = null
		private set

	fun forward() {
		pop = false
		closingId = null
	}

	fun back(closing: String) {
		pop = true
		closingId = closing
	}

	/**
	 * Запуск приложения: первый экран (и профиль, открытый поверх списка) появляются сразу, без въезда.
	 * Сбрасывается навигацией, когда стартовый стек собран.
	 */
	var instant by mutableStateOf(true)

	/** Палец на экране (идёт жест «назад»). */
	var dragging by mutableStateOf(false)
		private set

	/** Прогресс жеста в момент отпускания; `null` — жеста не было (кнопка «назад») или он ещё идёт. */
	var releasedAt by mutableStateOf<Float?>(null)
		private set

	/** +1 — тянут от левого края (экран уходит вправо), −1 — от правого. */
	var direction by mutableFloatStateOf(1f)
		private set

	/** Вертикальный путь пальца от начала жеста, px. */
	var dragY by mutableFloatStateOf(0f)
		private set

	private var startY = 0f
	private var lastProgress = 0f

	/**
	 * Идёт анимация открытия страницы. Жест «назад» в это время NavHost не получает (см. AppNavigation): «перемотка»
	 * незавершённого перехода у него сбоит. Жест перехватывается без предпросмотра и закрывает страницу обычным возвратом.
	 */
	var forwardRunning by mutableStateOf(false)

	/** Текущий жест начался во время открытия — его кадры не рисуем и точку отпускания не запоминаем. */
	var ignoring by mutableStateOf(false)
		private set

	fun onGesture(event: NavigationEvent) {
		if (!dragging && !ignoring && forwardRunning) ignoring = true
		if (ignoring) return
		if (!dragging) {
			startY = event.touchY
			releasedAt = null
			direction = if (event.swipeEdge == NavigationEvent.EDGE_RIGHT) -1f else 1f
		}
		dragging = true
		lastProgress = event.progress
		dragY = event.touchY - startY
	}

	fun onRelease() {
		if (ignoring) {
			ignoring = false
			return
		}
		if (!dragging) return
		dragging = false
		releasedAt = lastProgress
	}

	/** Переход закончился — следующий начнётся с чистого листа (например, кнопкой). */
	fun settle() {
		if (dragging) return
		releasedAt = null
		direction = 1f
		dragY = 0f
	}

	/**
	 * Видимый сдвиг закрываемого экрана по линейному прогрессу возврата [p].
	 * Под пальцем — 1:1; после отпускания — доигрывание от точки отпускания с замедлением (как бросок);
	 * при отмене NavHost сам плавно ведёт прогресс к нулю; кнопкой — вся дорога с замедлением.
	 */
	fun popShift(p: Float): Float {
		val r = releasedAt
		return when {
			dragging -> p
			r == null -> Release.transform(p)
			p >= r && r < 0.999f -> r + (1f - r) * Release.transform((p - r) / (1f - r))
			else -> p
		}
	}

	/** Насколько экран «взят в руку» (0…1): уменьшение и вертикальный сдвиг. Только для жеста; после броска — замирает. */
	fun grip(p: Float): Float {
		val r = releasedAt
		val held = when {
			dragging -> p
			r != null -> min(p, r)
			else -> return 0f
		}
		return Release.transform((held / GripRange).coerceIn(0f, 1f))
	}
}

/** Длительность возврата кнопкой (и полного «доигрывания» жеста). */
private const val BackMs = 450

/** Замедление без «ступеньки» на старте: экран сразу движется, потом мягко тормозит. */
private val Release = CubicBezierEasing(0.25f, 0.6f, 0.3f, 1f)

private val ForwardSpring = spring(dampingRatio = 1f, stiffness = 520f, visibilityThreshold = 0.0005f)

/** Какая доля пути жеста до полного «захвата» (масштаб и вертикаль выходят на максимум). */
private const val GripRange = 0.35f
private const val GripScale = 0.1f
private const val ParallaxShare = 0.25f
private const val ScrimAlpha = 0.32f
private val MaxCorner = 32.dp
private val MaxShadow = 12.dp

/** Слушает жест «назад» (координаты пальца) и конец переходов; возвращает общее состояние движения. */
@Composable
internal fun rememberNavMotion(nav: NavController): NavMotion {
	val motion = remember { NavMotion() }
	val dispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
	LaunchedEffect(dispatcher) {
		dispatcher?.transitionState?.collect { state ->
			if (state is NavigationEventTransitionState.InProgress &&
				state.direction == NavigationEventTransitionState.TRANSITIONING_BACK
			) {
				motion.onGesture(state.latestEvent)
			} else {
				motion.onRelease()
				// Жест забрал не NavHost (например, меню FAB) — перехода не будет, ждать его конца незачем
				if (nav.visibleEntries.value.size <= 1) motion.settle()
			}
		}
	}
	LaunchedEffect(nav) {
		nav.visibleEntries.collect { if (it.size <= 1) motion.settle() }
	}
	return motion
}

/** Обёртка экрана NavHost: сдвиг, масштаб, углы, тень, прозрачность и затемнение по правилам [NavMotion]. */
@Composable
internal fun AnimatedContentScope.NavScreen(motion: NavMotion, content: @Composable () -> Unit) {
	// 0 — экран на месте, 1 — полностью ушёл (или ещё не пришёл)
	val offset by transition.animateFloat(
		transitionSpec = {
			when {
				motion.instant -> snap()
				motion.pop -> tween(BackMs, easing = LinearEasing)
				else -> ForwardSpring
			}
		},
		label = "screen offset",
	) { state -> if (state == EnterExitState.Visible) 0f else 1f }
	val scrim = MaterialTheme.colorScheme.scrim
	/**
	 * Эту страницу закрывают (её возврат начался). Если возврат прервали — например, сразу открыли другую страницу, — она
	 * доживает в переходе уже на «чужих» правилах и рисовалась бы под новой страницей; закрываемую страницу просто скрываем.
	 */
	var closing by remember { mutableStateOf(false) }
	SideEffect {
		val leaving = transition.targetState == EnterExitState.PostExit
		if (leaving && motion.pop) closing = true
		if (!leaving) closing = false
	}

	/** Верхний ли это экран в текущем переходе: закрываемый при возврате, новый при открытии. */
	fun isTop() = motion.pop == (transition.targetState == EnterExitState.PostExit)

	// Открывающаяся страница сообщает, что её анимация ещё идёт (на это время жест «назад» перехватывается)
	if (isTop()) {
		val opening = !motion.pop && offset > 0.0005f
		SideEffect { motion.forwardRunning = opening }
	}

	/** Насколько нижний экран закрыт верхним (1 — полностью, 0 — верхний ушёл). */
	fun coverage() = if (motion.pop) 1f - motion.popShift(1f - offset) else offset

	Box(
		Modifier
			.fillMaxSize()
			// Затемнение — поверх всего нижнего экрана целиком, а не только его сдвинутой части
			.drawWithContent {
				drawContent()
				if (offset > 0f && !isTop()) drawRect(scrim, alpha = ScrimAlpha * coverage().coerceIn(0f, 1f))
			}
			.graphicsLayer {
				if (offset == 0f) return@graphicsLayer
				if (closing && !motion.pop) {
					alpha = 0f
					return@graphicsLayer
				}
				val w = size.width
				if (!isTop()) {
					translationX = -motion.direction * w * ParallaxShare * coverage()
					// В самом первом кадре возврата NavHost ещё не расставил слои, и открывающийся список рисуется поверх
					// закрываемой страницы; в debug этот кадр висит сотни миллисекунд — «страница пропала». Пока переход
					// не тронулся, список скрыт: под страницей его всё равно не видно.
					if (motion.pop && offset > 0.999f) alpha = 0f
					return@graphicsLayer
				}
				val shift = if (motion.pop) motion.popShift(offset) else offset
				val grip = if (motion.pop) motion.grip(offset) else 0f
				val s = shift.coerceIn(0f, 1f)
				translationX = motion.direction * w * shift
				val maxY = size.height / 20f - 8.dp.toPx()
				translationY = sign(motion.dragY) * min(abs(motion.dragY) * 0.15f, maxY.coerceAtLeast(0f)) * grip
				val scale = 1f - GripScale * grip
				scaleX = scale
				scaleY = scale
				alpha = 1f - 0.45f * ((s - 0.55f) / 0.45f).coerceIn(0f, 1f)
				shape = RoundedCornerShape(MaxCorner * (s / 0.05f).coerceAtMost(1f))
				clip = true
				shadowElevation = MaxShadow.toPx() * (s / 0.05f).coerceAtMost(1f)
			},
	) {
		content()
	}
}
