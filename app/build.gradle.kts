import com.android.build.api.artifact.SingleArtifact

plugins {
	alias(libs.plugins.android.application)
	alias(libs.plugins.kotlin.compose)
	alias(libs.plugins.kotlin.serialization)
	alias(libs.plugins.ksp)
}

// Ключ подписи релиза задаётся свойствами Gradle (~/.gradle/gradle.properties или переменные ORG_GRADLE_PROJECT_*):
// ни ключа, ни паролей в репозитории нет. Без OH_KEYSTORE release подписывается debug-ключом.
val releaseKeystore = providers.gradleProperty("OH_KEYSTORE").orNull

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

	signingConfigs {
		if (releaseKeystore != null) {
			create("release") {
				storeFile = file(releaseKeystore)
				val password = providers.gradleProperty("OH_KEYSTORE_PASSWORD").orNull
					?: error("Задан OH_KEYSTORE, но нет OH_KEYSTORE_PASSWORD")
				storePassword = password
				keyAlias = providers.gradleProperty("OH_KEY_ALIAS").getOrElse("openhealth")
				keyPassword = providers.gradleProperty("OH_KEY_PASSWORD").getOrElse(password)
			}
		}
	}

	buildTypes {
		release {
			isMinifyEnabled = true
			isShrinkResources = true
			proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
			// Свой ключ, если задан (см. README). С debug-ключом релиз ставится поверх debug-сборки с сохранением данных;
			// со своим — только после удаления приложения, подписанного другим ключом.
			signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
		}
		// Релиз-подобная сборка для замеров производительности: отдельный applicationId (рядом с обычным приложением,
		// данные не пересекаются), подпись debug-ключом. Debug-сборка Compose заметно медленнее релизной.
		create("benchmark") {
			initWith(getByName("release"))
			signingConfig = signingConfigs.getByName("debug")
			applicationIdSuffix = ".bench"
			matchingFallbacks += "release"
		}
		// Для повседневной проверки на телефоне: собирается быстро, как debug (без R8), но в APK нет флага debuggable — с ним
		// Android исполняет код почти без оптимизаций, и анимации Compose дёргаются. Флаг снимает DropDebuggable в готовом манифесте:
		// с isDebuggable = false Gradle после каждой правки заново склеивал бы код всех библиотек.
		// Id тот же, что у benchmark, подпись debug-ключом.
		create("fast") {
			initWith(getByName("debug"))
			applicationIdSuffix = ".bench"
			matchingFallbacks += listOf("release", "debug")
			// Библиотеки только для процессора своего телефона: -POH_ABI=arm64-v8a. Без свойства — для всех, в том числе эмулятора
			providers.gradleProperty("OH_ABI").orNull?.let { ndk.abiFilters += it }
		}
	}
	sourceSets {
		// Загрузка тестовых данных (docs/TESTING.md) нужна и здесь
		getByName("fast") {
			manifest.srcFile("src/debug/AndroidManifest.xml")
			kotlin.directories.add("src/debug/java")
		}
	}
	compileOptions {
		sourceCompatibility = JavaVersion.VERSION_17
		targetCompatibility = JavaVersion.VERSION_17
	}
	buildFeatures {
		compose = true
	}
	androidResources {
		// Только языки приложения (AppLanguages): иначе строки библиотек на других языках сбивают выбор языка системой
		localeFilters += listOf("en", "ru", "es", "de", "fr", "pt")
	}
	testOptions {
		// Язык тестов не зависит от компьютера: ожидаемые строки в них русские
		unitTests.all { it.jvmArgs("-Duser.language=ru", "-Duser.country=RU") }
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

/** Убирает из манифеста флаг debuggable: см. сборку fast. */
abstract class DropDebuggable : DefaultTask() {
	@get:InputFile
	@get:PathSensitive(PathSensitivity.NONE)
	abstract val merged: RegularFileProperty

	@get:OutputFile
	abstract val result: RegularFileProperty

	@TaskAction
	fun run() {
		val flag = "android:debuggable=\"true\""
		val manifest = merged.get().asFile.readText()
		check(flag in manifest) { "В манифесте нет $flag: сборка fast устроена иначе, проверьте app/build.gradle.kts" }
		result.get().asFile.writeText(manifest.replace(flag, ""))
	}
}

// Справочник референсов (catalog/references.json) — общий файл приложения и сервера: в приложении он лежит в assets
androidComponents {
	// Сжатый код: APK втрое меньше и быстрее передаётся на телефон
	onVariants(selector().withBuildType("fast")) { variant ->
		variant.packaging.dex.useLegacyPackaging.set(true)
		val task = tasks.register<DropDebuggable>("dropFastDebuggable")
		variant.artifacts.use(task).wiredWithFiles(DropDebuggable::merged, DropDebuggable::result).toTransform(SingleArtifact.MERGED_MANIFEST)
	}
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
