package com.pambrose.advisories

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.gradle.api.artifacts.result.UnresolvedDependencyResult
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/** Writes the external libraries one project ships, for [AdvisoriesPlugin]'s root task to check. */
@DisableCachingByDefault(because = "Writing the file is quicker than fetching it from a cache")
abstract class ShippedLibrariesTask : DefaultTask() {
  /** Each library as `<project path> <group>:<name>:<version>`. */
  @get:Input
  abstract val libraries: ListProperty<String>

  /** The file to write, one library a line. It is empty when the project ships none. */
  @get:OutputFile
  abstract val report: RegularFileProperty

  @TaskAction
  fun write() = report.get().asFile.writeText(libraries.get().joinToString("\n"))
}

/** The libraries this project ships, each as `<project path> <group>:<name>:<version>`. */
internal fun Project.shippedLibraries(): Provider<List<String>> {
  val project = path
  val none = provider { emptyList<Library>() }
  // Looked up only when the task needs it, once the project's own plugins have added their configurations
  return provider {
    if (!state.executed) {
      throw GradleException(
        "Gradle hasn't configured $project, so there is no telling what it ships. Run the advisories task by its " +
          "name, without a colon, or turn off configure on demand",
      )
    }
    shippedClasspaths()
  }.flatMap { classpaths ->
    classpaths
      .map { it.incoming.resolutionResult.rootComponent.map { root -> externalLibraries(root, project) } }
      .fold(none) { all, more -> all.zip(more) { a, b -> a + b } }
  }.map { libraries -> libraries.distinct().map { "$project $it" }.sorted() }
}

// A JVM module has one. A multiplatform module has one for each JVM target, named after it, and others for its tests.
// Only a target has RuntimeElements, which other modules use. A project that ships nothing has none.
private fun Project.shippedClasspaths(): List<Configuration> =
  if (plugins.hasPlugin("org.jetbrains.kotlin.multiplatform"))
    configurations.names.filter { it.endsWith("RuntimeElements") }
      .mapNotNull { configurations.findByName(it.replace("RuntimeElements", "RuntimeClasspath")) }
      .filter { it.isForJvm() }
  else
    listOfNotNull(configurations.findByName("runtimeClasspath"))

// By the attribute's name, because its type is in the Kotlin plugin, which this one doesn't depend on
private fun Configuration.isForJvm(): Boolean =
  attributes.keySet().any {
    it.name == "org.jetbrains.kotlin.platform.type" && attributes.getAttribute(it).toString() == "jvm"
  }

private fun externalLibraries(
  root: ResolvedComponentResult,
  project: String,
): List<Library> {
  val seen = linkedSetOf(root)
  val queue = ArrayDeque(seen)
  while (queue.isNotEmpty()) {
    queue.removeFirst().dependencies.forEach { dependency ->
      when (dependency) {
        is ResolvedDependencyResult -> dependency.selected.let { if (seen.add(it)) queue.add(it) }

        // Gradle only records this in the graph, and what isn't listed isn't checked. The failure goes in the message
        // because Gradle reports a resolution failure given as the cause instead of this exception.
        is UnresolvedDependencyResult ->
          throw GradleException(
            "Could not resolve ${dependency.attempted.displayName}, which $project ships, to check its advisories: " +
              dependency.failure.message,
          )
      }
    }
  }
  return seen.mapNotNull { it.id as? ModuleComponentIdentifier }
    .map { Library(it.group, it.module, it.version) }
    .distinct()
}
