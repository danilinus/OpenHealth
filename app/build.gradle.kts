plugins {
	alias(libs.plugins.android.application)
	alias(libs.plugins.kotlin.compose)
	alias(libs.plugins.kotlin.serialization)
	alias(libs.plugins.ksp)
}

android {
	namespace = "com.example.openhealth"
	compileSdk {
		version = release(37)
	}

	defaultConfig {
		applicationId = "com.danilinus.openhealth"
		minSdk = 28
		targetSdk = 37
		versionCode = 1
		versionName = "0.1.0"

		testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
	}

	buildTypes {
		release {
			isMinifyEnabled = true
			isShrinkResources = true
			proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
			// Пока нет собственного ключа подписи, release подписывается debug-ключом: так его можно ставить поверх debug-сборки
			// с сохранением данных. Для публикации заменить на настоящий keystore.
			signingConfig = signingConfigs.getByName("debug")
		}
		// Релиз-подобная сборка для замеров производительности: отдельный applicationId (рядом с обычным приложением,
		// данные не пересекаются), подпись debug-ключом. Debug-сборка Compose заметно медленнее релизной.
		create("benchmark") {
			initWith(getByName("release"))
			signingConfig = signingConfigs.getByName("debug")
			applicationIdSuffix = ".bench"
			matchingFallbacks += "release"
		}
	}
	compileOptions {
		sourceCompatibility = JavaVersion.VERSION_17
		targetCompatibility = JavaVersion.VERSION_17
	}
	buildFeatures {
		compose = true
	}
}

composeCompiler {
	// Информация об источниках и трассировочные метки нужны только Layout Inspector и профайлеру;
	// в debug они заметно замедляют композицию.
	includeSourceInformation = false
	includeTraceMarkers = false
}

ksp {
	// Схемы Room кладём в репозиторий — нужны для миграций.
	arg("room.schemaLocation", "$projectDir/schemas")
}

// Справочник референсов (catalog/references.json) — общий файл приложения и сервера: в приложении он лежит в assets
androidComponents {
	onVariants { variant ->
		variant.sources.assets?.addStaticSourceDirectory(rootProject.file("catalog").path)
	}
}

dependencies {
	implementation(libs.androidx.core.ktx)
	implementation(libs.androidx.activity.compose)
	implementation(libs.androidx.navigation.compose)
	implementation(libs.androidx.navigationevent.compose)
	implementation(libs.androidx.lifecycle.runtime.compose)
	implementation(libs.androidx.lifecycle.viewmodel.compose)
	implementation(platform(libs.androidx.compose.bom))
	implementation(libs.androidx.compose.ui)
	implementation(libs.androidx.compose.ui.tooling.preview)
	implementation(libs.androidx.compose.material3)
	implementation(libs.androidx.compose.material.icons.extended)
	implementation(libs.androidx.room.runtime)
	implementation(libs.androidx.room.ktx)
	ksp(libs.androidx.room.compiler)
	implementation(libs.androidx.datastore.preferences)
	implementation(libs.androidx.health.connect)
	implementation(libs.kotlinx.coroutines.android)
	implementation(libs.kotlinx.serialization.json)
	// Нужен только для XML-темы окна (Theme.Material3.*), весь UI — на Compose.
	implementation(libs.material)
	implementation(libs.pdfbox.android)
	implementation(libs.tesseract)


	testImplementation(libs.junit)
	testImplementation(libs.kotlin.test)
	testImplementation(libs.kotlinx.coroutines.test)
	// Настоящий SQLite на JVM — для проверки миграций Room без устройства.
	testImplementation(libs.androidx.sqlite.bundled.jvm)
	androidTestImplementation(libs.androidx.junit)
	androidTestImplementation(libs.androidx.espresso.core)
	// Тесты интерфейса на устройстве или эмуляторе (одиночные компоненты, выдуманные данные)
	androidTestImplementation(platform(libs.androidx.compose.bom))
	androidTestImplementation(libs.androidx.compose.ui.test.junit4)
	debugImplementation(libs.androidx.compose.ui.test.manifest)
}
