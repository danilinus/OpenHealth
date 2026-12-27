@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.summary

import com.example.openhealth.ui.common.localFormat
import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import com.example.openhealth.app
import com.example.openhealth.data.report.DoseOutcome
import com.example.openhealth.data.report.ReportLabels
import com.example.openhealth.data.report.ReportOptions
import com.example.openhealth.data.report.ReportSource
import com.example.openhealth.domain.LabSpecimen
import com.example.openhealth.ui.common.DateField
import com.example.openhealth.ui.common.FormSection
import com.example.openhealth.ui.common.SwitchLine
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.formatFieldValue
import com.example.openhealth.ui.common.formatShortDate
import com.example.openhealth.ui.common.isDailyTotal
import com.example.openhealth.ui.common.symptomName
import com.example.openhealth.ui.profile.doseUnitRes
import java.time.LocalDate
import java.time.format.DateTimeFormatter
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
import com.example.openhealth.ui.common.FitText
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

/** Настройки вида отчёта, которые запоминаются. NO_… — выключенное: у тех, кто уже сохранял вид, заголовок и колонтитул остаются. */
private enum class ReportFlag { TABLES, TOTALS, CHARTS, TIME, NOTES, DAILY, NEWEST, NAME, LARGE, NO_TITLE, NO_FOOTER }

private val DefaultFlags = setOf(ReportFlag.TABLES, ReportFlag.TIME, ReportFlag.NAME)

