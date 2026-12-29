package com.pambrose.advisories

import javax.inject.Inject
import org.gradle.api.InvalidUserDataException
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.SetProperty

/** The root project's `advisories` block, in which nothing is required. */
abstract class AdvisoriesExtension @Inject constructor(objects: ObjectFactory) {
  internal val ignored: MapProperty<String, String> = objects.mapProperty(String::class.java, String::class.java)
  internal val excluded: SetProperty<String> = objects.setProperty(String::class.java)
  internal val libraries: ListProperty<String> = objects.listProperty(String::class.java)

  @Suppress("UNCHECKED_CAST")
  internal val repositories: MapProperty<String, List<String>> =
    objects.mapProperty(String::class.java, List::class.java) as MapProperty<String, List<String>>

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
