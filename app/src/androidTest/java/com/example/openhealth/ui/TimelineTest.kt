package com.example.openhealth.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.ui.common.TimelineEntry
import com.example.openhealth.ui.common.timelineDays
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

/** Лента времени на выдуманных событиях: статусы, значения измерений и заголовки дней; снимок кладётся в кэш для просмотра. */
class TimelineTest {
	@get:Rule
	val rule = createComposeRule()

	@Test
	fun rendersDaysAndStatuses() {
		val today = LocalDate.now()
		val days = listOf(
			today to listOf(
				TimelineEntry(today.atTime(LocalTime.of(21, 5)), "Вымышленный препарат А", "Принято", DoseStatus.TAKEN),
				TimelineEntry(today.atTime(LocalTime.of(13, 40)), "Вымышленный препарат Б", "Пропущено", DoseStatus.SKIPPED),
				TimelineEntry(today.atTime(LocalTime.of(9, 0)), "Вымышленный препарат А", "Не принято", DoseStatus.MISSED),
			),
			today.minusDays(1) to listOf(
				TimelineEntry(today.minusDays(1).atTime(LocalTime.of(8, 15)), "Пульс", "72 уд/мин", null, icon = Icons.Default.MonitorHeart),
				TimelineEntry(today.minusDays(1).atTime(LocalTime.of(7, 30)), "Сон", "7 ч. 40 м.", null, icon = Icons.Default.MonitorHeart),
			),
		)
		rule.setContent {
			MaterialTheme {
				Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
					LazyColumn(Modifier.padding(16.dp), contentPadding = PaddingValues(0.dp)) {
						timelineDays(days) { MaterialTheme.colorScheme.background }
					}
				}
			}
		}
		rule.onNodeWithText("Сегодня").assertIsDisplayed()
		rule.onNodeWithText("Вчера").assertIsDisplayed()
		rule.onNodeWithText("7 ч. 40 м.").assertIsDisplayed()
		val image = rule.onRoot().captureToImage().asAndroidBitmap()
		val file = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "timeline.png")
		file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
	}
}
