package com.example.openhealth.ui.common

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Подпись в одну строку там, где место ограничено (кнопки, плитки): длинный перевод уменьшается до [minFontSize],
 * а не обрезается посреди слова. Что не помещается и тогда, кончается многоточием.
 */
@Composable
fun FitText(
	text: String,
	modifier: Modifier = Modifier,
	style: TextStyle = LocalTextStyle.current,
	color: Color = Color.Unspecified,
	textAlign: TextAlign? = null,
	minFontSize: TextUnit = 9.sp,
) = Text(
	text,
	modifier = modifier,
	color = color,
	textAlign = textAlign,
	style = style,
	maxLines = 1,
	softWrap = false,
	overflow = TextOverflow.Ellipsis,
	autoSize = TextAutoSize.StepBased(minFontSize = minFontSize, maxFontSize = style.fontSize, stepSize = 0.5.sp),
)
