package com.pambrose.advisories

import java.io.ByteArrayOutputStream
import javax.inject.Inject
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask
import org.gradle.process.ExecOperations

/** Checks what the build ships against GitHub's security advisories, and fails when one applies. */
@UntrackedTask(because = "Advisories are published without the build changing")
abstract class AdvisoriesTask @Inject constructor(private val exec: ExecOperations) : DefaultTask() {
  /** The projects to check. */
  @get:Input
  abstract val projects: ListProperty<String>

  /** What each of those projects ships, as [ShippedLibrariesTask] writes it. */
  @get:InputFiles
  @get:PathSensitive(PathSensitivity.NONE)
  abstract val reports: ConfigurableFileCollection

  /** More libraries to check, as `group:name:version`. */
  @get:Input
  abstract val libraries: ListProperty<String>

  /** Why each ignored advisory doesn't matter, by its ID. */
  @get:Input
  abstract val ignored: MapProperty<String, String>

  /** The repositories that publish a library's advisories, by `group` or `group:name`, besides the plugin's list. */
  @get:Input
  abstract val repositories: MapProperty<String, List<String>>

  /** The command that runs GitHub's command-line tool. */
  @get:Input
  abstract val gh: Property<String>

  /** Checks every library, prints the advisories that apply, and fails when one of them must be dealt with. */
  @TaskAction
  fun check() {
    val shippedBy = reports.files.flatMap { it.readLines() }.map(::shippedLibrary)
    if (shippedBy.isEmpty())
      throw GradleException("No shipped libraries were found in any project, so there was nothing to check")

    val shipped =
      (shippedBy + libraries.get().map { Library.parse(it) to "build" })
        .groupBy({ (library, _) -> library }, { (_, project) -> project })
        .mapValues { (_, projects) -> projects.toSortedSet() }
    val list = RepositoryList.bundled() + repositories.get()
    val result = AdvisoryCheck(GhCli(::runGh), list, ignored.get()).run(shipped)

    val checked = shippedBy.map { (_, project) -> project }.toSet()
    print(result, checked)
    val failing = result.failing.advisories()
    if (failing > 0)
      throw GradleException(
        "${applies(failing)} to what this build ships. Move to a fixed version, or ignore the advisory in the " +
          "advisories block of the root project, with the reason",
      )
  }

  @Suppress("TooGenericExceptionCaught") // Any failure here means the check is incomplete
  private fun runGh(arguments: List<String>): GhResult {
    val output = ByteArrayOutputStream()
    val error = ByteArrayOutputStream()
    val result =
      try {
        exec.exec {
          commandLine(listOf(gh.get()) + arguments)
          standardOutput = output
          errorOutput = error
          isIgnoreExitValue = true
        }
      } catch (e: RuntimeException) {
        throw IncompleteCheckException(
          "${gh.get()} couldn't be run. Install it from https://cli.github.com: ${e.message}",
        )
      }
    return GhResult(result.exitValue, output.toString(Charsets.UTF_8), error.toString(Charsets.UTF_8))
  }

  private fun print(
    result: CheckResult,
    checked: Set<String>,
  ) {
    if (result.listed.isNotEmpty()) {
      say("These are low or medium and have no fixed version, so they don't fail the build:")
      result.listed.describe().forEach(::say)
    }
    result.ignored.forEach { say("Ignored ${it.advisory.id} in ${it.library}: ${ignored.get()[it.advisory.id]}") }
    result.unusedIgnores.forEach {
      say("$it matches nothing this build ships any more, so remove it from the advisories block")
    }
    result.failing.describe().forEach(::say)

    val others =
      listOf(result.listed to "listed", result.ignored to "ignored").filter { (some, _) -> some.isNotEmpty() }
    val failing = result.failing.advisories()
    val outcome =
      others.map { (some, what) -> "${some.advisories()} $what" } +
        when {
          failing > 0 -> applies(failing)
          others.isEmpty() -> "no advisories apply"
          else -> "no others apply"
        }
    say(
      "Checked ${count(result.libraries, "library", "libraries")} in ${count(checked.size, "module")} against " +
        "GitHub's database and ${count(result.advisories, "advisory", "advisories")} from " +
        "${count(result.repositories, "repository", "repositories")}: ${outcome.joinToString()}",
    )
    val shipNothing = projects.get() - checked
    if (shipNothing.isNotEmpty())
      say("No JVM libraries to check in: " + shipNothing.joinToString { if (it == ":") "root project" else it })
  }

  // Shown with --quiet too. What maintainers wrote is kept from moving the cursor or adding lines.
  private fun say(line: String) = logger.quiet(line.replace(CONTROL_CHARACTERS, " "))

  private companion object {
    val CONTROL_CHARACTERS = Regex("""\p{Cntrl}+""")

    fun List<Match>.describe(): List<String> =
      groupBy { it.library }.values.flatMap { matches ->
        listOf(matches.first().run { "$library (${modules.joinToString()})" }) +
          matches.flatMap { match ->
            listOfNotNull(
              match.advisory.run {
                val fix = match.fixedIn?.let { "fixed in $it" } ?: "no fixed version"
                "  $id, ${severity.name.lowercase()}, $fix: $summary"
              },
              match.note?.let { "  It may not apply: $it" },
              "  ${match.advisory.url}",
            )
          }
      }

    /** How many different advisories these are, since one can cover several libraries. */
    fun List<Match>.advisories() = distinctBy { it.advisory.id }.size

    fun applies(advisories: Int) = count(advisories, "advisory applies", "advisories apply")

    fun count(
      number: Int,
      one: String,
      many: String = "${one}s",
    ) = "$number ${if (number == 1) one else many}"
  }
}
