package com.pambrose.advisories

import org.gradle.api.InvalidUserDataException
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.SetProperty

/** The root project's `advisories` block, in which nothing is required. */
abstract class AdvisoriesExtension {
  internal abstract val ignored: MapProperty<String, String>
  internal abstract val excluded: SetProperty<String>
  internal abstract val libraries: ListProperty<String>
  internal abstract val repositories: MapProperty<String, List<String>>

  /** Doesn't fail the build for the advisory [id], `GHSA-xxxx-xxxx-xxxx`, and prints the [reason] on every run. */
  fun ignore(
    id: String,
    reason: String,
  ) {
    if (reason.isBlank()) throw InvalidUserDataException("ignore(\"$id\") needs a reason, which every run prints")
    ignored.put(id, reason)
  }

  /**
   * Says which GitHub [repositories], each `owner/name`, publish the advisories of [library], a `group` or a
   * `group:name`. Give none when its project has no repository on GitHub. This wins over the plugin's own list.
   */
  fun repository(
    library: String,
    vararg repositories: String,
  ) = this.repositories.put(library, repositories.toList())

  /** Leaves out the project at [projectPath], such as `:examples`, because it isn't shipped. */
  fun exclude(projectPath: String) = excluded.add(projectPath)

  /** Also checks [coordinates], `group:name:version`, such as a version the build forces on one of its own tools. */
  fun library(coordinates: String) = libraries.add(Library.parse(coordinates).toString())
}
