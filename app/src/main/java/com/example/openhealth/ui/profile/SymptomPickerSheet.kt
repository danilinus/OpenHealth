@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.Sex
import com.example.openhealth.domain.Symptom
import com.example.openhealth.domain.SymptomCategory
import com.example.openhealth.domain.Symptoms
import com.example.openhealth.ui.common.SymptomChip
import com.example.openhealth.ui.common.symptomCategoryName
import com.example.openhealth.ui.common.symptomName

/**
 * Выбор симптомов дня. Сверху поиск и «Частые» (самые отмечаемые, а пока их мало — типичные), ниже группы с цветом
 * у каждой; симптом — капсула со значком и названием. В группе «Месячные» выбирается один вариант (интенсивность).
 * Женские группы доступны только профилям женского пола. [selected] — уже отмеченное за день.
 */
@Composable
fun SymptomPickerSheet(
	sex: Sex,
	selected: Set<String>,
	usage: Map<String, Int>,
	onDismiss: () -> Unit,
	onSave: (Set<String>) -> Unit,
) {
	val context = LocalContext.current
	val available = remember(sex) { Symptoms.availableFor(sex) }
	val names = remember(available) { available.associate { it.key to context.getString(symptomName(it.key)) } }
	var chosen by remember { mutableStateOf(selected) }
	var query by remember { mutableStateOf("") }
	val favorites = remember(usage, available) { Symptoms.favorites(usage, available) }

	fun toggle(symptom: Symptom) {
		chosen = if (symptom.key in chosen) {
			chosen - symptom.key
		} else {
			// Группа с одним вариантом (интенсивность месячных): выбор заменяет прежний
			val others = if (symptom.category.exclusive) available.filter { it.category == symptom.category }.map { it.key }.toSet() else emptySet()
			chosen - others + symptom.key
		}
	}

	ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
		Column(Modifier.navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
			Text(stringResource(R.string.symptoms_title), style = MaterialTheme.typography.headlineSmall)
			OutlinedTextField(
				value = query,
				onValueChange = { query = it },
				singleLine = true,
				placeholder = { Text(stringResource(R.string.symptoms_search)) },
				leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
				trailingIcon = {
					if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.clear)) }
				},
				modifier = Modifier.fillMaxWidth(),
			)
			Column(
				Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
				verticalArrangement = Arrangement.spacedBy(16.dp),
			) {
				val needle = query.trim().lowercase()
				if (needle.isNotEmpty()) {
					val found = available.filter { names.getValue(it.key).lowercase().contains(needle) }
					if (found.isEmpty()) {
						Text(stringResource(R.string.symptoms_not_found), color = MaterialTheme.colorScheme.onSurfaceVariant)
					} else {
						SymptomGroup(null, found, chosen, ::toggle)
					}
				} else {
					SymptomGroup(stringResource(R.string.symptoms_frequent), favorites, chosen, ::toggle)
					SymptomCategory.entries.forEach { category ->
						val items = available.filter { it.category == category }
						if (items.isNotEmpty()) SymptomGroup(stringResource(symptomCategoryName(category)), items, chosen, ::toggle)
					}
				}
			}
			Button(shapes = ButtonDefaults.shapes(), onClick = { onSave(chosen) }, modifier = Modifier.fillMaxWidth()) {
				Text(stringResource(R.string.save))
			}
		}
	}
}

@Composable
private fun SymptomGroup(title: String?, items: List<Symptom>, chosen: Set<String>, onToggle: (Symptom) -> Unit) {
	Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
		if (title != null) Text(title, style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.primary)
		FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
			items.forEach { symptom ->
				SymptomChip(symptom.key, selected = symptom.key in chosen, category = symptom.category, onClick = { onToggle(symptom) })
			}
		}
	}
}
