package com.pambrose.advisories

import groovy.json.JsonSlurper
import org.gradle.api.GradleException

/** How serious an advisory is, in order. */
internal enum class Severity { UNKNOWN, LOW, MEDIUM, HIGH, CRITICAL }

/** One library an advisory covers, as its maintainer wrote it. */
internal data class AffectedPackage(
  val name: String?,
  val range: String?,
  val patched: String?,
)

internal data class Advisory(
  val id: String,
  val severity: Severity,
  val summary: String,
  val url: String,
  val packages: List<AffectedPackage>,
  /** Whether GitHub has checked it, which only its database's advisories can be. */
  val reviewed: Boolean = false,
)

/** The check couldn't be finished, so there is no telling whether an advisory applies. */
internal class IncompleteCheckException(message: String) : GradleException("The check is incomplete: $message")

/**
 * Where advisories come from, leaving out any that were withdrawn. Each function throws [IncompleteCheckException] when
 * it can't answer.
 */
internal interface GitHub {
  /** The advisories in GitHub's database that cover any of [libraries] at the versions given. */
  fun databaseAdvisories(libraries: Collection<Library>): List<Advisory>

  /** The advisory called [id] in GitHub's database, or null when the database doesn't have it. */
  fun databaseAdvisory(id: String): Advisory?

  /** Every advisory published in [repository], `owner/name`. */
  fun projectAdvisories(repository: String): List<Advisory>
}

internal data class GhResult(
  val exitCode: Int,
  val output: String,
  val error: String,
)

/** Asks GitHub through its command-line tool, which [gh] runs with the arguments given. */
internal class GhCli(private val gh: (List<String>) -> GhResult) : GitHub {
  override fun databaseAdvisories(libraries: Collection<Library>): List<Advisory> =
    libraries.chunked(LIBRARIES_PER_CALL).flatMap { some ->
      val affects = some.joinToString(",") { "${it.id}@${it.version}" }
      list(
        "/advisories",
        listOf("-X", "GET", "/advisories", "--paginate") +
          listOf("ecosystem=maven", "per_page=100", "affects=$affects").flatMap { listOf("-f", it) },
      )
    }

  override fun databaseAdvisory(id: String): Advisory? {
    val path = "/advisories/$id"
    val result = gh(listOf("api", path))
    return if (result.exitCode == 1 && "HTTP 404" in result.error) null else read(path, result) { advisory(it) }
  }

  override fun projectAdvisories(repository: String): List<Advisory> {
    val path = "repos/$repository/security-advisories"
    return list(path, listOf("$path?state=published&per_page=100", "--paginate"))
  }

  private fun list(
    path: String,
    arguments: List<String>,
  ): List<Advisory> =
    read(path, gh(listOf("api") + arguments)) { json -> (json as List<*>).mapNotNull { advisory(it) } }

  @Suppress("TooGenericExceptionCaught") // Any failure here means the check is incomplete
  private fun <T> read(
    path: String,
    result: GhResult,
    convert: (Any?) -> T,
  ): T {
    when (result.exitCode) {
      0 -> Unit
      NOT_LOGGED_IN -> throw IncompleteCheckException("GitHub needs a login to read $path; run gh auth login")
      else -> throw IncompleteCheckException("GitHub did not return $path: ${result.error.trim()}")
    }
    return try {
      // In brackets, because the parser ignores anything after the first value, such as a second page
      convert((JsonSlurper().parseText("[${result.output}]") as List<*>).single())
    } catch (e: RuntimeException) {
      // Whatever went wrong, the reply isn't the advisories asked for
      throw IncompleteCheckException("GitHub's reply for $path couldn't be read: $e")
    }
  }

  // Null when it was withdrawn
  private fun advisory(json: Any?): Advisory? {
    val fields = json as Map<*, *>
    val packages = (fields["vulnerabilities"] as List<*>?).orEmpty().map { it as Map<*, *> }
    return Advisory(
      id = fields["ghsa_id"] as String,
      severity =
        Severity.entries.find { it.name.equals(fields["severity"] as String?, ignoreCase = true) } ?: Severity.UNKNOWN,
      summary = (fields["summary"] as String?).orEmpty(),
      url = (fields["html_url"] as String?).orEmpty(),
      // One that lists nothing still says something about its project, so it is kept as a package that can't be read
      packages =
        packages.ifEmpty { listOf(emptyMap<Any, Any>()) }.mapNotNull { entry ->
          val details = (entry["package"] as Map<*, *>?).orEmpty()
          AffectedPackage(
            name = details["name"] as String?,
            range = entry["vulnerable_version_range"] as String?,
            patched = (entry["first_patched_version"] ?: entry["patched_versions"]) as String?,
          ).takeUnless { (details["ecosystem"] as String?)?.lowercase() in OTHER_ECOSYSTEMS }
        },
      reviewed = fields["type"] == "reviewed",
    ).takeIf { fields["withdrawn_at"] == null }
  }

  private companion object {
    const val LIBRARIES_PER_CALL = 100
    const val NOT_LOGGED_IN = 4

    // Named, rather than keeping only maven's, because maintainers also leave this empty or type a name of their own
    val OTHER_ECOSYSTEMS =
      setOf(
        "actions", "c++", "composer", "erlang", "go", "npm", "nuget", "pecl", "pip", "pub", "rubygems", "rust", "swift",
      )
  }
}
