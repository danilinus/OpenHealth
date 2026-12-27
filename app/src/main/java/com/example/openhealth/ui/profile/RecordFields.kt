@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import com.example.openhealth.domain.UnitText
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.Icons
import com.example.openhealth.ui.common.AppTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.ui.common.FitText
import com.example.openhealth.domain.FieldKind
import com.example.openhealth.domain.RecordEntry
import com.example.openhealth.domain.RecordField
import com.example.openhealth.domain.RecordFieldError
import com.example.openhealth.domain.RecordType
import com.example.openhealth.ui.common.ConnectedChoice
import com.example.openhealth.ui.common.HapticSwitch
import com.example.openhealth.ui.common.WheelBand
import com.example.openhealth.ui.common.WheelPicker
import java.math.BigDecimal
import java.math.RoundingMode
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.normalizeAmount

/**
 * Поля значений вида записи: число, текст, переключатель или шкала. Ошибки показываются после первой попытки сохранить
 * ([attempted]), чтобы не мешать вводу. [onChange] получает новый набор значений целиком.
 */
@Composable
internal fun RecordFieldInputs(
	type: RecordType,
	values: Map<String, String>,
	errors: Map<String, RecordFieldError>,
	attempted: Boolean,
	onChange: (Map<String, String>) -> Unit,
	/** Значения прошлой записи этого вида: с них начинается необязательное число, когда его «включают» с прочерка. */
	previous: Map<String, String>? = null,
) {
	val wheelFields = type.fields.filter(::usesWheel)
	val valuesNow by rememberUpdatedState(values)
	val onChangeNow by rememberUpdatedState(onChange)
	// Обязательное число на колесе всегда выбрано: пока значения нет, подставляется обычное для этого показателя
	LaunchedEffect(type.id) {
		val missing = wheelFields.filter { it.required && valuesNow[it.key].isNullOrBlank() }
		if (missing.isNotEmpty()) onChangeNow(valuesNow + missing.associate { it.key to wheelText(it, defaultWheelValue(it)) })
	}
	Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
		var wheelsShown = false
		type.fields.forEach { field ->
			if (usesWheel(field)) {
				if (!wheelsShown) {
					wheelsShown = true
					NumberWheels(wheelFields, values, onChange, previous)
				}
				return@forEach
			}
			val raw = values[field.key].orEmpty()
			val message = errors[field.key]?.takeIf { attempted }?.let { fieldErrorText(it, field) }
			val unit = field.unit
			when (field.kind) {
				FieldKind.NUMBER -> AppTextField(
					value = raw,
					onValueChange = { onChange(values + (field.key to it)) },
					singleLine = true,
					label = { Text(field.label) },
					suffix = if (unit == null) null else ({ Text(unit) }),
					keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
					isError = message != null,
					supportingText = if (message == null) null else ({ Text(message) }),
					shape = MaterialTheme.shapes.large,
					modifier = Modifier.fillMaxWidth(),
				)
				FieldKind.TEXT -> AppTextField(
					value = raw,
					icon = Icons.Rounded.EditNote,
					onValueChange = { onChange(values + (field.key to it)) },
					label = { Text(field.label) },
					isError = message != null,
					supportingText = if (message == null) null else ({ Text(message) }),
					shape = MaterialTheme.shapes.large,
					modifier = Modifier.fillMaxWidth(),
				)
				FieldKind.BOOLEAN -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
					Text(field.label, modifier = Modifier.weight(1f))
					HapticSwitch(checked = raw == "true", onCheckedChange = { onChange(values + (field.key to it.toString())) })
				}
				FieldKind.SCALE -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
					Text(field.label, style = MaterialTheme.typography.labelLarge)
					val from = field.min?.toInt() ?: 1
					val to = field.max?.toInt() ?: 5
					ConnectedChoice(
						options = (from..to).map { it.toString() to it.toString() },
						selected = raw.takeIf { it.isNotBlank() },
						onSelect = { onChange(values + (field.key to it)) },
					)
					if (message != null) Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
				}
			}
		}
	}
}

/** Начальные значения: при правке — сохранённые, у логических полей по умолчанию «нет». */
internal fun initialValues(type: RecordType, existing: RecordEntry?, previous: Map<String, String>? = null): Map<String, String> {
	if (existing != null && existing.typeId == type.id) return existing.values
	val flags = type.fields.filter { it.kind == FieldKind.BOOLEAN }.associate { it.key to "false" }
	// Новая запись начинается с прошлых чисел: вес и давление меняются мало, колесо уже стоит почти там, где надо.
	// Необязательные числа на колесе (пульс в давлении) начинаются с прочерка: не указано, пока пользователь не выберет
	val numbers = type.fields.filter { it.kind == FieldKind.NUMBER && !(usesWheel(it) && !it.required) }.mapNotNull { f -> previous?.get(f.key)?.takeIf { it.isNotBlank() }?.let { f.key to it } }
	return flags + numbers
}

