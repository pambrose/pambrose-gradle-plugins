import com.github.benmanes.gradle.versions.updates.DependencyUpdatesTask
import org.gradle.plugins.signing.Sign
import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.SourcesJar
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.api.tasks.testing.logging.TestLogEvent

plugins {
  `kotlin-dsl`
  `java-gradle-plugin`
  alias(libs.plugins.ben.manes.versions)
  alias(libs.plugins.dokka)
  alias(libs.plugins.maven.publish)
}

val groupId = group.toString()
val artifactId = "pambrose-gradle-plugins"
val githubUrl = "https://github.com/pambrose/$artifactId"

// What this project and the advisories module share. What their POMs have in common is in gradle.properties.
allprojects {
  findProperty("overrideVersion")?.toString()?.let { version = it }

  tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    testLogging {
      events = setOf(TestLogEvent.PASSED, TestLogEvent.SKIPPED, TestLogEvent.FAILED, TestLogEvent.STANDARD_ERROR)
      exceptionFormat = TestExceptionFormat.FULL
      showStandardStreams = false
    }
  }

  // Skip signing when no GPG key is provided (e.g., local publishing)
  tasks.withType<Sign>().configureEach {
    isEnabled = project.findProperty("signingInMemoryKey") != null
  }

  // Fix implicit dependency: plugin marker publications need explicit dependency on signing
  tasks.withType<PublishToMavenRepository>().configureEach {
    dependsOn(tasks.withType<Sign>())
  }

  tasks.withType<PublishToMavenLocal>().configureEach {
    dependsOn(tasks.withType<Sign>())
  }
}

repositories {
  mavenCentral()
  gradlePluginPortal()
}

// Declares the dependency versions that plugins inject into consuming projects (see generateBuildConfig).
// Nothing in the build resolves them; the resolvable configuration exists only because dependencyUpdates
// skips configurations that cannot be resolved.
val injectedDefaults = configurations.dependencyScope("injectedDefaults")
configurations.resolvable("injectedDefaultsClasspath") {
  extendsFrom(injectedDefaults.get())
}

// The Kotlin Gradle plugin, for the functional tests alone. Kotlinter uses the one that a build applies, but TestKit
// loads the plugins under test where they can't see the plugins that a test's build applies. Don't make it a dependency
// of the artifact: Gradle would raise the Kotlin version of every build that applies one of these plugins and is behind
// it.
val functionalTestPlugins = configurations.dependencyScope("functionalTestPlugins")
val functionalTestPluginsClasspath = configurations.resolvable("functionalTestPluginsClasspath") {
  extendsFrom(functionalTestPlugins.get())
  attributes.addAllLater(configurations.runtimeClasspath.get().attributes)
}
tasks.pluginUnderTestMetadata {
  pluginClasspath.from(functionalTestPluginsClasspath)
}

dependencies {
  implementation(libs.kotlinter.gradle)

  testImplementation(libs.kotest.runner.junit5)
  testImplementation(libs.kotest.assertions.core)

  functionalTestPlugins(libs.kotlin.gradle.plugin)

  injectedDefaults(libs.logback.classic)
  injectedDefaults(libs.kotest.runner.junit5)
}

kotlin {
  jvmToolchain(libs.versions.jvm.get().toInt())
}

tasks.test {
  // ArtifactTest reads the POM
  dependsOn("generatePomFileForPluginMavenPublication")
  inputs.file(layout.buildDirectory.file("publications/pluginMaven/pom-default.xml"))
    .withPropertyName("pom")
    .withPathSensitivity(PathSensitivity.NONE)
}

val generatedSrcDir = layout.buildDirectory.dir("generated/sources/buildconfig/kotlin/main")

val generateBuildConfig = tasks.register("generateBuildConfig") {
  val logbackVersion = libs.versions.logback.get()
  val kotestVersion = libs.versions.kotest.get()
  val outputDir = generatedSrcDir
  val pkg = groupId
  inputs.property("logbackVersion", logbackVersion)
  inputs.property("kotestVersion", kotestVersion)
  outputs.dir(outputDir)
  doLast {
    val dir = outputDir.get().asFile.resolve(pkg.replace('.', '/')).apply { mkdirs() }
    dir.resolve("BuildConfig.kt").writeText(
      """
      package $pkg

      internal object BuildConfig {
        const val DEFAULT_LOGBACK_VERSION = "$logbackVersion"
        const val DEFAULT_KOTEST_VERSION = "$kotestVersion"
      }
      """.trimIndent() + "\n",
    )
  }
}

sourceSets.main {
  kotlin.srcDir(generateBuildConfig)
}

tasks.withType<DependencyUpdatesTask> {
  rejectVersionIf {
    listOf("-RC", "-BETA", "-ALPHA", "-M").any { candidate.version.uppercase().contains(it) }
  }

  // Prints only what is behind, and what could not be checked. The plugin's own report, which `make versions-all`
  // asks for with --output-formatter=plain, also lists every dependency already up to date.
  outputFormatter {
    val behind = outdated.dependencies.sortedBy { "${it.group}:${it.name}" }
    if (behind.isEmpty()) println("All dependencies are up to date")
    behind.forEach { d ->
      val latest = with(d.available) { release ?: milestone ?: integration }
      println(" - ${d.group}:${d.name} ${d.version} -> $latest")
    }
    unresolved.dependencies.sortedBy { "${it.group}:${it.name}" }.forEach {
      println(" ? ${it.group}:${it.name}:${it.version} could not be checked")
    }
    if (gradle.current.isUpdateAvailable) {
      println(" - Gradle ${gradle.running.version} -> ${gradle.current.version}")
    }
  }
}

fun NamedDomainObjectContainer<PluginDeclaration>.plugin(
  name: String,
  id: String,
) {
  create(name) {
    this.id = "$groupId.$id"
    this.implementationClass = "$groupId.$name"
  }
}

gradlePlugin {
  plugins {
    plugin("EnvVarPlugin", "envvar")
    plugin("PublishingPlugin", "publishing")
    plugin("KotlinterPlugin", "kotlinter")
    plugin("TestingPlugin", "testing")
  }
}

dokka {
  moduleName.set(artifactId)
  pluginsConfiguration.html {
    homepageLink.set(githubUrl)
    footerMessage.set(artifactId)
  }
}

mavenPublishing {
  configure(
    com.vanniktech.maven.publish.GradlePlugin(
      javadocJar = JavadocJar.Dokka("dokkaGeneratePublicationHtml"),
      sourcesJar = SourcesJar.Sources(),
    ),
  )
  coordinates(groupId, artifactId, version.toString())

  pom {
    name.set(artifactId)
    description.set("Helpful Gradle plugins for Java and Kotlin projects")
  }

  publishToMavenCentral(automaticRelease = true)
  signAllPublications()
}
