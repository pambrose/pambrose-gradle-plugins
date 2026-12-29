package com.pambrose.advisories

import java.math.BigInteger

/** The answer to a question about text a maintainer typed by hand, which can't always be read. */
internal enum class Answer { YES, NO, UNREADABLE }

/** Whether [version] is in the [range] an advisory gives. */
internal fun inRange(
  version: String,
  range: String?,
): Answer {
  val mine = Version.parse(version)
  val alternatives = readRange(range.orEmpty().trim())
  return when {
    mine == null || alternatives == null -> Answer.UNREADABLE
    alternatives.any { bounds -> bounds.all { it.admits(mine) } } -> Answer.YES
    else -> Answer.NO
  }
}

/** Whether [version] is at or above the highest version [patched] lists. */
internal fun isFixed(
  version: String,
  patched: String?,
): Boolean {
  val mine = Version.parse(version) ?: return false
  val highest = fixedVersions(patched).maxOfOrNull { it.second } ?: return false
  return mine >= highest
}

/** The lowest version in [patched] above [version], as it is written there. */
internal fun fixedVersion(
  version: String,
  patched: String?,
): String? {
  val mine = Version.parse(version)
  return fixedVersions(patched).filter { mine == null || it.second > mine }.minByOrNull { it.second }?.first
}

/** Whether [packageName], as an advisory gives it, is [library]. */
internal fun names(
  packageName: String?,
  library: Library,
): Answer {
  val answers =
    packageName.orEmpty().split(",").map { it.trim() }.map { name ->
      when {
        name == library.id || name == library.name || name == library.group -> Answer.YES
        COORDINATES.matches(name) -> Answer.NO
        else -> Answer.UNREADABLE
      }
    }
  return listOf(Answer.YES, Answer.UNREADABLE).firstOrNull { it in answers } ?: Answer.NO
}

/**
 * A version's leading numbers, padded so that 4.2 equals 4.2.0, and its qualifier if that makes it a pre-release.
 * Other qualifiers, such as `Final` and `jre`, say nothing about its place in the order.
 */
private class Version(
  private val numbers: List<BigInteger>,
  private val preRelease: List<String>?,
) : Comparable<Version> {
  override fun compareTo(other: Version): Int {
    val size = maxOf(numbers.size, other.numbers.size)
    for (i in 0 until size) {
      val order = numbers.getOrElse(i) { BigInteger.ZERO }.compareTo(other.numbers.getOrElse(i) { BigInteger.ZERO })
      if (order != 0) return order
    }
    return when {
      preRelease == null || other.preRelease == null -> compareValues(preRelease == null, other.preRelease == null)
      else -> compareQualifiers(preRelease, other.preRelease)
    }
  }

  private fun compareQualifiers(
    mine: List<String>,
    theirs: List<String>,
  ): Int {
    mine.zip(theirs).forEach { (a, b) ->
      val (x, y) = a.toBigIntegerOrNull() to b.toBigIntegerOrNull()
      val order = if (x != null && y != null) x.compareTo(y) else a.compareTo(b)
      if (order != 0) return order
    }
    return mine.size.compareTo(theirs.size)
  }

  companion object {
    private val NUMBERS = Regex("""\d+(\.\d+)*""")
    private val PRE_RELEASE =
      Regex("""(?<![a-z])(alpha|beta|m|milestone|rc|cr|pre|preview|ea|eap|dev|snapshot)(?![a-z])""")
    private val WORDS = Regex("""\d+|[a-z]+""")

    /** Null when [text] doesn't start with a number, so there is nothing to compare. */
    fun parse(text: String): Version? {
      val numbers = NUMBERS.matchAt(text, 0)?.value ?: return null
      val qualifier = text.substring(numbers.length).lowercase()
      return Version(
        numbers.split(".").map { it.toBigInteger() },
        if (PRE_RELEASE.containsMatchIn(qualifier)) WORDS.findAll(qualifier).map { it.value }.toList() else null,
      )
    }
  }
}

private class Bound(
  val comparison: String,
  private val version: Version,
) {
  fun admits(candidate: Version): Boolean {
    val order = candidate.compareTo(version)
    return when (comparison) {
      "<" -> order < 0
      "<=" -> order <= 0
      ">" -> order > 0
      ">=" -> order >= 0
      else -> order == 0
    }
  }
}

private val COORDINATES = Regex("""[\w.-]+(:[\w.-]+)?""")
private val BOUND = Regex("""(<=|>=|<|>|=)?\s*(\d\S*)""")
private val INTERVAL = Regex("""([\[(])\s*([^\s,\[\]()]*)\s*,\s*([^\s,\[\]()]*)\s*([])])""")
private val INTERVALS = Regex("""$INTERVAL(\s*[,U]\s*$INTERVAL)*""")
private val FIXED = Regex("""\d+(\.\d+)+[\w.-]*""")

/** The bounds of each alternative in a range such as `>= 4.2.0, < 4.2.22` or `[1.0,1.5],[2.0,2.3]`. */
private fun readRange(text: String): List<List<Bound>>? =
  if (INTERVALS.matches(text))
    INTERVAL.findAll(text).toList().map { readInterval(it) ?: return null }
  else
    readBounds(text)?.let { listOf(it) }

private fun readInterval(match: MatchResult): List<Bound>? {
  val (open, lower, upper, close) = match.destructured
  return listOf((if (open == "[") ">=" else ">") to lower, (if (close == "]") "<=" else "<") to upper)
    .filter { (_, version) -> version.isNotEmpty() }
    .map { (comparison, version) -> Bound(comparison, Version.parse(version) ?: return null) }
}

// Two upper bounds ("<= 4.2.12, <= 4.1.132") mean one per release line, which only a reader can tell apart, so nothing
// but one bound, or a lower and an upper one, is read
private fun readBounds(text: String): List<Bound>? {
  val bounds =
    text.replace("≥", ">=").replace("≤", "<=").split(",", " and ").map { part ->
      val (comparison, version) = BOUND.matchEntire(part.trim())?.destructured ?: return null
      Bound(comparison, Version.parse(version) ?: return null)
    }
  val directions = bounds.map { it.comparison.take(1) }.sorted()
  return bounds.takeIf { it.size == 1 || directions == listOf("<", ">") }
}

private fun fixedVersions(patched: String?): List<Pair<String, Version>> =
  FIXED.findAll(patched.orEmpty()).map { it.value }.toList()
    .mapNotNull { text -> Version.parse(text)?.let { text to it } }
