package com.example.openhealth.ui.labs

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.example.openhealth.R
import com.example.openhealth.domain.LabFlag
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.normalizeAmount
import java.math.BigDecimal

/** Число из текстового поля анализа: `null`, если поле пустое или не число. */
internal fun String.toLabAmount(): BigDecimal? = normalizeAmount(this).toBigDecimalOrNull()

/** Подпись положения относительно референса. */
@Composable
internal fun flagText(flag: LabFlag): String = stringResource(
	when (flag) {
		LabFlag.BELOW -> R.string.labs_flag_below
		LabFlag.ABOVE -> R.string.labs_flag_above
		LabFlag.NORMAL -> R.string.labs_flag_normal
		LabFlag.NO_REFERENCE -> R.string.labs_flag_none
	},
)

/** Цвет значения: вне референса подсвечивается — выше нормы `error`, ниже — `tertiary`. */
@Composable
internal fun flagColor(flag: LabFlag): Color = when (flag) {
	LabFlag.ABOVE -> MaterialTheme.colorScheme.error
	LabFlag.BELOW -> MaterialTheme.colorScheme.tertiary
	LabFlag.NORMAL -> MaterialTheme.colorScheme.primary
	LabFlag.NO_REFERENCE -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** Текст референса («Норма: 4 – 5.6», «Норма: от 4»), `null`, если границ нет. */
@Composable
internal fun referenceText(refMin: BigDecimal?, refMax: BigDecimal?): String? {
	val range = when {
		refMin != null && refMax != null -> stringResource(R.string.labs_range_both, formatAmount(refMin), formatAmount(refMax))
		refMin != null -> stringResource(R.string.labs_range_min, formatAmount(refMin))
		refMax != null -> stringResource(R.string.labs_range_max, formatAmount(refMax))
		else -> return null
	}
	return stringResource(R.string.labs_reference, range)
}