/**
 * Настройки отчёта: период (готовый или любые две даты), что включить — измерения, препараты, наборы анализов, отметки, —
 * и вид. По умолчанию включено всё, что есть за период, кроме отметок дня: их включают сами. Вид запоминается.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReportSheet(repository: HealthRepository, profileName: String, onDismiss: () -> Unit) {
	val context = LocalContext.current
	val app = context.app
	val scope = rememberCoroutineScope()
	val today = remember { LocalDate.now() }
	var from by rememberSaveable { mutableStateOf(today.minusDays(29)) }
	var to by rememberSaveable { mutableStateOf(today) }
	// Снятые галочки: так всё, что появится при смене периода, включено, а снятое остаётся снятым
	var off by rememberSaveable { mutableStateOf(listOf<String>()) }
	var symptoms by rememberSaveable { mutableStateOf(false) }
	var busy by remember { mutableStateOf(false) }
	var source by remember { mutableStateOf<ReportSource?>(null) }
	val saved by app.settings.settings.collectAsState(initial = null)
	val flags = saved?.reportFlags?.mapNotNull { name -> ReportFlag.entries.firstOrNull { it.name == name } }?.toSet() ?: DefaultFlags
	fun set(flag: ReportFlag, on: Boolean) {
		scope.launch { app.settings.setReportFlags((if (on) flags + flag else flags - flag).map { it.name }.toSet()) }
	}
	val pdf = remember { ReportPdf(context.applicationContext) }
	val labels = reportLabels()
	LaunchedEffect(from, to) {
		app.catalog.load()
		source = pdf.load(repository, app.catalog.catalog.value, from, to)
	}
	val loaded = source?.takeIf { it.from == from && it.to == to }
	val shown = source
	val chosen = loaded?.let { s ->
		ReportOptions(
			medications = s.medications.map { it.medication.id }.filter { it !in off }.toSet(),
			types = s.records.map { it.first.id }.filter { it !in off }.toSet(),
			panels = s.panels.map { it.id }.filter { it !in off }.toSet(),
			symptoms = symptoms && s.symptoms.isNotEmpty(),
			tables = ReportFlag.TABLES in flags, totals = ReportFlag.TOTALS in flags, charts = ReportFlag.CHARTS in flags,
			time = ReportFlag.TIME in flags, notes = ReportFlag.NOTES in flags, daily = ReportFlag.DAILY in flags,
			newestFirst = ReportFlag.NEWEST in flags, name = ReportFlag.NAME in flags, large = ReportFlag.LARGE in flags,
			title = ReportFlag.NO_TITLE !in flags, footer = ReportFlag.NO_FOOTER !in flags,
		)
	}
	val ready = chosen != null && (chosen.tables || chosen.totals || chosen.charts) &&
		(chosen.symptoms || chosen.medications.isNotEmpty() || chosen.types.isNotEmpty() || chosen.panels.isNotEmpty())

	fun make(share: Boolean) {
		val data = loaded ?: return
		val options = chosen ?: return
		busy = true
		scope.launch {
			try {
				val uri = pdf.write(pdf.build(data, options, labels, profileName))
				val intent = if (share) {
					val send = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
					Intent.createChooser(send, context.getString(R.string.report_share))
				} else {
					Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
				}
				try {
					context.startActivity(intent)
				} catch (e: ActivityNotFoundException) {
					Toast.makeText(context, R.string.lab_file_no_app, Toast.LENGTH_SHORT).show()
				}
			} finally {
				busy = false
			}
		}
	}

	ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
		Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
			Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
				Text(stringResource(R.string.report_button), style = MaterialTheme.typography.headlineSmall)
				Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
					FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						ReportPeriods.forEach { option ->
							FilterChip(
								selected = to == today && from == today.minusDays(option - 1L),
								onClick = { to = today; from = today.minusDays(option - 1L) },
								label = { Text(stringResource(R.string.summary_days, option)) },
							)
						}
					}
					// Любой период; если начало оказалось позже конца, вторая дата подтягивается
					DateField(stringResource(R.string.report_from), from, { from = it; if (it.isAfter(to)) to = it })
					DateField(stringResource(R.string.report_to), to, { to = it; if (it.isBefore(from)) from = it })
				}
				if (shown == null) {
					CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
				} else if (shown.isEmpty) {
					Text(stringResource(R.string.report_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
				} else {
					Choices(stringResource(R.string.measurements_section), shown.records.map { it.first.id to it.first.name }, off) { off = it }
					Choices(stringResource(R.string.report_medications), shown.medications.map { it.medication.id to it.medication.name }, off) { off = it }
					Choices(
						stringResource(R.string.labs_title),
						shown.panels.map { p -> p.id to listOf(p.name, formatShortDate(p.date)).filter { it.isNotBlank() }.joinToString(" · ") },
						off,
					) { off = it }
					if (shown.symptoms.isNotEmpty()) SwitchLine(stringResource(R.string.report_symptoms), symptoms, { symptoms = it })
				}
				FormSection(stringResource(R.string.report_look)) {
					FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						listOf(ReportFlag.TABLES to R.string.report_tables, ReportFlag.TOTALS to R.string.report_totals, ReportFlag.CHARTS to R.string.report_charts).forEach { (flag, label) ->
							Check(stringResource(label), flag in flags) { set(flag, it) }
						}
					}
					if (ReportFlag.TABLES in flags) {
						SwitchLine(stringResource(R.string.report_opt_time), ReportFlag.TIME in flags, { set(ReportFlag.TIME, it) })
						SwitchLine(stringResource(R.string.report_opt_notes), ReportFlag.NOTES in flags, { set(ReportFlag.NOTES, it) })
						SwitchLine(stringResource(R.string.report_opt_daily), ReportFlag.DAILY in flags, { set(ReportFlag.DAILY, it) }, supporting = stringResource(R.string.report_opt_daily_hint))
						SwitchLine(stringResource(R.string.report_opt_newest), ReportFlag.NEWEST in flags, { set(ReportFlag.NEWEST, it) })
						SwitchLine(stringResource(R.string.report_opt_large), ReportFlag.LARGE in flags, { set(ReportFlag.LARGE, it) })
					}
					SwitchLine(stringResource(R.string.report_opt_title), ReportFlag.NO_TITLE !in flags, { set(ReportFlag.NO_TITLE, !it) })
					SwitchLine(stringResource(R.string.report_opt_name), ReportFlag.NAME in flags, { set(ReportFlag.NAME, it) })
					SwitchLine(stringResource(R.string.report_opt_footer), ReportFlag.NO_FOOTER !in flags, { set(ReportFlag.NO_FOOTER, !it) })
				}
			}
			Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				OutlinedButton(shapes = ButtonDefaults.shapes(), enabled = ready && !busy, modifier = Modifier.weight(1f), onClick = { make(share = false) }) {
					FitText(stringResource(R.string.report_open))
				}
				Button(shapes = ButtonDefaults.shapes(), enabled = ready && !busy, contentPadding = PaddingValues(16.dp, ButtonDefaults.ContentPadding.calculateTopPadding()), modifier = Modifier.weight(1.3f), onClick = { make(share = true) }) {
					if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
					else Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
					FitText(stringResource(R.string.report_create), modifier = Modifier.padding(start = 8.dp))
				}
			}
		}
	}
}

/** Выбор из списка галочками-чипами; у нескольких пунктов справа — «Снять все» или «Выбрать все». */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choices(title: String, items: List<Pair<String, String>>, off: List<String>, onOff: (List<String>) -> Unit) {
	if (items.isEmpty()) return
	val ids = items.map { it.first }
	val all = ids.none { it in off }
	Column {
		Row(verticalAlignment = Alignment.CenterVertically) {
			Text(title, style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
			if (items.size > 1) {
				TextButton(shapes = ButtonDefaults.shapes(), onClick = { onOff(if (all) off + ids else off - ids.toSet()) }) {
					Text(stringResource(if (all) R.string.report_none else R.string.report_all))
				}
			}
		}
		FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
			items.forEach { (id, name) -> Check(name, id !in off) { on -> onOff(if (on) off - id else off + id) } }
		}
	}
}

