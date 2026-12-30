package com.pambrose.advisories

/**
 * The answer to a question about text a maintainer typed by hand. What can't be read is never taken for a no, because
 * the library would then pass without having been checked.
 *
 * They are in order, so the highest of several answers whether any is a yes, and the lowest whether all are.
 */
internal enum class Answer { NO, UNREADABLE, YES }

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
    including.isEmpty() -> answers.keys.max()
    Answer.UNREADABLE in answers || including.any { it.hasUpperLimit } -> Answer.YES
    isFixed(mine, patched) { fix -> including.all { it.startsBefore(fix) } } -> Answer.NO
    else -> Answer.YES
  }
}

/**
 * Whether [entry] gives only a version for its range, and another of [entries], an advisory's entries for one library,
 * is about [version] or later releases. How far back such a range goes is a guess, but not over those releases.
 */
internal fun isLeftToAnother(
  version: String,
  entry: AffectedPackage,
  entries: List<AffectedPackage>,
): Boolean {
  val mine = Version.parse(version) ?: return false
  val named = Version.parseWhole(entry.range.orEmpty().trim()) ?: return false
  return (entries - entry).flatMap { listOfNotNull(it.range, it.patched) }
    .flatMap { Version.mentionedIn(it) }
    .any { (it.compare(named) ?: 0) < 0 && (mine.compare(it) ?: 1) <= 0 }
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
  val ours = library.identities.flatMap { listOf(it.id, it.name, it.group) }
  return packageName.orEmpty().split(",").map { it.trim() }.maxOf { name ->
    when {
      ours.any { it.equals(name, ignoreCase = true) } -> Answer.YES
      name.equals(repository?.substringAfter('/'), ignoreCase = true) -> Answer.UNREADABLE
      isNearly(name, library) -> Answer.UNREADABLE
      OTHER_LIBRARY.matches(name) -> Answer.NO
      else -> Answer.UNREADABLE
    }
  }
}

// Whether this is the library's name but for a -jvm, or for the end of either group. Jetty has published
// org.eclipse.jetty.server:jetty-server for org.eclipse.jetty:jetty-server.
private fun isNearly(
  text: String,
  library: Library,
): Boolean {
  val name = text.substringAfter(':').removeSuffix("-jvm")
  val group = text.substringBefore(':', missingDelimiterValue = library.group)
  return name.equals(library.name.removeSuffix("-jvm"), ignoreCase = true) &&
    (group.isWithin(library.group) || library.group.isWithin(group))
}

private fun String.isWithin(group: String) = "$this.".startsWith("$group.", ignoreCase = true)

// Coordinates, or a hyphenated name such as netty-codec. A word like Netty may mean the whole project
private val OTHER_LIBRARY = Regex("""[\w.-]+:[\w.-]+|\w+(-\w+)+""")

private class Bound(
  val comparison: String,
  val version: Version,
) {
  fun admits(candidate: Version): Answer {
    val order = candidate.compare(version) ?: return Answer.UNREADABLE
    val admitted =
      when (comparison) {
        "<" -> order < 0
        "<=" -> order <= 0
        ">" -> order > 0
        ">=" -> order >= 0
        else -> order == 0
      }
    return if (admitted) Answer.YES else Answer.NO
  }
}

private class Bounds(private val bounds: List<Bound>) {
  val hasUpperLimit = bounds.any { !it.comparison.startsWith(">") }

  fun startsBefore(fix: Version) =
    bounds.filter { it.comparison.startsWith(">") }.all { (fix.compare(it.version) ?: -1) > 0 }

  fun includes(version: Version): Answer = bounds.minOfOrNull { it.admits(version) } ?: Answer.YES
}

// A version with no sign isn't one, because maintainers write 3.0.0 for every release up to the fix
private val BOUND = Regex("""(<=|>=|<|>|=)\s*(\S+)""")
private val INTERVAL = Regex("""([\[(])\s*([^\s,\[\]()]*)\s*,\s*([^\s,\[\]()]*)\s*([])])""")
private val INTERVALS = Regex("""$INTERVAL(\s*[,U]\s*$INTERVAL)*""")

// The alternatives in a range such as ">= 4.2.0, < 4.2.22" or "[1.0,1.5],[2.0,2.3]", or null when it can't be read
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

// Whether every fixed version can be read, this version is at or above them all, and one of them counts
private fun isFixed(
  version: Version,
  patched: String?,
  counts: (Version) -> Boolean,
): Boolean {
  val fixed = words(patched).map { Version.parseWhole(it) ?: return false }
  return fixed.all { (version.compare(it) ?: -1) >= 0 } && fixed.any(counts)
}

// Whether the fix is at or after every version that the range, which can't be read, mentions
private fun isPast(
  fix: Version,
  range: String,
): Boolean = Version.mentionedIn(range).all { (fix.compare(it) ?: -1) >= 0 }

// The words of a list of fixed versions such as ">= 4.2.22, 4.1.142" or "{4.5.30,5.1.5}"
private fun words(patched: String?): List<String> =
  patched.orEmpty().split(Regex("""[\s,;{}\[\]()<>=]+""")).filter { it.isNotEmpty() && it != "and" }
