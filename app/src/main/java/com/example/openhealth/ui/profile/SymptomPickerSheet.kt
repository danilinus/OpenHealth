@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.example.openhealth.ui.profile

import com.example.openhealth.ui.common.AppTextField
import androidx.compose.foundation.background
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.Sex
import com.example.openhealth.domain.Symptom
import com.example.openhealth.domain.SymptomCategory
import com.example.openhealth.domain.Symptoms
import com.example.openhealth.ui.common.DiscardGuardSheet
import com.example.openhealth.ui.common.LocalSheetClose
import com.example.openhealth.ui.common.SymptomChip
import com.example.openhealth.ui.common.symptomCategoryName
import com.example.openhealth.ui.common.symptomName

/** Больше стольких отметок за раз счётчик не показывает. */
private const val MAX_COUNT = 99

/**
 * Выбор отметок дня (симптомы, привычки, интимная жизнь…). Сверху — уже отмеченное в виде капсул с крестиком, чтобы
 * снять отметку из любого места списка. Ниже — поиск, «Избранное» (долгое нажатие на капсулу открывает меню), «Частые»
 * и группы со своим цветом; расстояния между строками плотные. Касание отмеченной капсулы со счётчиком (кофе, секс)
 * прибавляет количество. В группе «Месячные» выбирается один вариант. Женские группы — только профилям женского пола.
 * [selected] — отмеченное за день: ключ → количество.
 */
