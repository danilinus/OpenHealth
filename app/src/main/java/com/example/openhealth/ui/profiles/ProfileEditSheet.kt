@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profiles

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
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
import com.example.openhealth.ui.common.EditSheet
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
) {
	var name by remember { mutableStateOf(profile.name) }
	var avatar by remember { mutableStateOf(profile.avatarPath) }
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
			ProfileAvatar(name = name.ifBlank { profile.name }, path = avatar, size = 96.dp)
			Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
				OutlinedButton(onClick = { pick.launch("image/*") }) {
					Icon(Icons.Default.Photo, contentDescription = null)
					Text(stringResource(R.string.profile_photo_pick), modifier = Modifier.padding(start = 6.dp))
				}
				if (avatar != null) {
					OutlinedButton(onClick = {
						scope.launch {
							val old = avatar
							registry.setAvatar(profile.id, null)
							removeImage(old)
							avatar = null
							onAvatarChanged(null)
						}
					}) {
						Icon(Icons.Default.Delete, contentDescription = null)
						Text(stringResource(R.string.profile_photo_remove), modifier = Modifier.padding(start = 6.dp))
					}
				}
			}
		}
		OutlinedTextField(
			value = name,
			onValueChange = { name = it },
			singleLine = true,
			label = { Text(stringResource(R.string.name)) },
			modifier = Modifier.fillMaxWidth(),
		)
	}
}
