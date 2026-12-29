package com.pambrose.advisories

import java.math.BigInteger

/**
 * A version's leading numbers, and what its qualifier says about its place in the order.
 *
 * 4.2 equals 4.2.0. A pre-release comes before its release. Qualifiers such as `Final` and `jre` don't count, and
 * between two versions that differ only in any other qualifier there is no telling.
 */
internal class Version private constructor(
  private val numbers: List<BigInteger>,
  private val qualifier: List<String>,
) {
  private val isPreRelease = qualifier.any { it in PRE_RELEASES }

  /** Negative, zero or positive as this is before, equal to or after [other], and null when there's no telling. */
  fun compare(other: Version): Int? {
    for (i in 0 until maxOf(numbers.size, other.numbers.size)) {
      val order = numbers.getOrElse(i) { BigInteger.ZERO }.compareTo(other.numbers.getOrElse(i) { BigInteger.ZERO })
      if (order != 0) return order
    }
    return when {
      qualifier == other.qualifier -> 0
      isPreRelease && other.isPreRelease -> compareQualifiers(other.qualifier)
      isPreRelease -> -1
      other.isPreRelease -> 1
      else -> null
    }
  }

  private fun compareQualifiers(others: List<String>): Int? {
    qualifier.zip(others).forEach { (mine, theirs) ->
      val order = if (mine == theirs) 0 else compareValuesOrNull(place(mine), place(theirs))
      if (order != 0) return order
    }
    // rc comes before rc.1, but an added word could mean anything
    val extra = if (qualifier.size > others.size) qualifier.drop(others.size) else others.drop(qualifier.size)
    return if (extra.all { it.toBigIntegerOrNull() != null }) qualifier.size.compareTo(others.size) else null
  }

  // A number, or a stage of release with its rank. Any other word has no place in the order
  private fun place(part: String): Pair<Boolean, BigInteger>? =
    part.toBigIntegerOrNull()?.let { true to it } ?: STAGES[part]?.let { false to it.toBigInteger() }

  private fun compareValuesOrNull(
    mine: Pair<Boolean, BigInteger>?,
    theirs: Pair<Boolean, BigInteger>?,
  ): Int? =
    if (mine == null || theirs == null || mine.first != theirs.first) null else mine.second.compareTo(theirs.second)

  companion object {
    private val NUMBERS = Regex("""\d+(\.\d+)*""")
    private val PARTS = Regex("""\d+|[a-z]+""")
    private val STAGES = mapOf("alpha" to 1, "beta" to 2, "m" to 3, "milestone" to 3, "rc" to 4, "cr" to 4)
    private val PRE_RELEASES = STAGES.keys + setOf("pre", "preview", "ea", "eap", "dev", "snapshot")

    // Release markers, the platform a library is built for, and build dates
    private val NO_DIFFERENCE = Regex("""(?<![a-z])(final|ga|release|android|jre\d*|jdk\d*(on)?|v\d{6,})(?![a-z\d])""")

    // A whole version: numbers and perhaps a qualifier, which only a stage such as alpha1 can follow without a separator.
    // Not a range (1.0-2.0, 1.0-to-2.0) or a wildcard (4.x).
    private val WHOLE =
      Regex(
        """\d+(\.\d+)*((alpha|beta|milestone|m|rc|cr)\d*|[.-](?!x\b)[a-z]\w*([.-](?!x\b)\w+)*)?""",
        RegexOption.IGNORE_CASE,
      )
    private val RANGE =
      Regex("""-\d+\.\d|(?<![a-z])(to|thru|through|until)(?![a-z])""", RegexOption.IGNORE_CASE)

    /** The version a library has, or null when it doesn't start with a number, so there is nothing to compare. */
    fun parse(text: String): Version? {
      val numbers = NUMBERS.matchAt(text, 0)?.value ?: return null
      val qualifier = text.substring(numbers.length).lowercase().replace(NO_DIFFERENCE, "")
      return Version(numbers.split(".").map { it.toBigInteger() }, PARTS.findAll(qualifier).map { it.value }.toList())
    }

    /** The version an advisory names, or null when [text] is anything but one whole version. */
    fun parseWhole(text: String): Version? =
      if (WHOLE.matches(text) && !RANGE.containsMatchIn(text)) parse(text) else null
  }
}
