package com.pambrose.advisories

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Project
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

// A multiplatform module's JVM target has jvmRuntimeClasspath, a JVM module runtimeClasspath, and a project that ships
// nothing neither. Looked up only when the task needs it, once the project's own plugins have added theirs.
internal fun Project.shippedLibraries(): Provider<List<String>> {
  val project = path
  return provider {
    configurations.findByName("jvmRuntimeClasspath") ?: configurations.findByName("runtimeClasspath")
  }.flatMap { it.incoming.resolutionResult.rootComponent }
    .map { root -> externalLibraries(root, project).map { "$project $it" }.sorted() }
    .orElse(emptyList())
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
