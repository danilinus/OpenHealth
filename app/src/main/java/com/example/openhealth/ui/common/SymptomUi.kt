package com.example.openhealth.ui.common

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.SymptomCategory

/** Название симптома по ключу каталога. */
@StringRes
fun symptomName(key: String): Int = when (key) {
	"headache" -> R.string.symptom_headache
	"migraine" -> R.string.symptom_migraine
	"dizziness" -> R.string.symptom_dizziness
	"fainting" -> R.string.symptom_fainting
	"light_sensitivity" -> R.string.symptom_light_sensitivity
	"tinnitus" -> R.string.symptom_tinnitus
	"brain_fog" -> R.string.symptom_brain_fog
	"ear_pain" -> R.string.symptom_ear_pain
	"fatigue" -> R.string.symptom_fatigue
	"weakness" -> R.string.symptom_weakness
	"fever" -> R.string.symptom_fever
	"chills" -> R.string.symptom_chills
	"sweating" -> R.string.symptom_sweating
	"appetite_loss" -> R.string.symptom_appetite_loss
	"increased_appetite" -> R.string.symptom_increased_appetite
	"insomnia" -> R.string.symptom_insomnia
	"sleepiness" -> R.string.symptom_sleepiness
	"swelling" -> R.string.symptom_swelling
	"thirst" -> R.string.symptom_thirst
	"nausea" -> R.string.symptom_nausea
	"vomiting" -> R.string.symptom_vomiting
	"heartburn" -> R.string.symptom_heartburn
	"bloating" -> R.string.symptom_bloating
	"diarrhea" -> R.string.symptom_diarrhea
	"constipation" -> R.string.symptom_constipation
	"stomach_pain" -> R.string.symptom_stomach_pain
	"gas" -> R.string.symptom_gas
	"belching" -> R.string.symptom_belching
	"cough" -> R.string.symptom_cough
	"runny_nose" -> R.string.symptom_runny_nose
	"nasal_congestion" -> R.string.symptom_nasal_congestion
	"sore_throat" -> R.string.symptom_sore_throat
	"shortness_of_breath" -> R.string.symptom_shortness_of_breath
	"sneezing" -> R.string.symptom_sneezing
	"palpitations" -> R.string.symptom_palpitations
	"arrhythmia" -> R.string.symptom_arrhythmia
	"chest_pain" -> R.string.symptom_chest_pain
	"chest_tightness" -> R.string.symptom_chest_tightness
	"back_pain" -> R.string.symptom_back_pain
	"lower_back_pain" -> R.string.symptom_lower_back_pain
	"neck_pain" -> R.string.symptom_neck_pain
	"joint_pain" -> R.string.symptom_joint_pain
	"muscle_pain" -> R.string.symptom_muscle_pain
	"muscle_cramp" -> R.string.symptom_muscle_cramp
	"leg_pain" -> R.string.symptom_leg_pain
	"tooth_pain" -> R.string.symptom_tooth_pain
	"rash" -> R.string.symptom_rash
	"itching" -> R.string.symptom_itching
	"acne" -> R.string.symptom_acne
	"dry_skin" -> R.string.symptom_dry_skin
	"hives" -> R.string.symptom_hives
	"skin_redness" -> R.string.symptom_skin_redness
	"hair_loss" -> R.string.symptom_hair_loss
	"dandruff" -> R.string.symptom_dandruff
	"irritability" -> R.string.symptom_irritability
	"anxiety" -> R.string.symptom_anxiety
	"low_mood" -> R.string.symptom_low_mood
	"mood_swings" -> R.string.symptom_mood_swings
	"apathy" -> R.string.symptom_apathy
	"stress" -> R.string.symptom_stress
	"panic" -> R.string.symptom_panic
	"flow_light" -> R.string.symptom_flow_light
	"flow_medium" -> R.string.symptom_flow_medium
	"flow_heavy" -> R.string.symptom_flow_heavy
	"spotting" -> R.string.symptom_spotting
	"brown_discharge" -> R.string.symptom_brown_discharge
	"discharge_creamy" -> R.string.symptom_discharge_creamy
	"discharge_watery" -> R.string.symptom_discharge_watery
	"discharge_eggwhite" -> R.string.symptom_discharge_eggwhite
	"discharge_sticky" -> R.string.symptom_discharge_sticky
	"discharge_curdy" -> R.string.symptom_discharge_curdy
	"discharge_dry" -> R.string.symptom_discharge_dry
	"cramps" -> R.string.symptom_cramps
	"pelvic_pain" -> R.string.symptom_pelvic_pain
	"breast_tenderness" -> R.string.symptom_breast_tenderness
	"pms" -> R.string.symptom_pms
	"ovulation_pain" -> R.string.symptom_ovulation_pain
	"libido_high" -> R.string.symptom_libido_high
	"libido_low" -> R.string.symptom_libido_low
	"hot_flashes" -> R.string.symptom_hot_flashes
	else -> R.string.symptom_unknown
}

