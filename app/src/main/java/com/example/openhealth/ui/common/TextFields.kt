package com.example.openhealth.ui.common

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/**
 * Подсказка [hint] цветом [color] в пустом поле, видная и без фокуса (обычный placeholder под подписью поля виден только
 * в фокусе). Значением поля не становится.
 */
data class HintTransformation(val hint: String, val color: Color) : VisualTransformation {
	override fun filter(text: AnnotatedString): TransformedText =
		if (text.isNotEmpty() || hint.isEmpty()) TransformedText(text, OffsetMapping.Identity)
		else TransformedText(AnnotatedString(hint, SpanStyle(color = color)), AtStart)

	private object AtStart : OffsetMapping {
		override fun originalToTransformed(offset: Int) = 0
		override fun transformedToOriginal(offset: Int) = 0
	}
}

/**
 * Поле ввода приложения: `OutlinedTextField` со скруглением `shapes.large` и, где уместно, значком слева ([icon]) —
 * как «Заметка» в окне приёма. Все поля приложения — это поле, а не голый `OutlinedTextField`.
 */
@Composable
fun AppTextField(
	value: String,
	onValueChange: (String) -> Unit,
	modifier: Modifier = Modifier,
	icon: ImageVector? = null,
	enabled: Boolean = true,
	readOnly: Boolean = false,
	textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
	label: @Composable (() -> Unit)? = null,
	placeholder: @Composable (() -> Unit)? = null,
	leadingIcon: @Composable (() -> Unit)? = icon?.let { { Icon(it, contentDescription = null) } },
	trailingIcon: @Composable (() -> Unit)? = null,
	prefix: @Composable (() -> Unit)? = null,
	suffix: @Composable (() -> Unit)? = null,
	supportingText: @Composable (() -> Unit)? = null,
	isError: Boolean = false,
	visualTransformation: VisualTransformation = VisualTransformation.None,
	keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
	keyboardActions: KeyboardActions = KeyboardActions.Default,
	singleLine: Boolean = false,
	maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
	minLines: Int = 1,
	shape: Shape = MaterialTheme.shapes.large,
	colors: TextFieldColors = OutlinedTextFieldDefaults.colors(),
) {
	OutlinedTextField(
		value = value,
		onValueChange = onValueChange,
		modifier = modifier,
		enabled = enabled,
		readOnly = readOnly,
		textStyle = textStyle,
		label = label,
		placeholder = placeholder,
		leadingIcon = leadingIcon,
		trailingIcon = trailingIcon,
		prefix = prefix,
		suffix = suffix,
		supportingText = supportingText,
		isError = isError,
		visualTransformation = visualTransformation,
		keyboardOptions = keyboardOptions,
		keyboardActions = keyboardActions,
		singleLine = singleLine,
		maxLines = maxLines,
		minLines = minLines,
		shape = shape,
		colors = colors,
	)
}
