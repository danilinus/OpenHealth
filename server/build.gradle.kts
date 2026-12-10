plugins {
	alias(libs.plugins.kotlin.jvm)
	alias(libs.plugins.kotlin.serialization)
	application
}

kotlin {
	jvmToolchain(21)
}

application {
	mainClass.set("oh.server.MainKt")
}

// Справочник референсов — общий файл приложения и сервера
sourceSets {
	main {
		resources.srcDir(rootProject.file("catalog"))
	}
}

dependencies {
	implementation(libs.ktor.server.core)
	implementation(libs.ktor.server.netty)
	implementation(libs.ktor.server.cors)
	implementation(libs.ktor.server.content.negotiation)
	implementation(libs.ktor.serialization.json)
	implementation(libs.kotlinx.serialization.json)
	implementation(libs.sqlite.jdbc)
	implementation(libs.logback)

	testImplementation(libs.ktor.server.test.host)
	testImplementation(libs.kotlin.test)
}
