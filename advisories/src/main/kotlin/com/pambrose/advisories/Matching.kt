package com.pambrose.advisories

import kotlin.text.RegexOption.IGNORE_CASE

/**
 * The answer to a question about text a maintainer typed by hand. What can't be read is never taken for a no, because
 * the library would then pass without having been checked.
 */
internal enum class Answer { YES, NO, UNREADABLE }

/**
 * Whether an advisory that gives [range] and the fixed versions [patched] affects [version].
 *
 * A range with an upper limit is taken at its word. When it has none, or can't be read, a version at or above all the
 * fixed ones isn't affected, as long as one of them belongs to that range and not to an earlier release line.
 */
internal fun affects(
  version: String,
  range: String?,
  patched: String?,
): Answer {
  val mine = Version.parse(version) ?: return Answer.UNREADABLE
  val text = range.orEmpty().trim()
  val alternatives =
    readRange(text)
      ?: return if (isFixed(mine, patched) { isPast(it, text) }) Answer.NO else Answer.UNREADABLE

  val answers = alternatives.groupBy { it.includes(mine) }
  val including = answers[Answer.YES].orEmpty()
  return when {
    including.isEmpty() -> if (Answer.UNREADABLE in answers) Answer.UNREADABLE else Answer.NO
    Answer.UNREADABLE in answers || including.any { it.hasUpperLimit } -> Answer.YES
    isFixed(mine, patched) { fix -> including.all { it.startsBefore(fix) } } -> Answer.NO
    else -> Answer.YES
  }
}

/** The lowest version in [patched] above [version], as it is written there. */
internal fun fixedVersion(
  version: String,
  patched: String?,
): String? {
  val mine = Version.parse(version)
  val words = words(patched)
  val allRead = words.all { Version.parseWhole(it) != null }
  return words
    .filter { allRead || '.' in it }
    .mapNotNull { word -> Version.parseWhole(word)?.let { word to it } }
    .filter { (_, fixed) -> mine == null || (fixed.compare(mine) ?: 1) > 0 }
    .minWithOrNull { (_, a), (_, b) -> a.compare(b) ?: 0 }
    ?.first
}

/** Whether [packageName], as an advisory published in [repository] gives it, is [library]. */
internal fun names(
  packageName: String?,
  library: Library,
  repository: String? = null,
): Answer {
  val ours = listOfNotNull(library, library.multiplatform).flatMap { listOf(it.id, it.name, it.group) }
  val answers =
    packageName.orEmpty().split(",").map { it.trim() }.map { name ->
      when {
        ours.any { it.equals(name, ignoreCase = true) } -> Answer.YES
        name.equals(repository?.substringAfter('/'), ignoreCase = true) -> Answer.UNREADABLE
        OTHER_LIBRARY.matches(name) -> Answer.NO
        else -> Answer.UNREADABLE
      }
    }
  return listOf(Answer.YES, Answer.UNREADABLE).firstOrNull { it in answers } ?: Answer.NO
}

// Coordinates, or a hyphenated name such as netty-codec. A word like Netty may mean the whole project
private val OTHER_LIBRARY = Regex("""[\w.-]+:[\w.-]+|\w+(-\w+)+""")

private class Bound(
  val comparison: String,
  val version: Version,
) {
  fun admits(candidate: Version): Boolean? {
    val order = candidate.compare(version) ?: return null
    return when (comparison) {
      "<" -> order < 0
      "<=" -> order <= 0
      ">" -> order > 0
      ">=" -> order >= 0
      else -> order == 0
    }
  }
}

private class Bounds(private val bounds: List<Bound>) {
  val hasUpperLimit = bounds.any { !it.comparison.startsWith(">") }

  fun startsBefore(fix: Version) =
    bounds.filter { it.comparison.startsWith(">") }.all { (fix.compare(it.version) ?: -1) > 0 }

  fun includes(version: Version): Answer {
    val answers = bounds.map { it.admits(version) }
    return when {
      false in answers -> Answer.NO
      null in answers -> Answer.UNREADABLE
      else -> Answer.YES
    }
  }
}

private val MENTION =
  Regex("""(\d+(?:\.\d+)*)(\.[xX*+])?([.-]?(?:alpha|beta|milestone|m|rc|cr)\d*(?![A-Za-z\d]))?""", IGNORE_CASE)
private val BUILD_DATE = Regex("""\.v\d{6,}""")
private val BOUND = Regex("""(<=|>=|<|>|=)?\s*(\S+)""")
private val INTERVAL = Regex("""([\[(])\s*([^\s,\[\]()]*)\s*,\s*([^\s,\[\]()]*)\s*([])])""")
private val INTERVALS = Regex("""$INTERVAL(\s*[,U]\s*$INTERVAL)*""")

/** The alternatives in a range such as `>= 4.2.0, < 4.2.22` or `[1.0,1.5],[2.0,2.3]`, or null when it can't be read. */
private fun readRange(text: String): List<Bounds>? =
  if (INTERVALS.matches(text))
    INTERVAL.findAll(text).toList().map { readInterval(it) ?: return null }
  else
    readBounds(text)?.let { listOf(it) }

private fun readInterval(match: MatchResult): Bounds? {
  val (open, lower, upper, close) = match.destructured
  val limits = listOf((if (open == "[") ">=" else ">") to lower, (if (close == "]") "<=" else "<") to upper)
  return Bounds(
    limits
      .filter { (_, version) -> version.isNotEmpty() }
      .map { (comparison, version) -> Bound(comparison, Version.parseWhole(version) ?: return null) },
  )
}

// Two upper bounds ("<= 4.2.12, <= 4.1.132") mean one per release line, which only a reader can tell apart, so nothing
// but one bound, or a lower and an upper one, is read
private fun readBounds(text: String): Bounds? {
  val bounds =
    text.replace("≥", ">=").replace("≤", "<=").split(",", " and ").map { part ->
      val (comparison, version) = BOUND.matchEntire(part.trim())?.destructured ?: return null
      Bound(comparison, Version.parseWhole(version) ?: return null)
    }
  val directions = bounds.map { it.comparison.take(1) }.sorted()
  return if (bounds.size == 1 || directions == listOf("<", ">")) Bounds(bounds) else null
}

/** Whether every fixed version can be read, [version] is at or above them all, and one of them [counts]. */
private fun isFixed(
  version: Version,
  patched: String?,
  counts: (Version) -> Boolean,
): Boolean {
  val fixed = words(patched).map { Version.parseWhole(it) ?: return false }
  return fixed.all { (version.compare(it) ?: -1) >= 0 } && fixed.any(counts)
}

/** Whether [fix] is at or after every version that [range], which can't be read, mentions. 4.x is all of 4. */
private fun isPast(
  fix: Version,
  range: String,
): Boolean =
  MENTION.findAll(range.replace(BUILD_DATE, "")).all { mention ->
    val (numbers, wildcard, preRelease) = mention.destructured
    val last = Version.parse(if (wildcard.isEmpty()) numbers + preRelease else "$numbers.${Int.MAX_VALUE}")
    last != null && (fix.compare(last) ?: -1) >= 0
  }

/** The words of a list of fixed versions such as `>= 4.2.22, 4.1.142` or `{4.5.30,5.1.5}`. */
private fun words(patched: String?): List<String> =
  patched.orEmpty().split(Regex("""[\s,;{}\[\]()<>=]+""")).filter { it.isNotEmpty() && it != "and" }
