package com.example.openhealth.data

import android.content.Context
import androidx.annotation.StringRes
import com.example.openhealth.R

/** Ошибка, которую увидит пользователь: текст [textRes] с параметрами [args] берётся на языке интерфейса в момент показа. */
abstract class UserException(@StringRes val textRes: Int, private val args: List<Any?>, cause: Throwable?) :
	Exception(cause?.message, cause) {
	fun text(context: Context): String = context.getString(textRes, *args.toTypedArray())
}

/** Понятный текст любой ошибки. */
fun Throwable.userText(context: Context): String =
	(this as? UserException)?.text(context) ?: message ?: context.getString(R.string.error_generic)
