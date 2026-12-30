package com.pambrose.advisories

import java.io.File
import kotlin.io.path.createTempDirectory
import org.gradle.testkit.runner.GradleRunner

/** A Gradle build in a temporary folder, with a Maven repository of its own to resolve made-up libraries from. */
internal class TestProject {
  val dir: File = createTempDirectory("advisories").toFile().canonicalFile
  private val settings = dir.resolve("settings.gradle.kts")

  init {
    settings.writeText(
      """
      dependencyResolutionManagement {
        repositories {
          maven { url = uri("repo") }
          mavenCentral()
        }
      }
      rootProject.name = "test-project"
      """.trimIndent(),
    )
    build("""plugins { id("com.pambrose.advisories") }""")
  }

  /** Publishes [coordinates] to the build's repository, depending at runtime on each of [dependsOn]. */
  fun library(
    coordinates: String,
    vararg dependsOn: String,
  ) {
    val (group, name, version) = coordinates.split(":")
    val folder = dir.resolve("repo/${group.replace('.', '/')}/$name/$version").apply { mkdirs() }
    folder.resolve("$name-$version.jar").writeText("")
    folder.resolve("$name-$version.pom").writeText(
      """
      <project>
        <modelVersion>4.0.0</modelVersion>
        ${xml(coordinates)}
        <dependencies>
          ${dependsOn.joinToString("\n") { "<dependency>${xml(it)}<scope>runtime</scope></dependency>" }}
        </dependencies>
      </project>
      """.trimIndent(),
    )
  }

  fun build(script: String) = dir.resolve("build.gradle.kts").writeText(script)

  /** Adds the module at [path], such as `:app`. */
  fun module(
    path: String,
    script: String,
  ) {
    settings.appendText("\ninclude(\"$path\")")
    val folder = dir.resolve(path.removePrefix(":").replace(':', '/')).apply { mkdirs() }
    folder.resolve("build.gradle.kts").writeText(script)
  }

  /** Adds the Java library module at [path], with [dependencies]. */
  fun javaModule(
    path: String,
    dependencies: String,
  ) = module(path, "plugins { `java-library` }\ndependencies {\n${dependencies.trimIndent()}\n}\n")

  /** What the project in [folder] was found to ship. */
  fun shipped(folder: String = "app"): String = dir.resolve("$folder/build/advisories/shipped.txt").readText()

  fun runner(vararg arguments: String): GradleRunner =
    GradleRunner.create()
      .withProjectDir(dir)
      .withPluginClasspath()
      .withArguments(arguments.toList())

  private fun xml(coordinates: String): String {
    val (group, name, version) = coordinates.split(":")
    return "<groupId>$group</groupId><artifactId>$name</artifactId><version>$version</version>"
  }
}