/** Значения в том виде, в каком их примет проверка и сохранит запись: без пустых, числа с точкой и без лишних нулей. */
internal fun canonicalValues(type: RecordType, values: Map<String, String>): Map<String, String> {
	val result = LinkedHashMap<String, String>()
	for (field in type.fields) {
		val raw = values[field.key]?.trim().orEmpty()
		if (raw.isEmpty()) continue
		result[field.key] = when (field.kind) {
			FieldKind.NUMBER, FieldKind.SCALE -> normalizeAmount(raw).toBigDecimalOrNull()?.stripTrailingZeros()?.toPlainString() ?: normalizeAmount(raw)
			FieldKind.TEXT, FieldKind.BOOLEAN -> raw
		}
	}
	return result
}

@Composable
private fun fieldErrorText(error: RecordFieldError, field: RecordField): String = when (error) {
	RecordFieldError.REQUIRED -> stringResource(R.string.error_field_required)
	RecordFieldError.NOT_A_NUMBER -> stringResource(R.string.error_number)
	RecordFieldError.OUT_OF_RANGE -> stringResource(R.string.error_range, formatAmount(field.min), formatAmount(field.max))
	RecordFieldError.NOT_BOOLEAN, RecordFieldError.UNKNOWN_FIELD -> stringResource(R.string.error_value)
}

/** Единицы, в которых значения дробные с точностью до десятых: вес, температура, глюкоза. */
private val OneDecimalUnits = setOf("кг", "°C", "ммоль/л").flatMap { listOf(it, UnitText.latin(it)) }.toSet()

private fun wheelDecimals(field: RecordField): Int = if (field.unit in OneDecimalUnits) 1 else 0

/** Число с известными границами выбирается колесом; без границ (свой вид) остаётся поле ввода. */
internal fun usesWheel(field: RecordField): Boolean {
	if (field.kind != FieldKind.NUMBER) return false
	val min = field.min ?: return false
	val max = field.max ?: return false
	if (max <= min || max.subtract(min) > BigDecimal(5000)) return false
	val whole = { v: BigDecimal -> v.stripTrailingZeros().scale() <= 0 }
	return wheelDecimals(field) == 1 || (whole(min) && whole(max))
}

/** Значение колеса «по умолчанию» — типичное для показателя; для чужих полей — середина диапазона. */
private fun defaultWheelValue(field: RecordField): BigDecimal = when (field.key) {
	"weight" -> BigDecimal("70.0")
	"systolic" -> BigDecimal("120")
	"diastolic" -> BigDecimal("80")
	"pulse" -> BigDecimal("70")
	"temperature" -> BigDecimal("36.6")
	"glucose" -> BigDecimal("5.0")
	"saturation" -> BigDecimal("98")
	"durationMin" -> BigDecimal("30")
	else -> field.min!!.add(field.max!!).divide(BigDecimal(2), 0, RoundingMode.HALF_UP)
}.coerceIn(field.min!!, field.max!!)

private fun BigDecimal.coerceIn(min: BigDecimal, max: BigDecimal): BigDecimal = if (this < min) min else if (this > max) max else this

/** Запись значения колеса: десятичная точка, одна цифра после неё у дробных полей. */
private fun wheelText(field: RecordField, value: BigDecimal): String =
	value.setScale(wheelDecimals(field), RoundingMode.HALF_UP).toPlainString()

/**
 * Числа вида записи колёсами: подписи сверху, под ними общая полоса выбора с колесом у каждого числа. У необязательного
 * числа «—» (не указано) стоит и в начале, и в конце колеса; новая запись начинается с прочерка посередине колеса: над
 * ним значения меньше стартового, под ним — стартовое ([previous] — прошлое, иначе обычное для показателя) и больше.
 * Стоит выбрать число — средний прочерк исчезает, колесо становится обычным. Колесо дробного числа — два: целая часть и
 * десятые.
 */
@Composable
private fun NumberWheels(fields: List<RecordField>, values: Map<String, String>, onChange: (Map<String, String>) -> Unit, previous: Map<String, String>?) {
	Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
		Row(Modifier.fillMaxWidth()) {
			fields.forEach { field ->
				Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
					FitText(field.label, style = MaterialTheme.typography.labelLarge)
					field.unit?.let { FitText(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
				}
			}
		}
		WheelBand {
			Row(Modifier.fillMaxWidth()) {
				fields.forEach { field ->
					NumberWheel(field, values[field.key].orEmpty(), { onChange(values + (field.key to it)) }, Modifier.weight(1f), previous?.get(field.key))
				}
			}
		}
	}
}

