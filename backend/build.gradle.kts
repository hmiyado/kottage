import com.github.hmiyado.BuildConfigTemplate
import com.github.hmiyado.MiseVersions
import org.gradle.api.tasks.testing.logging.TestLogEvent
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    application
    alias(libs.plugins.kotlin)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.openApi)
}

group = "kottage"
version = "v1"

val generatedSourcePath =
    layout.buildDirectory
        .dir("generated/src/main/kotlin")
        .get()
        .asFile
tasks.register("generateBuildConfig") {
    val versionFile =
        layout.buildDirectory
            .file("generated/version.txt")
            .get()
            .asFile
    outputs.dir(generatedSourcePath)
    outputs.file(versionFile)
    doLast {
        val template = BuildConfigTemplate.from(version.toString())
        versionFile.writeText(template.version)
        template.writeKotlinFileTo(generatedSourcePath)
    }
}

application {
    if (System.getProperties().getProperty("cli") != null) {
        // CliEntrypoint lives in the `application` package (moved from `cli` previously);
        // keep this in sync if it moves again, since it is a plain string reference.
        mainClass.set("com.github.hmiyado.kottage.application.CliEntrypoint")
    } else {
        mainClass.set("io.ktor.server.netty.EngineMain")
    }
}

// https://github.com/OpenAPITools/openapi-generator/tree/master/modules/openapi-generator-gradle-plugin
// https://github.com/OpenAPITools/openapi-generator/blob/master/docs/generators/kotlin-server.md
openApiGenerate {
    generatorName.set("kotlin-server")
    inputSpec.set("$rootDir/../api-spec/root.json")
    val generatedDirPath =
        layout
            .buildDirectory
            .dir("generated")
            .get()
            .asFile
            .absolutePath
    outputDir.set(generatedDirPath)
    templateDir.set("$rootDir/src/main/resources/template")
    ignoreFileOverride.set("$rootDir/.openapi-generator-ignore")
    val rootPackage = "com.github.hmiyado.kottage.openapi"
    packageName.set(rootPackage)
    library.set("ktor")
    typeMappings.set(
        mutableMapOf(
            "DateTime" to "java.time.ZonedDateTime",
        ),
    )
    configOptions.put("enumPropertyNaming", "PascalCase")
    verbose.set(false)
}

sourceSets {
    main {
        java.srcDir(generatedSourcePath)
    }
}

repositories {
    mavenCentral()
}

val generateBuildConfig by tasks.getting(Task::class)
val openApiGenerate by tasks.getting(Task::class) {
    // inputSpec は root.json しか監視しないため、$ref で参照する分割ファイルも入力に含める
    inputs.dir("$rootDir/../api-spec")
}
// mise.toml (リポジトリルート) を Java バージョンの Single Source of Truth とする
val miseJavaVersion = MiseVersions.readJavaMajorVersion(File(rootDir, "../mise.toml"))
java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(miseJavaVersion))
    }
    sourceCompatibility = JavaVersion.toVersion(miseJavaVersion)
    targetCompatibility = JavaVersion.toVersion(miseJavaVersion)
}
kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.fromTarget(miseJavaVersion))
    }
}
val compileKotlin by tasks.getting(KotlinCompile::class) {
    dependsOn(generateBuildConfig, openApiGenerate)
}
tasks.getByName("compileTestKotlin") {
    dependsOn(generateBuildConfig, openApiGenerate)
}
tasks.getByName("runKtlintCheckOverMainSourceSet") {
    dependsOn(generateBuildConfig, openApiGenerate)
}
val test by tasks.getting(Test::class) {
    useJUnitPlatform()
    jvmArgs = listOf("-Dio.ktor.development=false")
    testLogging {
        showStandardStreams = true
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        events = setOf(TestLogEvent.SKIPPED, TestLogEvent.PASSED, TestLogEvent.FAILED)
    }
}

dependencies {
    implementation(libs.bundles.kottage)
    testImplementation(libs.bundles.testKottage)
}
