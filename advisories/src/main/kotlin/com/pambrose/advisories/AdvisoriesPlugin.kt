package com.pambrose.advisories

import java.util.concurrent.Callable
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.TaskProvider

/**
 * Gradle plugin that checks the libraries a build ships against security advisories.
 *
 * Apply it once, in the root project. It adds the `advisories` task there, which [AdvisoriesExtension] configures.
 */
class AdvisoriesPlugin : Plugin<Project> {
  override fun apply(project: Project) {
    if (project != project.rootProject) {
      throw GradleException("Apply com.pambrose.advisories in the root project, not in ${project.path}")
    }

    val extension = project.extensions.create("advisories", AdvisoriesExtension::class.java)
    val lists = mutableMapOf<String, TaskProvider<ShippedLibrariesTask>>()
    project.allprojects {
      val shipped = shippedLibraries()
      lists[path] =
        tasks.register("shippedLibraries", ShippedLibrariesTask::class.java) {
          description = "Lists the external libraries this project ships."
          libraries.set(shipped)
          report.set(layout.buildDirectory.file("advisories/shipped.txt"))
        }
    }

    // Read only once the build script has run, so that it can exclude projects after applying the plugin
    val included = project.provider { lists - extension.excluded.get() }
    project.tasks.register("advisories", AdvisoriesTask::class.java) {
      group = "verification"
      description = "Checks the libraries this build ships against GitHub's security advisories."
      // By path, which makes Gradle configure each project first, with configure on demand too
      dependsOn(Callable { included.get().keys.map { "${it.removeSuffix(":")}:shippedLibraries" } })
      projects.set(included.map { it.keys.sorted() })
      reports.from(Callable { included.get().values.map { list -> list.flatMap { it.report } } })
      libraries.set(extension.libraries)
      ignored.set(extension.ignored)
      repositories.set(extension.repositories)
      gh.set(project.providers.gradleProperty("advisories.gh").orElse("gh"))
    }
  }
}