@Composable
private fun NumberWheel(field: RecordField, raw: String, onValue: (String) -> Unit, modifier: Modifier, previous: String?) {
	val decimals = wheelDecimals(field)
	val optional = !field.required
	val low = field.min!!.setScale(0, RoundingMode.FLOOR).toInt()
	val high = field.max!!.setScale(0, RoundingMode.FLOOR).toInt()
	val shown = normalizeAmount(raw).toBigDecimalOrNull() ?: if (optional) null else defaultWheelValue(field)
	// Значение, с которого начинается выбор после прочерка: прошлое из записи или обычное для показателя
	val start = (previous?.let { normalizeAmount(it).toBigDecimalOrNull() } ?: defaultWheelValue(field)).coerceIn(field.min, field.max)
	val startInt = start.setScale(0, RoundingMode.FLOOR).toInt()
	// Пока числа не было и колесо не трогали: прочерк посередине, вокруг все значения. Выбрали число — средний прочерк
	// убирается (остаются прочерки в начале и в конце); обратно он не возвращается
	var expanded by remember { mutableStateOf(shown != null) }
	var dashIndex by remember { mutableIntStateOf(0) }
	val dashOnly = optional && shown == null && !expanded
	val ints = remember(low, high, optional, dashOnly, startInt) {
		when {
			dashOnly -> listOf("—") + (low until startInt).map { it.toString() } + listOf("—") + (startInt..high).map { it.toString() } + listOf("—")
			optional -> listOf("—") + (low..high).map { it.toString() } + listOf("—")
			else -> (low..high).map { it.toString() }
		}
	}
	/** Средний прочерк колеса, которое ещё не трогали. */
	val middle = 1 + (startInt - low)
	val tenths = remember { (0..9).map { it.toString() } }
	val offset = if (optional && !dashOnly) 1 else 0
	val whole = shown?.setScale(0, RoundingMode.FLOOR)?.toInt()
	val intIndex = if (whole == null) (if (dashOnly) middle else dashIndex.coerceIn(0, ints.lastIndex)) else (whole - low).coerceIn(0, high - low) + offset
	/** Строка колеса — прочерк (в начале или в конце полного колеса) или стартовая строка короткого. */
	fun isDash(index: Int) = optional && !dashOnly && (index == 0 || index == ints.lastIndex)
	/** Выбор на колесе с прочерком посередине: число — колесо становится обычным; крайний прочерк — тоже. */
	fun pickFromMiddle(index: Int) {
		if (index == middle) return
		expanded = true
		if (index == 0 || index == ints.lastIndex) {
			dashIndex = if (index == 0) 0 else high - low + 2
			onValue("")
			return
		}
		val intPart = low + index - if (index < middle) 1 else 2
		// Стартовое значение — целиком (с десятыми), остальные — ровным числом
		onValue(wheelText(field, if (intPart == startInt) start else BigDecimal(intPart).coerceIn(field.min, field.max)))
	}
	val tenthIndex = if (shown == null || whole == null) 0 else shown.subtract(BigDecimal(whole)).movePointRight(1).setScale(0, RoundingMode.HALF_UP).toInt().coerceIn(0, 9)

	fun emit(intPart: Int, tenth: Int) {
		val value = BigDecimal(intPart).add(BigDecimal(tenth).movePointLeft(1))
		onValue(wheelText(field, if (value > field.max) field.max else value))
	}

	if (decimals == 0) {
		WheelPicker(
			ints, intIndex,
			{ index ->
				when {
					dashOnly -> pickFromMiddle(index)
					isDash(index) -> { dashIndex = index; onValue("") }
					else -> onValue((low + index - offset).toString())
				}
			},
			modifier,
			// Колесо с прочерком посередине меняется только когда остановилось: иначе список поменялся бы под пальцем
			liveUpdates = !dashOnly,
		)
	} else {
		Row(modifier, verticalAlignment = Alignment.CenterVertically) {
			WheelPicker(
				ints, intIndex,
				{ index ->
					when {
						dashOnly -> pickFromMiddle(index)
						isDash(index) -> { dashIndex = index; onValue("") }
						else -> emit(low + index - offset, tenthIndex)
					}
				},
				Modifier.weight(1.2f),
				liveUpdates = !dashOnly,
			)
			Text(",", style = MaterialTheme.typography.headlineSmall)
			WheelPicker(tenths, tenthIndex, { index -> if (whole != null) emit(whole, index) }, Modifier.weight(0.8f))
		}
	}
}
