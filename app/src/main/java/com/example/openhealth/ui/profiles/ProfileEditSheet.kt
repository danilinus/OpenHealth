@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profiles

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.data.registry.ProfileRegistry
import com.example.openhealth.domain.Profile
import com.example.openhealth.domain.ProfileColorMode
import com.example.openhealth.ui.common.SwitchLine
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.draw.clip
import com.example.openhealth.domain.Sex
import com.example.openhealth.ui.common.ConnectedChoice
import androidx.compose.material3.MaterialTheme
import com.example.openhealth.ui.common.CornerTrash
import com.example.openhealth.ui.common.EditSheet
import com.example.openhealth.ui.common.PickerRow
import com.example.openhealth.ui.common.TimeDialog
import com.example.openhealth.ui.common.formatTime
import java.time.LocalTime
import com.example.openhealth.ui.common.ProfileAvatar
import com.example.openhealth.ui.common.removeImage
import com.example.openhealth.ui.common.rememberDirty
import com.example.openhealth.ui.common.storeImage
import kotlinx.coroutines.launch

/** Лист профиля: название и фото. Фото сохраняется сразу после выбора, название — по кнопке «Сохранить». */
@Composable
fun ProfileEditSheet(
	profile: Profile,
	registry: ProfileRegistry,
	context: Context,
	onRename: (String) -> Unit,
	onDismiss: () -> Unit,
	onAvatarChanged: suspend (String?) -> Unit = {},
	/** Ночной порог профиля и его смена; строка показывается, только если переданы оба. */
	nightThreshold: LocalTime? = null,
	onNightThreshold: ((LocalTime) -> Unit)? = null,
) {
	var name by remember { mutableStateOf(profile.name) }
	var picking by remember { mutableStateOf(false) }
	var avatar by remember { mutableStateOf(profile.avatarPath) }
	var sex by remember { mutableStateOf(profile.sex) }
	var colorMode by remember { mutableStateOf(profile.colorMode) }
	var colorSeed by remember { mutableStateOf(profile.colorSeed) }
	val scope = rememberCoroutineScope()
	val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
		if (uri != null) {
			// Выбор фото: сохраняем файл и обновляем реестр; старый файл удаляем
			scope.launch {
				val old = avatar
				val path = storeImage(context, "avatars", profile.id, uri)
				registry.setAvatar(profile.id, path)
				removeImage(old)
				avatar = path
				onAvatarChanged(path)
			}
		}
	}
	EditSheet(
		title = stringResource(R.string.profile_edit_title),
		saveLabel = stringResource(R.string.save),
		saveEnabled = name.isNotBlank(),
		onDismiss = onDismiss,
		onSave = { onRename(name.trim()) },
		dirty = rememberDirty(name),
	) {
		Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
			Box {
				ProfileAvatar(name = name.ifBlank { profile.name }, path = avatar, size = 96.dp)
				if (avatar != null) {
					CornerTrash(
						description = stringResource(R.string.profile_photo_remove),
						onClick = {
							scope.launch {
								val old = avatar
								registry.setAvatar(profile.id, null)
								removeImage(old)
								avatar = null
								onAvatarChanged(null)
							}
						},
						modifier = Modifier.align(Alignment.TopEnd),
					)
				}
			}
			OutlinedButton(onClick = { pick.launch("image/*") }) {
				Icon(Icons.Default.Photo, contentDescription = null)
				Text(stringResource(R.string.profile_photo_pick), modifier = Modifier.padding(start = 6.dp))
			}
		}
		OutlinedTextField(
			value = name,
			onValueChange = { name = it },
			singleLine = true,
			label = { Text(stringResource(R.string.name)) },
			modifier = Modifier.fillMaxWidth(),
		)
		Text(stringResource(R.string.sex_label), style = MaterialTheme.typography.labelLarge)
		ConnectedChoice(
			options = listOf(
				Sex.UNSPECIFIED to stringResource(R.string.sex_unspecified),
				Sex.FEMALE to stringResource(R.string.sex_female),
				Sex.MALE to stringResource(R.string.sex_male),
			),
			selected = sex,
			// Пол сохраняется сразу: от него зависят доступные симптомы и цикл
			onSelect = { sex = it; scope.launch { registry.setSex(profile.id, it) } },
			modifier = Modifier.fillMaxWidth(),
		)
		// Цвета профиля: Monet (цвета системы) или схема Material 3 из выбранного цвета; применяются сразу
		Text(stringResource(R.string.profile_colors), style = MaterialTheme.typography.labelLarge)
		if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
			SwitchLine(
				title = stringResource(R.string.profile_colors_monet),
				checked = colorMode == ProfileColorMode.MONET,
				onCheckedChange = {
					colorMode = if (it) ProfileColorMode.MONET else if (colorSeed != null) ProfileColorMode.CUSTOM else ProfileColorMode.APP
					scope.launch { registry.setColors(profile.id, colorMode, colorSeed) }
				},
			)
		}
		if (colorMode != ProfileColorMode.MONET) {
			ProfilePalette(
				seed = colorSeed.takeIf { colorMode == ProfileColorMode.CUSTOM },
				onPick = { picked ->
					colorSeed = picked ?: colorSeed
					colorMode = if (picked == null) ProfileColorMode.APP else ProfileColorMode.CUSTOM
					scope.launch { registry.setColors(profile.id, colorMode, colorSeed) }
				},
			)
		}
		if (nightThreshold != null && onNightThreshold != null) {
			PickerRow(stringResource(R.string.night_threshold), formatTime(nightThreshold), onClick = { picking = true }, modifier = Modifier.fillMaxWidth())
		}
		HealthConnectSection(profile.id, context)
	}
	if (picking && nightThreshold != null && onNightThreshold != null) {
		TimeDialog(initial = nightThreshold, onConfirm = { onNightThreshold(it); picking = false }, onDismiss = { picking = false })
	}
}