@Composable
fun SymptomPickerSheet(
	/** Отметка, к которой прокрутить список при открытии (из капсулы в «Дневнике»). */
	focus: String? = null,
	sex: Sex,
	selected: Map<String, Int>,
	favorites: List<String>,
	onToggleFavorite: (String) -> Unit,
	usage: Map<String, Int>,
	onDismiss: () -> Unit,
	onSave: (Map<String, Int>) -> Unit,
) {
	val context = LocalContext.current
	val available = remember(sex) { Symptoms.availableFor(sex) }
	val names = remember(available) { available.associate { it.key to context.getString(symptomName(it.key)) } }
	var chosen by remember { mutableStateOf(selected) }
	var query by remember { mutableStateOf("") }
	// Касание отмеченной капсулы наверху прокручивает список так, что её место (в своей группе) оказывается в центре
	val anchors = remember { mutableMapOf<String, ChipAnchor>() }
	var viewportPx by remember { mutableIntStateOf(0) }
	var scrollTarget by remember { mutableStateOf(focus) }
	LaunchedEffect(scrollTarget, query) {
		val target = scrollTarget ?: return@LaunchedEffect
		// ждём кадр: после сброса поиска список перестраивается
		withFrameNanos { }
		// при открытии окно ещё выезжает и список не измерен: ждём, пока появится размер
		if (viewportPx == 0) kotlinx.coroutines.delay(250)
		// Прокрутка так, чтобы капсула оказалась в центре видимой части списка
		runCatching {
			anchors[target]?.let { anchor ->
				val half = viewportPx / 2f
				anchor.requester.bringIntoView(Rect(0f, anchor.height / 2f - half, 1f, anchor.height / 2f + half))
			}
		}
		scrollTarget = null
	}
	val favoriteSymptoms = remember(favorites, available) { favorites.mapNotNull { key -> available.firstOrNull { it.key == key } } }
	val frequent = remember(usage, available, favorites) { Symptoms.favorites(usage, available, 8).filter { it.key !in favorites }.take(6) }

	fun tap(symptom: Symptom) {
		val current = chosen[symptom.key]
		chosen = when {
			current == null -> {
				// Группа с одним вариантом (интенсивность месячных): выбор заменяет прежний
				val others = if (symptom.category.exclusive) available.filter { it.category == symptom.category }.map { it.key }.toSet() else emptySet()
				(chosen - others) + (symptom.key to 1)
			}
			symptom.countable -> chosen + (symptom.key to (current + 1).coerceAtMost(MAX_COUNT))
			else -> chosen - symptom.key
		}
	}

	fun remove(key: String) { chosen = chosen - key }

	fun lessCount(key: String) {
		val current = chosen[key] ?: return
		chosen = if (current > 1) chosen + (key to current - 1) else chosen - key
	}

	DiscardGuardSheet(dirty = chosen != selected, onDismiss = onDismiss) {
		Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
			Text(stringResource(R.string.symptoms_title), style = MaterialTheme.typography.headlineSmall)
			AppTextField(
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
			// Отмеченное всегда на виду: крестик снимает отметку, прокручивать список не нужно
			if (chosen.isNotEmpty()) {
				Column(
					Modifier
						.fillMaxWidth()
						.clip(MaterialTheme.shapes.large)
						.background(MaterialTheme.colorScheme.surfaceContainer)
						.padding(horizontal = 10.dp, vertical = 8.dp),
					verticalArrangement = Arrangement.spacedBy(4.dp),
				) {
					Text(stringResource(R.string.symptoms_selected, chosen.size), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
					FlowRow(
						Modifier.heightIn(max = 112.dp).verticalScroll(rememberScrollState()),
						horizontalArrangement = Arrangement.spacedBy(6.dp),
						verticalArrangement = Arrangement.spacedBy(4.dp),
					) {
						chosen.forEach { (key, count) ->
							val symptom = Symptoms.find(key)
							SymptomChip(
								key,
								selected = true,
								category = symptom?.category ?: SymptomCategory.GENERAL,
								onClick = { query = ""; scrollTarget = key },
								count = count,
								onRemove = { remove(key) },
							)
						}
					}
				}
			}
			Column(
				Modifier.weight(1f, fill = false).onSizeChanged { viewportPx = it.height }.verticalScroll(rememberScrollState()),
				verticalArrangement = Arrangement.spacedBy(10.dp),
			) {
				val needle = query.trim().lowercase()
				if (needle.isNotEmpty()) {
					val found = available.filter { names.getValue(it.key).lowercase().contains(needle) }
					if (found.isEmpty()) {
						Text(stringResource(R.string.symptoms_not_found), color = MaterialTheme.colorScheme.onSurfaceVariant)
					} else {
						SymptomGroup(null, found, chosen, favorites, ::tap, onToggleFavorite, ::lessCount, anchors)
					}
				} else {
					if (favoriteSymptoms.isNotEmpty()) {
						SymptomGroup(stringResource(R.string.symptoms_favorites), favoriteSymptoms, chosen, favorites, ::tap, onToggleFavorite, ::lessCount)
					} else {
						Text(stringResource(R.string.symptoms_favorites_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
					}
					if (frequent.isNotEmpty()) SymptomGroup(stringResource(R.string.symptoms_frequent), frequent, chosen, favorites, ::tap, onToggleFavorite, ::lessCount)
					SymptomCategory.entries.forEach { category ->
						val items = available.filter { it.category == category }
						if (items.isNotEmpty()) SymptomGroup(stringResource(symptomCategoryName(category)), items, chosen, favorites, ::tap, onToggleFavorite, ::lessCount, anchors)
					}
				}
			}
			val close = LocalSheetClose.current
			Button(shapes = ButtonDefaults.shapes(), onClick = { close { onSave(chosen) } }, modifier = Modifier.fillMaxWidth()) {
				Text(stringResource(R.string.save))
			}
		}
	}
}

@Composable
private fun SymptomGroup(
	title: String?,
	items: List<Symptom>,
	chosen: Map<String, Int>,
	favorites: List<String>,
	onTap: (Symptom) -> Unit,
	onToggleFavorite: (String) -> Unit,
	onLess: (String) -> Unit,
	/** Ориентиры для прокрутки к капсуле; `null` — группа без них (избранное и частые дублируют капсулы из групп). */
	anchors: MutableMap<String, ChipAnchor>? = null,
) {
	Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
		if (title != null) Text(title, style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.primary)
		FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
			items.forEach { symptom ->
				var menu by remember { mutableStateOf(false) }
				val count = chosen[symptom.key]
				val favorite = symptom.key in favorites
				Box(
					if (anchors != null) {
						val anchor = anchors.getOrPut(symptom.key) { ChipAnchor() }
						Modifier.onSizeChanged { anchor.height = it.height }.bringIntoViewRequester(anchor.requester)
					} else {
						Modifier
					},
				) {
					SymptomChip(
						symptom.key,
						selected = count != null,
						category = symptom.category,
						onClick = { onTap(symptom) },
						count = count ?: 1,
						onLongClick = { menu = true },
					)
					DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
						DropdownMenuItem(
							text = { Text(stringResource(if (favorite) R.string.favorite_remove else R.string.favorite_add)) },
							leadingIcon = { Icon(if (favorite) Icons.Default.Star else Icons.Default.StarBorder, contentDescription = null) },
							onClick = { menu = false; onToggleFavorite(symptom.key) },
						)
						if (symptom.countable && (count ?: 0) > 0) {
							DropdownMenuItem(text = { Text(stringResource(R.string.mark_count_less)) }, onClick = { menu = false; onLess(symptom.key) })
						}
					}
				}
			}
		}
	}
}

/** Ориентир капсулы в списке: по нему список прокручивается к ней. [height] — высота капсулы в пикселях. */
private class ChipAnchor {
	val requester = BringIntoViewRequester()
	var height = 0
}
