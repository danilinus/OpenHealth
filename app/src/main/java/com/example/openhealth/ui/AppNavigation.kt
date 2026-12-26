package com.example.openhealth.ui

import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import com.example.openhealth.reminders.DeepLink
import androidx.compose.ui.Modifier
import kotlinx.coroutines.flow.first
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.openhealth.app
import com.example.openhealth.ui.profile.ProfileScreen
import com.example.openhealth.ui.profiles.HealthConnectScreen
import com.example.openhealth.ui.profiles.ProfileEditScreen
import com.example.openhealth.ui.profiles.ProfileTheme
import com.example.openhealth.ui.profiles.ProfilesScreen
import com.example.openhealth.ui.settings.BackupTaskDialog
import com.example.openhealth.ui.settings.SettingsScreen

private object Routes {
	const val PROFILES = "profiles"
	const val SETTINGS = "settings"
	const val PROFILE = "profile/{id}"
	const val HEALTH_CONNECT = "healthconnect/{id}"
	const val PROFILE_EDIT = "profileedit/{id}"
	const val PROFILE_REFERENCES = "references/{id}"
	const val PROFILE_CATALOG = "catalog/{id}"
	const val LAB_PANEL = "labpanel/{id}/{panel}?recognize={recognize}&focus={focus}"

	/** Ключ в состоянии экрана профиля: показатель, который открыть на «Показателях» после возврата с экрана набора. */
	const val LABS_FOCUS = "labsFocus"

	/** [recognize] — сразу распознать PDF набора (новый набор, созданный с бланком). */
	/** [recognize] — код `RecognizeMode`: «local», «ai» или пусто. */
	/** [focus] — ключ показателя: экран набора прокручивается к его значению и подсвечивает его. */
	fun labPanel(id: String, panel: String, recognize: String = "", focus: String = "") =
		"labpanel/$id/$panel?recognize=$recognize&focus=${android.net.Uri.encode(focus)}"

	fun profileReferences(id: String) = "references/$id"
	fun profileCatalog(id: String) = "catalog/$id"

	fun profile(id: String) = "profile/$id"

	fun healthConnect(id: String) = "healthconnect/$id"

	fun profileEdit(id: String) = "profileedit/$id"
}

/** Навигация разрешена только с верхнего экрана стека: двойной тап не открывает/закрывает два экрана. */
private fun NavHostController.isTop(entry: NavBackStackEntry) = currentBackStackEntry?.id == entry.id

private fun NavHostController.popFrom(entry: NavBackStackEntry) {
	if (isTop(entry)) popBackStack()
}

private fun NavHostController.navigateFrom(entry: NavBackStackEntry, route: String) {
	if (isTop(entry)) navigate(route)
}

