package com.example.openhealth.domain

/** Причина, по которой значение поля не принимается. UI переводит её в текст. */
enum class RecordFieldError { REQUIRED, NOT_A_NUMBER, OUT_OF_RANGE, NOT_BOOLEAN, UNKNOWN_FIELD }

/** Проверка значений записи по полям вида. */
object RecordValidation {
	/**
	 * Ошибки по ключам полей. Пустая карта — запись корректна. Ключ значения, которого нет среди [fields],
	 * даёт [RecordFieldError.UNKNOWN_FIELD] под своим ключом.
	 */
	fun validate(fields: List<RecordField>, values: Map<String, String>): Map<String, RecordFieldError> {
		val errors = LinkedHashMap<String, RecordFieldError>()
		val known = fields.mapTo(HashSet()) { it.key }
		values.keys.filterNot { it in known }.forEach { errors[it] = RecordFieldError.UNKNOWN_FIELD }
		for (field in fields) {
			val raw = values[field.key]?.trim().orEmpty()
			val error = when {
				raw.isNotEmpty() -> check(field, raw)
				field.required -> RecordFieldError.REQUIRED
				else -> null
			}
			if (error != null) errors[field.key] = error
		}
		return errors
	}

	private fun check(field: RecordField, raw: String): RecordFieldError? {
		return when (field.kind) {
			FieldKind.TEXT -> null
			FieldKind.BOOLEAN -> if (raw == "true" || raw == "false") null else RecordFieldError.NOT_BOOLEAN
			FieldKind.NUMBER, FieldKind.SCALE -> checkNumber(field, raw)
		}
	}

	private fun checkNumber(field: RecordField, raw: String): RecordFieldError? {
		// запятая не принимается: значение сохраняется в виде BigDecimal с точкой, иначе оно не прочитается обратно
		val number = raw.toBigDecimalOrNull() ?: return RecordFieldError.NOT_A_NUMBER
		if (field.kind == FieldKind.SCALE && number.stripTrailingZeros().scale() > 0) return RecordFieldError.NOT_A_NUMBER
		field.min?.let { if (number.compareTo(it) < 0) return RecordFieldError.OUT_OF_RANGE }
		field.max?.let { if (number.compareTo(it) > 0) return RecordFieldError.OUT_OF_RANGE }
		return null
	}
}