@Composable
private fun Check(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
	FilterChip(
		selected = checked,
		onClick = { onChange(!checked) },
		label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
		leadingIcon = if (checked) ({ Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }) else null,
	)
}

/** Слова и форматы таблиц отчёта из строк приложения. */
@Composable
private fun reportLabels(): ReportLabels {
	val context = LocalContext.current
	val configuration = LocalConfiguration.current
	return remember(context, configuration) {
		fun s(id: Int) = context.getString(id)
		val day = localFormat("d MMMM", "dMMMM")
		val dayYear = localFormat("d MMMM yyyy", "yMMMMd")
		val short = localFormat("dd.MM.yyyy", "yMMdd")
		ReportLabels(
			date = s(R.string.record_date), time = s(R.string.record_time), dose = s(R.string.dose_amount), mark = s(R.string.report_mark), note = s(R.string.note),
			pressure = s(R.string.report_pressure), parameter = s(R.string.report_parameter), norm = s(R.string.report_norm), symptoms = s(R.string.report_symptoms),
			otherGroup = s(R.string.labs_group_other), yes = s(R.string.yes), no = s(R.string.no), language = s(R.string.catalog_language),
			day = { date, withYear -> date.format(if (withYear) dayYear else day) },
			shortDay = { it.format(short) },
			outcome = {
				s(
					when (it) {
						DoseOutcome.TAKEN -> R.string.calendar_taken
						DoseOutcome.SKIPPED -> R.string.dose_skipped
						DoseOutcome.UNMARKED -> R.string.report_unmarked
						DoseOutcome.MANUAL -> R.string.report_manual
					},
				)
			},
			doseUnit = { s(doseUnitRes(it)) },
			symptom = { s(symptomName(it)) },
			specimen = { specimen ->
				when (specimen) {
					LabSpecimen.URINE -> s(R.string.lab_specimen_urine)
					LabSpecimen.STOOL -> s(R.string.lab_specimen_stool)
					LabSpecimen.SALIVA -> s(R.string.lab_specimen_saliva)
					LabSpecimen.CSF -> s(R.string.lab_specimen_csf)
					LabSpecimen.SWAB -> s(R.string.lab_specimen_swab)
					LabSpecimen.SEMEN -> s(R.string.lab_specimen_semen)
					// Кровь — обычный материал: в каждой строке она только мешала бы
					else -> null
				}
			},
			range = { min, max, words ->
				when {
					words.isNotEmpty() -> words.joinToString(", ")
					max != null && max.signum() == 0 && (min == null || min.signum() == 0) -> s(R.string.labs_range_none)
					min != null && max != null -> context.getString(R.string.labs_range_both, formatAmount(min), formatAmount(max))
					min != null -> context.getString(R.string.labs_range_min, formatAmount(min))
					max != null -> context.getString(R.string.labs_range_max, formatAmount(max))
					else -> null
				}
			},
			special = { field, value -> if (field.key == "sleepMin") formatFieldValue(field, value) else null },
			isTotal = { it.isDailyTotal() },
		)
	}
}