@Composable
fun AppNavigation(
	/** Стартовый экран выбран: можно показывать окно (см. MainActivity). */
	onReady: () -> Unit = {},
) {
	val nav = rememberNavController()
	val app = LocalContext.current.app
	val reminders = app.reminders
	val motion = rememberNavMotion(nav)
	// Переход из уведомления: ссылка приходит из MainActivity. Текущую храним здесь, пока экран профиля её не обработает.
	val pending by app.pendingDeepLink.collectAsState()
	var deepLink by remember { mutableStateOf<DeepLink?>(null) }
	// Ссылку обрабатывает только верхний экран: уходящий с анимацией экран того же профиля открыл бы второй лист поверх
	val top by nav.currentBackStackEntryAsState()
	// Стартовый экран: профиль из уведомления, иначе последний открытый (если это включено в настройках).
	// Пока не решено, ничего не рисуем.
	val startRoute by produceState<String?>(initialValue = null) {
		val fromNotification = app.pendingDeepLink.value
		if (fromNotification != null) {
			value = Routes.profile(fromNotification.profileId)
			return@produceState
		}
		val openLast = app.settings.settings.first().openLastProfile
		value = app.registry.lastOpenedProfile()?.takeIf { openLast }?.let { Routes.profile(it.id) } ?: Routes.PROFILES
	}
	val start = startRoute ?: return
	SideEffect { onReady() }
	// Стек всегда начинается со списка профилей: назад из профиля возвращает к списку, а не закрывает приложение.
	// Профиль, открытый при запуске, добавляется поверх списка.
	LaunchedEffect(start) {
		if (start != Routes.PROFILES) nav.navigate(start) { launchSingleTop = true }
		// Стартовый стек собран: со следующего кадра переходы снова анимируются
		withFrameNanos { }
		motion.instant = false
	}
	// Уведомление, пришедшее, пока приложение открыто: переходим в профиль из него (при холодном старте маршрут уже стартовый)
	LaunchedEffect(pending) {
		val link = pending ?: return@LaunchedEffect
		app.pendingDeepLink.value = null
		deepLink = link
		// Маршрут у всех профилей один («profile/{id}»), поэтому launchSingleTop оставил бы открытым другой профиль.
		// Тот же профиль уже в стеке — возвращаемся к нему; другой — открываем поверх списка профилей.
		val open = nav.currentBackStack.value.lastOrNull { it.destination.route == Routes.PROFILE }
		if (open?.arguments?.getString("id") == link.profileId) {
			nav.popBackStack(open.destination.id, inclusive = false)
		} else {
			nav.navigate(Routes.profile(link.profileId)) { popUpTo(Routes.PROFILES) }
		}
	}
	// Сами переходы NavHost пустые: всё движение рисует NavScreen (см. NavMotion). Лямбды лишь сообщают направление.
	Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
		BackupTaskDialog()
		NavHost(
			nav,
			startDestination = Routes.PROFILES,
			enterTransition = { motion.forward(); EnterTransition.None },
			exitTransition = { motion.forward(); ExitTransition.KeepUntilTransitionsFinished },
			popEnterTransition = { motion.back(initialState.id); EnterTransition.None },
			popExitTransition = { motion.back(initialState.id); ExitTransition.KeepUntilTransitionsFinished },
			predictivePopEnterTransition = { motion.back(initialState.id); EnterTransition.None },
			predictivePopExitTransition = { motion.back(initialState.id); ExitTransition.KeepUntilTransitionsFinished },
		) {
			composable(Routes.PROFILES) { entry ->
				NavScreen(motion) {
					ProfilesScreen(
						onOpen = { id -> nav.navigateFrom(entry, Routes.profile(id)) },
						onCreated = { id -> nav.navigateFrom(entry, Routes.profile(id)) },
						onSettings = { nav.navigateFrom(entry, Routes.SETTINGS) },
						onEditProfile = { id -> nav.navigateFrom(entry, Routes.profileEdit(id)) },
					)
				}
			}
			composable(Routes.PROFILE, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
				val id = entry.arguments?.getString("id").orEmpty()
				val labsFocus by entry.savedStateHandle.getStateFlow<String?>(Routes.LABS_FOCUS, null).collectAsState()
				NavScreen(motion) {
					ProfileScreen(
						profileId = id,
						onOpenLabPanel = { panel, recognize -> nav.navigateFrom(entry, Routes.labPanel(id, panel, recognize)) },
						onOpenLabValue = { panel, key -> nav.navigateFrom(entry, Routes.labPanel(id, panel, focus = key)) },
						labsFocusRequest = labsFocus,
						onLabsFocusHandled = { entry.savedStateHandle[Routes.LABS_FOCUS] = null },
						deepLink = deepLink?.takeIf { it.profileId == id && top?.id == entry.id },
						onDeepLinkHandled = { deepLink = null },
						onBack = { nav.popFrom(entry) },
						onEditProfile = { nav.navigateFrom(entry, Routes.profileEdit(id)) },
						onSchedulesChanged = { reminders.rescheduleAll() },
						onMedicationChanged = { medicationId -> reminders.checkLowStock(id, medicationId) },
					)
				}
			}
			composable(Routes.PROFILE_EDIT, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
				val id = entry.arguments?.getString("id").orEmpty()
				NavScreen(motion) {
					ProfileTheme(id) {
						ProfileEditScreen(
							profileId = id,
							onBack = { nav.popFrom(entry) },
							onOpenHealthConnect = { nav.navigateFrom(entry, Routes.healthConnect(id)) },
							onOpenReferences = { nav.navigateFrom(entry, Routes.profileReferences(id)) },
						)
					}
				}
			}
			composable(Routes.HEALTH_CONNECT,arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
				val id = entry.arguments?.getString("id").orEmpty()
				NavScreen(motion) {
					ProfileTheme(id) { HealthConnectScreen(profileId = id, onBack = { nav.popFrom(entry) }) }
				}
			}
			composable(Routes.SETTINGS) { entry ->
				NavScreen(motion) {
					SettingsScreen(onBack = { nav.popFrom(entry) })
				}
			}
			composable(
				Routes.LAB_PANEL,
				arguments = listOf(
					navArgument("id") { type = NavType.StringType },
					navArgument("panel") { type = NavType.StringType },
					navArgument("recognize") { type = NavType.StringType; defaultValue = "" },
					navArgument("focus") { type = NavType.StringType; defaultValue = "" },
				),
			) { entry ->
				val id = entry.arguments?.getString("id").orEmpty()
				val panel = entry.arguments?.getString("panel").orEmpty()
				val recognize = entry.arguments?.getString("recognize").orEmpty()
				val focus = entry.arguments?.getString("focus").orEmpty()
				NavScreen(motion) {
					ProfileTheme(id) {
						com.example.openhealth.ui.labs.LabPanelScreen(
							profileId = id,
							panelId = panel,
							recognizeOnOpen = recognize,
							focusKey = focus,
							onBack = { nav.popFrom(entry) },
							onOpenPanel = { other, key -> nav.navigateFrom(entry, Routes.labPanel(id, other, focus = key)) },
						)
					}
				}
			}
			composable(Routes.PROFILE_REFERENCES, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
				val id = entry.arguments?.getString("id").orEmpty()
				NavScreen(motion) {
					ProfileTheme(id) {
						com.example.openhealth.ui.references.ReferencesScreen(
							profileId = id,
							onBack = { nav.popFrom(entry) },
							onCatalog = { nav.navigateFrom(entry, Routes.profileCatalog(id)) },
						)
					}
				}
			}
			composable(Routes.PROFILE_CATALOG, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
				val id = entry.arguments?.getString("id").orEmpty()
				NavScreen(motion) {
					ProfileTheme(id) { com.example.openhealth.ui.references.CatalogScreen(profileId = id, onBack = { nav.popFrom(entry) }) }
				}
			}
		}
	}
}
