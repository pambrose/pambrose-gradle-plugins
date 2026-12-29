package com.pambrose.advisories

import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project

/**
 * Gradle plugin that checks the libraries a build ships against security advisories.
 *
 * Apply it once, in the root project.
 */
class AdvisoriesPlugin : Plugin<Project> {
  override fun apply(project: Project) {
    if (project != project.rootProject) {
      throw GradleException("Apply com.pambrose.advisories in the root project, not in ${project.path}: it checks them all")
    }

    project.allprojects {
      val shipped = shippedLibraries()
      tasks.register("shippedLibraries", ShippedLibrariesTask::class.java) {
        description = "Lists the external libraries this project ships."
        libraries.set(shipped)
        report.set(layout.buildDirectory.file("advisories/shipped.txt"))
      }
    }
  }
}
