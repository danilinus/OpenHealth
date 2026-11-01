package com.example.openhealth.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.example.openhealth.ui.common.HorizontalNumberWheel
import com.example.openhealth.ui.common.WheelPicker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test

/** Колёса выбора на выдуманных значениях: начальное значение видно, прокрутка меняет выбор, значения вне диапазона поправляются. */
class WheelPickerTest {
	@get:Rule
	val rule = createComposeRule()

	@Test
	fun initialValueIsShown() {
		rule.setContent {
			MaterialTheme {
				Box(Modifier.width(120.dp).height(200.dp)) {
					WheelPicker(items = (50..90).map { it.toString() }, selectedIndex = 20, onSelected = {})
				}
			}
		}
		rule.onNodeWithText("70").assertIsDisplayed()
	}

	@Test
	fun swipeChangesSelection() {
		var selected = 20
		rule.setContent {
			MaterialTheme {
				Box(Modifier.width(120.dp).height(200.dp)) {
					WheelPicker(items = (50..90).map { it.toString() }, selectedIndex = selected, onSelected = { selected = it })
				}
			}
		}
		rule.onNodeWithText("70").performTouchInput { swipeUp() }
		rule.waitForIdle()
		assertNotEquals(20, selected)
	}

	@Test
	fun horizontalWheelClampsOutOfRangeValue() {
		var value by mutableStateOf("500")
		rule.setContent {
			MaterialTheme { HorizontalNumberWheel(label = "Дней", value = value, onValue = { value = it }, range = 1..120) }
		}
		rule.waitForIdle()
		assertEquals("120", value)
	}

	@Test
	fun horizontalWheelFillsEmptyValue() {
		var value by mutableStateOf("")
		rule.setContent {
			MaterialTheme { HorizontalNumberWheel(label = "Дней", value = value, onValue = { value = it }, range = 3..30) }
		}
		rule.waitForIdle()
		assertEquals("3", value)
	}
}
