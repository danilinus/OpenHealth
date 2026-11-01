@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.summary

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.data.HealthRepository
import com.example.openhealth.data.report.ReportPdf
import kotlinx.coroutines.launch

/** Периоды отчёта, дней. */
private val ReportPeriods = listOf(7, 30, 90, 365)

/** Карточка «Отчёт для врача» в конце сводки: период в листе, PDF собирается на устройстве и уходит через «Поделиться». */
@Composable
fun ReportCard(repository: HealthRepository, profileName: String, modifier: Modifier = Modifier) {
	var open by remember { mutableStateOf(false) }
	Surface(onClick = { open = true }, modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
		Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
			Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(48.dp)) {
				Icon(Icons.Filled.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(12.dp))
			}
			Column(Modifier.weight(1f)) {
				Text(stringResource(R.string.report_button), style = MaterialTheme.typography.titleMediumEmphasized)
				Text(stringResource(R.string.report_button_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
			}
		}
	}
	if (open) ReportSheet(repository, profileName, onDismiss = { open = false })
}

@Composable
private fun ReportSheet(repository: HealthRepository, profileName: String, onDismiss: () -> Unit) {
	val context = LocalContext.current
	val scope = rememberCoroutineScope()
	var days by remember { mutableIntStateOf(30) }
	var busy by remember { mutableStateOf(false) }
	ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
		Column(
			Modifier.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp),
			verticalArrangement = Arrangement.spacedBy(16.dp),
		) {
			Text(stringResource(R.string.report_button), style = MaterialTheme.typography.headlineSmall)
			Text(stringResource(R.string.report_button_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
			Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				ReportPeriods.forEach { option ->
					FilterChip(selected = days == option, onClick = { days = option }, label = { Text(stringResource(R.string.summary_days, option)) })
				}
			}
			Button(
				shapes = ButtonDefaults.shapes(),
				enabled = !busy,
				modifier = Modifier.fillMaxWidth(),
				onClick = {
					busy = true
					scope.launch {
						try {
							val pdf = ReportPdf(context.applicationContext)
							val uri = pdf.write(pdf.load(repository, profileName, days))
							val send = Intent(Intent.ACTION_SEND)
								.setType("application/pdf")
								.putExtra(Intent.EXTRA_STREAM, uri)
								.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
							context.startActivity(Intent.createChooser(send, context.getString(R.string.report_share)))
							onDismiss()
						} finally {
							busy = false
						}
					}
				},
			) {
				if (busy) {
					CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
					Text(stringResource(R.string.report_creating), modifier = Modifier.padding(start = 8.dp))
				} else {
					Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
					Text(stringResource(R.string.report_create), modifier = Modifier.padding(start = 8.dp))
				}
			}
		}
	}
}
