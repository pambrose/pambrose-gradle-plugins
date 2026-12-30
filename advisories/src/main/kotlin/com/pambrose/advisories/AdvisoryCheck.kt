package com.pambrose.advisories

import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors

/** An advisory that applies to a library the build ships. */
internal data class Match(
  val library: Library,
  /** The projects that ship it. */
  val modules: Set<String>,
  val advisory: Advisory,
  /** The version that fixes it, as the advisory gives it, or null when there is none. */
  val fixedIn: String?,
  /** What couldn't be read in the advisory, which then counts as applying. */
  val note: String?,
)

internal data class CheckResult(
  /** Matches that must fail the build. */
  val failing: List<Match>,
  /** Matches that needn't, being low or medium with no fixed version to move to. */
  val listed: List<Match>,
  val ignored: List<Match>,
  /** Ignored advisories that match nothing. */
  val unusedIgnores: Set<String>,
  val libraries: Int,
  val repositories: Int,
  /** How many advisories the repositories publish. */
  val advisories: Int,
)

/** Decides which advisories apply to the libraries a build ships. [ignored] gives a reason for each advisory ID. */
internal class AdvisoryCheck(
  private val github: GitHub,
  private val repositories: RepositoryList,
  private val ignored: Map<String, String>,
) {
  /** Checks the libraries [shipped], each with the projects that ship it. */
  fun run(shipped: Map<Library, Set<String>>): CheckResult {
    val sources = sources(shipped.keys)
    val asked = shipped.keys.flatMap { it.identities }.toSet()
    val publishers = sources.values.flatten().distinct()
    // The database takes its own calls one after another, so the repositories are asked meanwhile
    val answers =
      concurrently(
        listOf({ github.databaseAdvisories(asked) }) + publishers.map { { github.projectAdvisories(it) } },
      )
    val inDatabase = databaseFindings(shipped.keys, answers.first())
    val listings = publishers.zip(answers.drop(1)).toMap()
    val inProjects =
      sources.flatMap { (library, repositories) ->
        repositories.flatMap { repository ->
          listings.getValue(repository).mapNotNull { find(library, it, repository) }
        }
      }

    val matches =
      (inDatabase + settled(inProjects, inDatabase))
        .groupBy { it.key }
        .map { (_, same) -> merge(same, shipped.getValue(same.first().library)) }
        .sortedWith(
          compareByDescending<Match> { it.advisory.severity }
            .thenBy { it.library.toString() }
            .thenBy { it.advisory.id },
        )
    val (ignoredMatches, others) = matches.partition { it.advisory.id in ignored }
    val (listed, failing) = others.partition { it.fixedIn == null && it.advisory.severity in MAY_WAIT }
    return CheckResult(
      failing = failing,
      listed = listed,
      ignored = ignoredMatches,
      unusedIgnores = ignored.keys - matches.map { it.advisory.id }.toSet(),
      libraries = shipped.size,
      repositories = listings.size,
      advisories = listings.values.sumOf { it.size },
    )
  }

  private fun sources(libraries: Set<Library>): Map<Library, List<String>> {
    val unlisted = libraries.filter { repositories.repositoriesFor(it) == null }.map { it.id }.distinct().sorted()
    if (unlisted.isNotEmpty())
      throw IncompleteCheckException(
        "these libraries aren't in the list of who publishes advisories. Add each to the advisories block, or leave " +
          "its repositories out if it has none on GitHub:\n" +
          unlisted.joinToString("\n") { "  repository(\"$it\", \"owner/name\")" },
      )
    return libraries.associateWith { repositories.repositoriesFor(it).orEmpty() }
  }

  // GitHub has already compared the versions, so an advisory it returns always applies to something
  private fun databaseFindings(
    libraries: Set<Library>,
    advisories: List<Advisory>,
  ): List<Finding> =
    advisories.flatMap { advisory ->
      val named = libraries.filter { advisory.covers(it) }
      if (named.isEmpty())
        throw IncompleteCheckException("GitHub returned ${advisory.id}, which names none of the libraries asked about")
      named.mapNotNull { find(it, advisory) }.ifEmpty {
        named.map { Finding(it, advisory, fixedIn(it, advisory.packages), RANGE_UNREAD) }
      }
    }

  // What the advisory says about the library, or null when it certainly doesn't apply
  private fun find(
    library: Library,
    advisory: Advisory,
    repository: String? = null,
  ): Finding? {
    val entries = advisory.packages.filter { names(it.name, library) == Answer.YES }
    val applying =
      advisory.packages.mapNotNull { affected ->
        val name = names(affected.name, library, repository)
        val version = affects(library.version, affected.range, affected.patched)
        when {
          name == Answer.NO || version == Answer.NO -> null
          isLeftToAnother(library.version, affected, entries) -> null
          name == Answer.UNREADABLE -> affected to NAME_UNREAD
          version == Answer.UNREADABLE -> affected to RANGE_UNREAD
          else -> affected to null
        }
      }
    if (applying.isEmpty()) return null
    // What is certain comes before what couldn't be read
    val certain = applying.filter { (_, note) -> note == null }.ifEmpty { applying }
    return Finding(library, advisory, fixedIn(library, certain.map { it.first }), certain.first().second)
  }

  // The projects' findings without those that the database, asked about the same library, says don't affect its
  // version. The others get the database's severity when that is higher.
  private fun settled(
    inProjects: List<Finding>,
    inDatabase: List<Finding>,
  ): List<Finding> {
    val known = inDatabase.map { it.key }.toSet()
    val unknown = inProjects.filter { it.key !in known }.map { it.advisory.id }.distinct()
    val entries = unknown.zip(concurrently(unknown.map { { github.databaseAdvisory(it) } })).toMap()
    return inProjects.mapNotNull { finding ->
      val entry = entries[finding.advisory.id]
      when {
        finding.key in known || entry == null -> finding
        entry.reviewed && entry.covers(finding.library) && find(finding.library, entry) == null -> null
        else -> finding.withSeverity(maxOf(finding.advisory.severity, entry.severity))
      }
    }
  }

  private fun merge(
    same: List<Finding>,
    modules: Set<String>,
  ): Match {
    val first = same.first()
    return Match(
      library = first.library,
      modules = modules,
      advisory = first.advisory.copy(severity = same.maxOf { it.advisory.severity }),
      fixedIn = same.firstNotNullOfOrNull { it.fixedIn },
      note = if (same.any { it.note == null }) null else first.note,
    )
  }

  private class Finding(
    val library: Library,
    val advisory: Advisory,
    val fixedIn: String?,
    val note: String?,
  ) {
    val key = library to advisory.id

    fun withSeverity(severity: Severity) = Finding(library, advisory.copy(severity = severity), fixedIn, note)
  }

  private companion object {
    const val CALLS_AT_ONCE = 8
    const val RANGE_UNREAD = "its version range couldn't be read"
    const val NAME_UNREAD = "its library name couldn't be read"
    val MAY_WAIT = setOf(Severity.LOW, Severity.MEDIUM)

    fun Advisory.covers(library: Library) = packages.any { names(it.name, library) == Answer.YES }

    // Text that has a number in it but no later version we can read still says there is a fix
    fun fixedIn(
      library: Library,
      packages: List<AffectedPackage>,
    ): String? =
      packages.firstNotNullOfOrNull { fixedVersion(library.version, it.patched) }
        ?: packages.firstNotNullOfOrNull { affected -> affected.patched?.trim()?.takeIf { it.any(Char::isDigit) } }

    /** What each of [calls] returns, in the same order. */
    fun <T> concurrently(calls: List<() -> T>): List<T> {
      val pool = Executors.newFixedThreadPool(CALLS_AT_ONCE)
      try {
        return calls.map { pool.submit(Callable(it)) }.map { it.get() }
      } catch (e: ExecutionException) {
        throw e.cause ?: e
      } finally {
        pool.shutdownNow()
      }
    }
  }
}
