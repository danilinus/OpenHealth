package com.example.openhealth.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.openhealth.app
import com.example.openhealth.ui.profile.ProfileScreen
import com.example.openhealth.ui.profiles.ProfilesScreen
import com.example.openhealth.ui.settings.SettingsScreen

private object Routes {
	const val PROFILES = "profiles"
	const val SETTINGS = "settings"
	const val PROFILE = "profile/{id}"

	fun profile(id: String) = "profile/$id"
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
fun AppNavigation() {
	val nav = rememberNavController()
	val reminders = LocalContext.current.app.reminders
	val motion = rememberNavMotion(nav)
	// Сами переходы NavHost пустые: всё движение рисует NavScreen (см. NavMotion). Лямбды лишь сообщают направление.
	Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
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
						onSettings = { nav.navigateFrom(entry, Routes.SETTINGS) },
					)
				}
			}
			composable(Routes.PROFILE, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
				val id = entry.arguments?.getString("id").orEmpty()
				NavScreen(motion) {
					ProfileScreen(
						profileId = id,
						onBack = { nav.popFrom(entry) },
						onSchedulesChanged = { reminders.rescheduleAll() },
						onMedicationChanged = { medicationId -> reminders.checkLowStock(id, medicationId) },
					)
				}
			}
			composable(Routes.SETTINGS) { entry ->
				NavScreen(motion) {
					SettingsScreen(onBack = { nav.popFrom(entry) })
				}
			}
		}
	}
}
