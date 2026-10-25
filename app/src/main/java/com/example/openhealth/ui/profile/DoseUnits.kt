@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.openhealth.ui.profile

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.DoseUnit

/** Название единицы дозы (в строках приложения). */
@StringRes
internal fun doseUnitRes(unit: DoseUnit): Int = when (unit) {
	DoseUnit.PIECE -> R.string.unit_piece
	DoseUnit.TABLET -> R.string.unit_tablet
	DoseUnit.CAPSULE -> R.string.unit_capsule
	DoseUnit.ML -> R.string.unit_ml
	DoseUnit.DROP -> R.string.unit_drop
	DoseUnit.DOSE -> R.string.unit_dose
	DoseUnit.AMPOULE -> R.string.unit_ampoule
	DoseUnit.SACHET -> R.string.unit_sachet
	DoseUnit.PUFF -> R.string.unit_puff
	DoseUnit.IU -> R.string.unit_iu
	DoseUnit.MG -> R.string.unit_mg
	DoseUnit.G -> R.string.unit_g
	DoseUnit.MCG -> R.string.unit_mcg
	DoseUnit.ML_SOLUTION -> R.string.unit_ml_solution
	DoseUnit.APPLICATION -> R.string.unit_application
	DoseUnit.OTHER -> R.string.unit_other
}

/** Выбор единицы дозы: все варианты чипами, переносятся по строкам. */
@Composable
internal fun DoseUnitChips(selected: DoseUnit, onSelect: (DoseUnit) -> Unit) {
	FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
		DoseUnit.entries.forEach { unit ->
			FilterChip(
				selected = unit == selected,
				onClick = { onSelect(unit) },
				label = { Text(stringResource(doseUnitRes(unit))) },
			)
		}
	}
}
