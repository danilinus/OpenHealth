package com.example.openhealth.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp

/**
 * Отметка приёма, по которому ничего не отмечено: нейтральный вопросительный знак вместо красного крестика. Крестик остаётся
 * за приёмом, который пользователь сам пропустил, — здесь про приём неизвестно, был он или нет.
 */
@Composable
fun MissedMark(tint: Color, size: Dp, modifier: Modifier = Modifier) {
	Box(modifier.size(size), contentAlignment = Alignment.Center) {
		Text(
			"?",
			color = tint,
			textAlign = TextAlign.Center,
			style = TextStyle(
				fontSize = (size.value * 0.95f).sp,
				lineHeight = (size.value * 0.95f).sp,
				fontWeight = FontWeight.Bold,
				lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
			),
		)
	}
}
