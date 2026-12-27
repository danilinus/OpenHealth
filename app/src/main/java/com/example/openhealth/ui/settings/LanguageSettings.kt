package com.example.openhealth.ui.settings

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import java.util.Locale

/** Языки, на которые переведён интерфейс: те же, что в `res/xml/locales_config.xml` (сверяет тест). */
internal val AppLanguages = listOf("en", "ru", "es", "de", "fr", "pt")

/** Свой язык приложения система хранит начиная с Android 13; раньше приложение идёт за языком телефона. */
internal val languageChoiceSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

/** Название языка на нём самом: «Deutsch», «Русский». */
private fun languageName(tag: String): String {
	val locale = Locale.forLanguageTag(tag)
	return locale.getDisplayLanguage(locale).replaceFirstChar { it.titlecase(locale) }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun chosenLanguage(context: Context): String? =
	context.getSystemService(LocaleManager::class.java).applicationLocales.takeIf { !it.isEmpty }?.get(0)?.language

/** Строка «Язык» настроек и выбор языка: общий с системным экраном «Языки приложений». */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
internal fun LanguageRow(index: Int, count: Int) {
	val context = LocalContext.current
	var open by remember { mutableStateOf(false) }
	val chosen = chosenLanguage(context)
	val system = stringResource(R.string.language_system)
	SegmentedListItem(
		onClick = { open = true },
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = com.example.openhealth.ui.common.rowColors(),
		leadingContent = { Icon(Icons.Rounded.Language, contentDescription = null) },
		supportingContent = { Text(chosen?.let(::languageName) ?: system) },
	) { Text(stringResource(R.string.language)) }
	if (!open) return
	AlertDialog(
		onDismissRequest = { open = false },
		title = { Text(stringResource(R.string.language)) },
		text = {
			Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
				(listOf<String?>(null) + AppLanguages).forEach { tag ->
					Row(
						Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = tag == chosen, role = Role.RadioButton) {
							open = false
							// Система пересоздаёт экран уже на новом языке
							context.getSystemService(LocaleManager::class.java).applicationLocales =
								tag?.let(LocaleList::forLanguageTags) ?: LocaleList.getEmptyLocaleList()
						},
						verticalAlignment = Alignment.CenterVertically,
					) {
						RadioButton(selected = tag == chosen, onClick = null)
						Spacer(Modifier.width(16.dp))
						Text(tag?.let(::languageName) ?: system, style = MaterialTheme.typography.bodyLarge)
					}
				}
			}
		},
		confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.cancel)) } },
	)
}
