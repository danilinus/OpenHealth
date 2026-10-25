package com.example.openhealth.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.MedicationForm

/** Векторная иконка формы препарата (одноцветная, красится через tint). */
@DrawableRes
fun MedicationForm.iconRes(): Int = when (this) {
	MedicationForm.TABLET -> R.drawable.form_tablet
	MedicationForm.CAPSULE -> R.drawable.form_capsule
	MedicationForm.DROP -> R.drawable.form_drop
	MedicationForm.INJECTION -> R.drawable.form_injection
	MedicationForm.SYRUP -> R.drawable.form_syrup
	MedicationForm.POWDER -> R.drawable.form_powder
	MedicationForm.OINTMENT -> R.drawable.form_ointment
	MedicationForm.SPRAY -> R.drawable.form_spray
	MedicationForm.INHALER -> R.drawable.form_inhaler
	MedicationForm.PATCH -> R.drawable.form_patch
	MedicationForm.OTHER -> R.drawable.form_other
}

/** Иконка формы препарата; цвет по умолчанию — цвет текста в текущей теме. */
@Composable
fun MedicationFormIcon(
	form: MedicationForm,
	modifier: Modifier = Modifier,
	size: Dp = 24.dp,
	tint: Color = Color.Unspecified,
) {
	Icon(
		painter = painterResource(form.iconRes()),
		contentDescription = null,
		modifier = modifier.size(size),
		tint = tint,
	)
}
