import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.api.tasks.javadoc.Javadoc
import org.gradle.api.tasks.testing.Test
import org.gradle.api.plugins.quality.Checkstyle
import org.gradle.external.javadoc.StandardJavadocDocletOptions
import org.gradle.api.artifacts.VersionCatalogsExtension

plugins {
    `java-library`
    checkstyle
    id("com.diffplug.spotless")
    id("net.ltgt.errorprone")
}

group = "org.openra2"
version = "0.1.0"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(21)
    options.isFork = true
    options.compilerArgs.addAll(
        listOf(
            "-Xlint:all,-serial,-processing",
            "-Werror",
        ),
    )
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // 解析零售 ra2.mix（约 269 MiB）及其内嵌包时需要足够堆内存。
    maxHeapSize = "2g"
    testLogging {
        events("passed", "skipped", "failed")
    }
}

tasks.withType<Javadoc>().configureEach {
    options.encoding = "UTF-8"
    (options as StandardJavadocDocletOptions).apply {
        charset("UTF-8")
        docEncoding = "UTF-8"
        windowTitle = "OpenRA2"
        locale = "zh_CN"
        addStringOption("Xdoclint:all", "-quiet")
    }
}

val logicModules = setOf("openra2-core", "openra2-simulation")
checkstyle {
    toolVersion = "10.21.2"
    isIgnoreFailures = false
    maxWarnings = 0
    maxErrors = 0
    configFile =
        if (project.name in logicModules) {
            rootProject.file("config/checkstyle/checkstyle-logic.xml")
        } else {
            rootProject.file("config/checkstyle/checkstyle.xml")
        }
    configDirectory.set(rootProject.file("config/checkstyle"))
}

tasks.named<Checkstyle>("checkstyleTest") {
    configFile = rootProject.file("config/checkstyle/checkstyle-test.xml")
}

spotless {
    java {
        target("src/**/*.java")
        googleJavaFormat("1.25.2").aosp()
        encoding("UTF-8")
        endWithNewline()
        trimTrailingWhitespace()
    }
}

val catalogs = extensions.getByType<VersionCatalogsExtension>()
val libs = catalogs.named("libs")

dependencies {
    implementation(libs.findLibrary("slf4j-api").get())
    testImplementation(libs.findLibrary("junit-jupiter").get())
    testRuntimeOnly(libs.findLibrary("junit-platform-launcher").get())
    testRuntimeOnly(libs.findLibrary("slf4j-simple").get())
    add("errorprone", libs.findLibrary("errorprone-core").get())
}
