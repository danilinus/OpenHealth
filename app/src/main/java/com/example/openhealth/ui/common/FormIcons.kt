package com.example.openhealth.ui.common

import androidx.compose.material3.LocalContentColor
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import com.example.openhealth.domain.Medication
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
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
	MedicationForm.CREAM -> R.drawable.form_cream
	MedicationForm.GEL -> R.drawable.form_gel
	MedicationForm.SERUM -> R.drawable.form_serum
	MedicationForm.LOZENGE -> R.drawable.form_lozenge
	MedicationForm.SUPPOSITORY -> R.drawable.form_suppository
	MedicationForm.SHAMPOO -> R.drawable.form_shampoo
	MedicationForm.OTHER -> R.drawable.form_other
}

/**
 * Иконка формы препарата; цвет по умолчанию — цвет содержимого вокруг (`LocalContentColor`). Без явного цвета вектор
 * рисовался бы своим чёрным и пропадал на тёмном фоне.
 */
@Composable
fun MedicationFormIcon(
	form: MedicationForm,
	modifier: Modifier = Modifier,
	size: Dp = 24.dp,
	tint: Color = LocalContentColor.current,
) {
	Icon(
		painter = painterResource(form.iconRes()),
		contentDescription = null,
		modifier = modifier.size(size),
		tint = tint,
	)
}

/** Значок препарата в начале строки: его картинка, а без неё — иконка формы в круге (как [ItemIcon]). */
@Composable
fun MedicationIcon(medication: Medication, modifier: Modifier = Modifier, size: Dp = 48.dp) {
	LocalImage(medication.imagePath, size, modifier) {
		Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxSize()) {
			Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
				MedicationFormIcon(medication.form, size = size / 2, tint = MaterialTheme.colorScheme.primary)
			}
		}
	}
}

/** Маленькая корзина на краю изображения: удаляет своё фото или картинку. Ставится в `Box` с `Alignment.TopEnd`. */
@Composable
fun CornerTrash(description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
	Surface(
		onClick = onClick,
		shape = CircleShape,
		color = MaterialTheme.colorScheme.surfaceContainerHighest,
		contentColor = MaterialTheme.colorScheme.error,
		shadowElevation = 2.dp,
		modifier = modifier.size(32.dp),
	) {
		Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
			Icon(Icons.Default.Delete, contentDescription = description, modifier = Modifier.size(18.dp))
		}
	}
}
