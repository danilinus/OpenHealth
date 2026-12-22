package com.example.openhealth.data.local

import com.example.openhealth.domain.LabComparator
import androidx.room.ColumnInfo
import com.example.openhealth.domain.LabFile
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.openhealth.domain.LabPanel
import com.example.openhealth.domain.LabValue
import java.math.BigDecimal
import java.time.LocalDate

// Анализы (версия 3). Значения и границы — BigDecimal через Converters, даты — epochDay.

@Entity(tableName = "lab_panels", indices = [Index("deleted")])
data class LabPanelEntity(
	@PrimaryKey val id: String,
	val date: LocalDate,
	val name: String,
	val laboratory: String,
	val note: String,
	val createdAt: Long,
	val updatedAt: Long,
	val deleted: Boolean,
	val imagePath: String?,
)

/** Файл набора анализов (версия 14). */
@Entity(tableName = "lab_files", indices = [Index("panelId"), Index("deleted")])
data class LabFileEntity(
	@PrimaryKey val id: String,
	val panelId: String,
	val name: String,
	val mime: String,
	val path: String?,
	val size: Long,
	val createdAt: Long,
	val updatedAt: Long,
	val deleted: Boolean,
)

fun LabFileEntity.toDomain() = LabFile(id, panelId, name, mime, path, size, createdAt, updatedAt, deleted)

fun LabFile.toEntity() = LabFileEntity(id, panelId, name, mime, path, size, createdAt, updatedAt, deleted)

@Entity(tableName = "lab_values", indices = [Index("panelId"), Index("deleted")])
data class LabValueEntity(
	@PrimaryKey val id: String,
	val panelId: String,
	val parameterName: String,
	val value: BigDecimal?,
	val unit: String,
	val refMin: BigDecimal?,
	val refMax: BigDecimal?,
	val createdAt: Long,
	val updatedAt: Long,
	val deleted: Boolean,
	/** Знак результата (`LabComparator.name`); Room 15. */
	@ColumnInfo(defaultValue = "EXACT") val comparator: String = "EXACT",
	/** Результат не числом; Room 15. */
	@ColumnInfo(defaultValue = "") val text: String = "",
	/** Материал анализа; Room 15. */
	@ColumnInfo(defaultValue = "") val specimen: String = "",
	/** Норма словами — допустимые результаты по одному в строке; Room 16. */
	@ColumnInfo(defaultValue = "") val refWords: String = "",
	/** У показателя нет нормы; Room 17. */
	@ColumnInfo(defaultValue = "0") val noNorm: Boolean = false,
)

fun LabPanelEntity.toDomain() = LabPanel(
	id = id, date = date, name = name, laboratory = laboratory, note = note,
	createdAt = createdAt, updatedAt = updatedAt, deleted = deleted, imagePath = imagePath,
)

fun LabPanel.toEntity() = LabPanelEntity(
	id = id, date = date, name = name, laboratory = laboratory, note = note,
	createdAt = createdAt, updatedAt = updatedAt, deleted = deleted, imagePath = imagePath,
)

fun LabValueEntity.toDomain() = LabValue(
	id = id, panelId = panelId, parameterName = parameterName,
	// Повреждённая строка без числа и текста не роняет экран: показывается как «?»
	value = value, unit = unit, refMin = refMin, refMax = refMax,
	createdAt = createdAt, updatedAt = updatedAt, deleted = deleted,
	comparator = runCatching { LabComparator.valueOf(comparator) }.getOrDefault(LabComparator.EXACT),
	text = if (value == null && text.isBlank()) "?" else text, specimen = specimen,
	refWords = refWords.split('\n').map { it.trim() }.filter { it.isNotEmpty() },
	noNorm = noNorm,
)

fun LabValue.toEntity() = LabValueEntity(
	id = id, panelId = panelId, parameterName = parameterName, value = value, unit = unit, refMin = refMin, refMax = refMax,
	createdAt = createdAt, updatedAt = updatedAt, deleted = deleted,
	comparator = comparator.name, text = text, specimen = specimen,
	refWords = refWords.joinToString("\n") { it.replace('\n', ' ').trim() },
	noNorm = noNorm,
)