/**
 * Палитра цветов профиля: первый кружок — «как в приложении», остальные — исходные цвета схемы Material 3. Выбранный отмечен
 * галочкой. Цвета палитры — данные выбора, а не цвета интерфейса.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ProfilePalette(seed: Int?, onPick: (Int?) -> Unit) {
	val outline = MaterialTheme.colorScheme.outline
	androidx.compose.foundation.layout.FlowRow(
		horizontalArrangement = Arrangement.spacedBy(10.dp),
		verticalArrangement = Arrangement.spacedBy(10.dp),
	) {
		// «Как в приложении»: кружок с контуром цвета текущей темы
		androidx.compose.foundation.layout.Box(
			Modifier
				.size(40.dp)
				.clip(androidx.compose.foundation.shape.CircleShape)
				.background(MaterialTheme.colorScheme.primaryContainer)
				.border(if (seed == null) 3.dp else 1.dp, if (seed == null) MaterialTheme.colorScheme.primary else outline, androidx.compose.foundation.shape.CircleShape)
				.clickable { onPick(null) },
			contentAlignment = Alignment.Center,
		) {
			if (seed == null) Icon(Icons.Default.Check, contentDescription = stringResource(R.string.profile_colors_app), tint = MaterialTheme.colorScheme.onPrimaryContainer)
		}
		com.example.openhealth.ui.theme.ProfileSeedPalette.forEach { color ->
			val selected = seed == color
			androidx.compose.foundation.layout.Box(
				Modifier
					.size(40.dp)
					.clip(androidx.compose.foundation.shape.CircleShape)
					.background(androidx.compose.ui.graphics.Color(color))
					.then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, androidx.compose.foundation.shape.CircleShape) else Modifier)
					.clickable { onPick(color) },
				contentAlignment = Alignment.Center,
			) {
				if (selected) Icon(Icons.Default.Check, contentDescription = null, tint = androidx.compose.ui.graphics.Color.White)
			}
		}
	}
}
