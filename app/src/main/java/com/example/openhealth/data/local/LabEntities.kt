package com.example.openhealth.data.local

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

@Entity(tableName = "lab_values", indices = [Index("panelId"), Index("deleted")])
data class LabValueEntity(
	@PrimaryKey val id: String,
	val panelId: String,
	val parameterName: String,
	val value: BigDecimal,
	val unit: String,
	val refMin: BigDecimal?,
	val refMax: BigDecimal?,
	val createdAt: Long,
	val updatedAt: Long,
	val deleted: Boolean,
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
	id = id, panelId = panelId, parameterName = parameterName, value = value, unit = unit, refMin = refMin, refMax = refMax,
	createdAt = createdAt, updatedAt = updatedAt, deleted = deleted,
)

fun LabValue.toEntity() = LabValueEntity(
	id = id, panelId = panelId, parameterName = parameterName, value = value, unit = unit, refMin = refMin, refMax = refMax,
	createdAt = createdAt, updatedAt = updatedAt, deleted = deleted,
)
