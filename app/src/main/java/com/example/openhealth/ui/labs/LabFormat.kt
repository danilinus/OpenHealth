package com.example.openhealth.ui.labs

import com.example.openhealth.domain.UnitText
import com.example.openhealth.domain.Zone
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.LocalImage
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.example.openhealth.app
import kotlinx.coroutines.flow.map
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
		LabFlag.OUTSIDE -> R.string.labs_flag_outside
	},
)

/** Цвет значения по зоне: зелёная, жёлтая, оранжевая, красная; без нормы — основной цвет текста. */
@Composable
internal fun zoneColor(zone: Zone?): Color = zone?.let { com.example.openhealth.ui.common.zonePalette().of(it) } ?: MaterialTheme.colorScheme.onSurface

/** Текст референса («Норма: 4 – 5.6», «Норма: от 4», «Норма: соломенно-жёлтый, жёлтый»), `null`, если нормы нет. */
@Composable
internal fun referenceText(refMin: BigDecimal?, refMax: BigDecimal?, words: List<String> = emptyList()): String? {
	val range = when {
		words.isNotEmpty() -> words.joinToString(", ")
		// «До 0» — норма «не обнаружено»
		refMax != null && refMax.signum() == 0 && (refMin == null || refMin.signum() == 0) -> stringResource(R.string.labs_range_none)
		refMin != null && refMax != null -> stringResource(R.string.labs_range_both, formatAmount(refMin), formatAmount(refMax))
		refMin != null -> stringResource(R.string.labs_range_min, formatAmount(refMin))
		refMax != null -> stringResource(R.string.labs_range_max, formatAmount(refMax))
		else -> return null
	}
	return stringResource(R.string.labs_reference, range)
}

/** Значок набора анализов: его картинка, а без неё — значок анализов в круге (как у [com.example.openhealth.ui.common.ItemIcon]). */
@Composable
internal fun LabPanelIcon(imagePath: String?, modifier: Modifier = Modifier, size: Dp = 48.dp) {
	LocalImage(imagePath, size, modifier) {
		Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxSize()) {
			Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
				Icon(ActionIcons.analysis, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
			}
		}
	}
}

/** Результат как в бланке: «< 0.6 мг/л», «141 г/л» или текст («отрицательно»). */
internal fun resultText(value: java.math.BigDecimal?, comparator: com.example.openhealth.domain.LabComparator, text: String, unit: String): String {
	if (value == null) return text
	val number = listOf(comparator.symbol, formatAmount(value)).filter { it.isNotEmpty() }.joinToString(" ")
	return listOf(number, UnitText.display(unit)).filter { it.isNotBlank() }.joinToString(" ")
}

internal fun resultText(v: com.example.openhealth.domain.LabValue): String = resultText(v.value, v.comparator, v.text, v.unit)

/** Материал анализа словом; `null` — не указан. */
@Composable
internal fun specimenLabel(specimen: com.example.openhealth.domain.LabSpecimen): String? = when (specimen) {
	com.example.openhealth.domain.LabSpecimen.UNKNOWN -> null
	com.example.openhealth.domain.LabSpecimen.SERUM -> stringResource(R.string.lab_specimen_serum)
	com.example.openhealth.domain.LabSpecimen.PLASMA -> stringResource(R.string.lab_specimen_plasma)
	com.example.openhealth.domain.LabSpecimen.BLOOD -> stringResource(R.string.lab_specimen_blood)
	com.example.openhealth.domain.LabSpecimen.URINE -> stringResource(R.string.lab_specimen_urine)
	com.example.openhealth.domain.LabSpecimen.STOOL -> stringResource(R.string.lab_specimen_stool)
	com.example.openhealth.domain.LabSpecimen.SALIVA -> stringResource(R.string.lab_specimen_saliva)
	com.example.openhealth.domain.LabSpecimen.CSF -> stringResource(R.string.lab_specimen_csf)
	com.example.openhealth.domain.LabSpecimen.SWAB -> stringResource(R.string.lab_specimen_swab)
	com.example.openhealth.domain.LabSpecimen.SEMEN -> stringResource(R.string.lab_specimen_semen)
}

/**
 * Для кого берутся нормы справочника в профиле [profile]: пол, возраст, беременность и регион из настроек. `null` —
 * профиль животного (справочник о людях) или ещё не загружен.
 */
@Composable
fun rememberNormContext(profile: com.example.openhealth.domain.Profile?): com.example.openhealth.domain.NormContext? {
	val settings = androidx.compose.ui.platform.LocalContext.current.app.settings
	val regionFlow = androidx.compose.runtime.remember(settings) { settings.settings.map { it.catalogRegion } }
	val region by regionFlow.collectAsState(initial = null)
	if (profile == null || profile.kind != com.example.openhealth.domain.ProfileKind.HUMAN) return null
	return androidx.compose.runtime.remember(profile, region) { com.example.openhealth.domain.NormContext.of(profile, region) }
}
