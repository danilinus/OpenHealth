package com.example.openhealth.data.backup

import com.example.openhealth.R
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class BackupTasksTest {
	private val done = BackupTask.Restored(RestoreResult(profiles = 2, created = 2, added = 5, settings = false, secretsOmitted = false), icon = null)

	/** Экран закрыли посреди восстановления: оба профиля всё равно восстанавливаются. */
	@Test
	fun leavingScreenDoesNotInterrupt() = runTest(UnconfinedTestDispatcher()) {
		val tasks = BackupTasks(backgroundScope)
		val screen = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job())
		val gate = CompletableDeferred<Unit>()
		val restored = mutableListOf<Int>()
		screen.launch {
			tasks.start(restoring = true) { progress ->
				for (n in 1..2) {
					progress(BackupTask.Running(restoring = true, profile = n, profiles = 2))
					if (n == 2) gate.await()
					restored += n
				}
				done
			}
		}
		screen.cancel()
		assertEquals(BackupTask.Running(restoring = true, profile = 2, profiles = 2), tasks.state.value)
		gate.complete(Unit)
		assertEquals(listOf(1, 2), restored)
		assertEquals(done, tasks.state.value)
	}

	/** Второй запуск, пока идёт первый, не начинается; итог хранится, пока его не закроют. */
	@Test
	fun oneAtATimeAndResultStays() = runTest(UnconfinedTestDispatcher()) {
		val tasks = BackupTasks(backgroundScope)
		val gate = CompletableDeferred<Unit>()
		assertTrue(tasks.start(restoring = true) { gate.await(); done })
		assertFalse(tasks.start(restoring = false) { error("не должно выполниться") })
		tasks.dismiss()
		assertEquals(BackupTask.Running(restoring = true), tasks.state.value)
		gate.complete(Unit)
		assertEquals(done, tasks.state.value)
		tasks.dismiss()
		assertNull(tasks.state.value)
	}

	@Test
	fun failureIsReportedAndNextStartWorks() = runTest(UnconfinedTestDispatcher()) {
		val tasks = BackupTasks(backgroundScope)
		val damaged = BackupException(R.string.backup_error_damaged)
		tasks.start(restoring = true) { throw damaged }
		assertEquals(BackupTask.Failed(damaged), tasks.state.value)
		assertTrue(tasks.start(restoring = true) { done })
		assertEquals(done, tasks.state.value)
	}
}
