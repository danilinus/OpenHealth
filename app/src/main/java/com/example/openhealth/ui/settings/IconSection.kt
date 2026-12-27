package com.example.openhealth.ui.settings

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.ui.common.FitText

/**
 * Предпросмотр адаптивной иконки: видна центральная часть слоёв (66 из 108 dp, безопасная зона),
 * как в лаунчере. Фон общий для всех значков, меняется только передний план.
 */
@Composable
fun AppIconPreview(icon: AppIcon, monet: Boolean, size: Dp = 64.dp, modifier: Modifier = Modifier) {
	Box(modifier.size(size).clip(RoundedCornerShape(size * 0.34f)), contentAlignment = Alignment.Center) {
		Image(painterResource(if (monet) R.drawable.logo_monet_bg else R.drawable.logo_bg), null, Modifier.fillMaxSize())
		Image(painterResource(if (monet) icon.monetForeground else icon.foreground), null, Modifier.requiredSize(size * 1.5f))
	}
}

/**
 * Выбор значка приложения. По умолчанию — обычные цвета; переключатель «Цвета Monet» перекрашивает значок в палитру обоев
 * (доступен с Android 12). Плитки показывают, как значок будет выглядеть в лаунчере.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun IconSection() {
	val context = LocalContext.current
	var choice by remember { mutableStateOf(AppIcons.current(context)) }
	val monetSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
	fun select(next: IconChoice) {
		if (next != choice) {
			AppIcons.apply(context, next)
			choice = next
		}
	}
	Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
		Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
			Surface(
				onClick = { if (monetSupported) select(choice.copy(monet = !choice.monet)) },
				enabled = monetSupported,
				shape = MaterialTheme.shapes.large,
				color = MaterialTheme.colorScheme.surfaceContainerHigh,
			) {
				Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
					Icon(Icons.Default.Palette, null)
					Column(Modifier.weight(1f)) {
						Text(stringResource(R.string.icon_monet), style = MaterialTheme.typography.titleMedium)
						Text(
							stringResource(if (monetSupported) R.string.icon_monet_hint else R.string.monet_unsupported),
							style = MaterialTheme.typography.bodySmall,
							color = MaterialTheme.colorScheme.onSurfaceVariant,
						)
					}
					Switch(checked = choice.monet && monetSupported, onCheckedChange = null, enabled = monetSupported)
				}
			}
			FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
				AppIcon.entries.forEach { icon ->
					val isSelected = icon == choice.icon
					Surface(
						onClick = { select(choice.copy(icon = icon)) },
						shape = MaterialTheme.shapes.large,
						color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
						modifier = Modifier.width(96.dp).then(
							if (isSelected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.large) else Modifier,
						),
					) {
						Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
							Box {
								AppIconPreview(icon, choice.monet, 64.dp)
								if (isSelected) {
									Box(
										Modifier.align(Alignment.TopEnd).size(22.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
										contentAlignment = Alignment.Center,
									) {
										Icon(Icons.Default.Check, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onPrimary)
									}
								}
							}
							FitText(
								stringResource(icon.nameRes),
								style = MaterialTheme.typography.labelLarge,
								textAlign = TextAlign.Center,
								modifier = Modifier.padding(top = 6.dp).padding(horizontal = 4.dp),
							)
						}
					}
				}
			}
			Text(
				stringResource(R.string.app_icon_hint),
				style = MaterialTheme.typography.bodySmall,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)
		}
	}
}