/** Значок симптома по ключу каталога. */
fun symptomIcon(key: String): ImageVector = when (key) {
	"headache" -> Icons.Filled.Psychology
	"migraine" -> Icons.Filled.Bolt
	"dizziness" -> Icons.Filled.Cyclone
	"fainting" -> Icons.Filled.BatteryAlert
	"light_sensitivity" -> Icons.Filled.WbSunny
	"tinnitus" -> Icons.Filled.Hearing
	"brain_fog" -> Icons.Filled.Cloud
	"ear_pain" -> Icons.Filled.Hearing
	"fatigue" -> Icons.Filled.Battery1Bar
	"weakness" -> Icons.Filled.BatteryAlert
	"fever" -> Icons.Filled.Thermostat
	"chills" -> Icons.Filled.AcUnit
	"sweating" -> Icons.Filled.WaterDrop
	"appetite_loss" -> Icons.Filled.NoFood
	"increased_appetite" -> Icons.Filled.Restaurant
	"insomnia" -> Icons.Filled.Nightlight
	"sleepiness" -> Icons.Filled.Bedtime
	"swelling" -> Icons.Filled.Opacity
	"thirst" -> Icons.Filled.Water
	"nausea" -> Icons.Filled.Sick
	"vomiting" -> Icons.Filled.Sick
	"heartburn" -> Icons.Filled.LocalFireDepartment
	"bloating" -> Icons.Filled.BubbleChart
	"diarrhea" -> Icons.Filled.Waves
	"constipation" -> Icons.Filled.Compress
	"stomach_pain" -> Icons.Filled.Healing
	"gas" -> Icons.Filled.Air
	"belching" -> Icons.Filled.Air
	"cough" -> Icons.Filled.Masks
	"runny_nose" -> Icons.Filled.WaterDrop
	"nasal_congestion" -> Icons.Filled.Air
	"sore_throat" -> Icons.Filled.Coronavirus
	"shortness_of_breath" -> Icons.Filled.Air
	"sneezing" -> Icons.Filled.Grain
	"palpitations" -> Icons.Filled.MonitorHeart
	"arrhythmia" -> Icons.Filled.HeartBroken
	"chest_pain" -> Icons.Filled.HeartBroken
	"chest_tightness" -> Icons.Filled.Compress
	"back_pain" -> Icons.Filled.Accessibility
	"lower_back_pain" -> Icons.Filled.Accessibility
	"neck_pain" -> Icons.Filled.Accessibility
	"joint_pain" -> Icons.Filled.Healing
	"muscle_pain" -> Icons.Filled.FitnessCenter
	"muscle_cramp" -> Icons.Filled.Vibration
	"leg_pain" -> Icons.Filled.DirectionsWalk
	"tooth_pain" -> Icons.Filled.Healing
	"rash" -> Icons.Filled.BlurOn
	"itching" -> Icons.Filled.Gesture
	"acne" -> Icons.Filled.Lens
	"dry_skin" -> Icons.Filled.Texture
	"hives" -> Icons.Filled.Flare
	"skin_redness" -> Icons.Filled.Whatshot
	"hair_loss" -> Icons.Filled.Spa
	"dandruff" -> Icons.Filled.Grain
	"irritability" -> Icons.Filled.SentimentDissatisfied
	"anxiety" -> Icons.Filled.SentimentVeryDissatisfied
	"low_mood" -> Icons.Filled.MoodBad
	"mood_swings" -> Icons.Filled.Sync
	"apathy" -> Icons.Filled.Contrast
	"stress" -> Icons.Filled.Bolt
	"panic" -> Icons.Filled.Report
	"flow_light" -> Icons.Filled.WaterDrop
	"flow_medium" -> Icons.Filled.Bloodtype
	"flow_heavy" -> Icons.Filled.Bloodtype
	"spotting" -> Icons.Filled.Opacity
	"brown_discharge" -> Icons.Filled.Opacity
	"discharge_creamy" -> Icons.Filled.WaterDrop
	"discharge_watery" -> Icons.Filled.Water
	"discharge_eggwhite" -> Icons.Filled.Waves
	"discharge_sticky" -> Icons.Filled.Texture
	"discharge_curdy" -> Icons.Filled.Grain
	"discharge_dry" -> Icons.Filled.WbSunny
	"cramps" -> Icons.Filled.PregnantWoman
	"pelvic_pain" -> Icons.Filled.Woman
	"breast_tenderness" -> Icons.Filled.Female
	"pms" -> Icons.Filled.EmojiEmotions
	"ovulation_pain" -> Icons.Filled.Flare
	"libido_high" -> Icons.Filled.Favorite
	"libido_low" -> Icons.Filled.HeartBroken
	"hot_flashes" -> Icons.Filled.Whatshot
	else -> Icons.Filled.Healing
}

