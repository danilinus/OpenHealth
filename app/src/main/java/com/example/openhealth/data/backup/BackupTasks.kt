package com.example.openhealth.data.backup

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Сохранение или восстановление копии: идёт или закончилось. Итог хранится, пока его не покажут пользователю. */
sealed interface BackupTask {
	/** Идёт: [profile] из [profiles] (с единицы; 0 — ещё готовится), [fraction] — доля работы 0..1. */
	data class Running(val restoring: Boolean, val profile: Int = 0, val profiles: Int = 0, val fraction: Float = 0f) : BackupTask

	data class Saved(val profiles: Int, val settings: Boolean) : BackupTask

	/** [icon] — имя значка из копии, см. `AppIcons.toRestore`. */
	data class Restored(val result: RestoreResult, val icon: String?) : BackupTask

	data class Failed(val message: String?) : BackupTask
}

/**
 * Выполняет работу с копией в [scope] приложения, а не экрана: уход с экрана настроек, прокрутка или поворот не должны
 * обрывать восстановление на середине (часть профилей осталась бы без данных). Экран только показывает [state].
 */
class BackupTasks(private val scope: CoroutineScope) {
	private val _state = MutableStateFlow<BackupTask?>(null)
	val state: StateFlow<BackupTask?> = _state.asStateFlow()

	/** Запускает [work]; `false` — предыдущая работа ещё идёт, новая не начата. */
	fun start(restoring: Boolean, work: suspend (progress: (BackupTask.Running) -> Unit) -> BackupTask): Boolean {
		val previous = _state.value
		if (previous is BackupTask.Running || !_state.compareAndSet(previous, BackupTask.Running(restoring))) return false
		scope.launch {
			_state.value = try {
				work { _state.value = it }
			} catch (e: Exception) {
				BackupTask.Failed(e.message)
			}
		}
		return true
	}

	/** Итог показан. Идущую работу не трогает. */
	fun dismiss() = _state.update { if (it is BackupTask.Running) it else null }
}
