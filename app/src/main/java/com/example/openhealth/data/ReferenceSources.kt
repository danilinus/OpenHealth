package com.example.openhealth.data

import com.example.openhealth.domain.BuiltinReferences
import com.example.openhealth.domain.ReferenceBook
import com.example.openhealth.domain.ReferenceRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** Итоговые референсы приложения: встроенные, поверх — правки из настроек. */
fun appReferences(settings: SettingsRepository): Flow<ReferenceBook> =
	settings.references.map { ReferenceRules.app(BuiltinReferences.book, it) }

/** Итоговые референсы профиля: референсы приложения, поверх — свои границы профиля. */
fun profileReferences(settings: SettingsRepository, repository: HealthRepository): Flow<ReferenceBook> =
	combine(appReferences(settings), repository.observeReferences()) { app, own -> ReferenceRules.profile(app, own) }