/** Название группы симптомов. */
@StringRes
fun symptomCategoryName(category: SymptomCategory): Int = when (category) {
	SymptomCategory.HEAD -> R.string.symptom_cat_head
	SymptomCategory.GENERAL -> R.string.symptom_cat_general
	SymptomCategory.DIGESTIVE -> R.string.symptom_cat_digestive
	SymptomCategory.RESPIRATORY -> R.string.symptom_cat_respiratory
	SymptomCategory.HEART -> R.string.symptom_cat_heart
	SymptomCategory.PAIN -> R.string.symptom_cat_pain
	SymptomCategory.SKIN -> R.string.symptom_cat_skin
	SymptomCategory.MOOD -> R.string.symptom_cat_mood
	SymptomCategory.CYCLE -> R.string.symptom_cat_cycle
	SymptomCategory.DISCHARGE -> R.string.symptom_cat_discharge
	SymptomCategory.WOMEN -> R.string.symptom_cat_women
}

/**
 * Цвет группы симптомов: оттенки из токенов темы (Monet и AMOLED подстраивают их сами). Группы различаются
 * смесью соседних контейнерных цветов.
 */
@Composable
fun symptomCategoryColor(category: SymptomCategory): Color {
	val c = MaterialTheme.colorScheme
	return when (category) {
		SymptomCategory.HEAD -> c.primaryContainer
		SymptomCategory.GENERAL -> c.secondaryContainer
		SymptomCategory.DIGESTIVE -> c.tertiaryContainer
		SymptomCategory.RESPIRATORY -> lerp(c.primaryContainer, c.tertiaryContainer, 0.5f)
		SymptomCategory.HEART -> c.errorContainer
		SymptomCategory.PAIN -> lerp(c.secondaryContainer, c.errorContainer, 0.5f)
		SymptomCategory.SKIN -> lerp(c.tertiaryContainer, c.errorContainer, 0.5f)
		SymptomCategory.MOOD -> lerp(c.primaryContainer, c.secondaryContainer, 0.5f)
		SymptomCategory.CYCLE -> lerp(c.errorContainer, c.error, 0.35f)
		SymptomCategory.DISCHARGE -> lerp(c.tertiaryContainer, c.primary, 0.3f)
		SymptomCategory.WOMEN -> lerp(c.primaryContainer, c.errorContainer, 0.5f)
	}
}

/**
 * Капсула симптома: значок и название. Выбранная залита цветом группы, невыбранная — контур цвета группы;
 * [onClick] = `null` — только показ.
 */
@Composable
fun SymptomChip(key: String, selected: Boolean, category: SymptomCategory, onClick: (() -> Unit)?) {
	val tone = symptomCategoryColor(category)
	val colors = MaterialTheme.colorScheme
	val shape = CircleShape
	val content: @Composable () -> Unit = {
		Row(Modifier.padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
			Icon(symptomIcon(key), contentDescription = null, modifier = Modifier.size(18.dp), tint = colors.onSurface)
			Spacer(Modifier.width(6.dp))
			Text(stringResource(symptomName(key)), style = MaterialTheme.typography.labelLarge, color = colors.onSurface)
		}
	}
	val container = if (selected) tone else colors.surface.copy(alpha = 0f)
	val border = BorderStroke(if (selected) 0.dp else 1.5.dp, tone)
	if (onClick == null) {
		Surface(shape = shape, color = container, border = border, content = content)
	} else {
		Surface(onClick = onClick, shape = shape, color = container, border = border, content = content)
	}
}
