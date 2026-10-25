package com.example.openhealth.ui.common

import java.math.BigDecimal

/** Число из поля ввода: запятая тоже допустима. Пусто или не число — `null`. Отрицательные не принимаются. */
fun parseAmount(text: String): BigDecimal? = normalizeAmount(text).toBigDecimalOrNull()?.takeIf { it.signum() >= 0 }

/** Текст числа с точкой вместо запятой и без пробелов — так его принимает [com.example.openhealth.domain.RecordValidation]. */
fun normalizeAmount(text: String): String = text.trim().replace(',', '.')

/** Пустое поле допустимо (необязательное значение), иначе оно должно разбираться в число. */
fun isOptionalAmount(text: String): Boolean = text.isBlank() || parseAmount(text) != null

/** Число для поля ввода и для показа: без хвостовых нулей, с точкой. */
fun formatAmount(value: BigDecimal?): String = value?.stripTrailingZeros()?.toPlainString().orEmpty()
