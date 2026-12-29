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

  private fun compareQualifiers(others: List<String>): Int {
    qualifier.zip(others).forEach { (mine, theirs) ->
      val (a, b) = mine.toBigIntegerOrNull() to theirs.toBigIntegerOrNull()
      val order = if (a != null && b != null) a.compareTo(b) else mine.compareTo(theirs)
      if (order != 0) return order
    }
    return qualifier.size.compareTo(others.size)
  }

  companion object {
    private val NUMBERS = Regex("""\d+(\.\d+)*""")
    private val PARTS = Regex("""\d+|[a-z]+""")
    private val PRE_RELEASES =
      setOf("alpha", "beta", "m", "milestone", "rc", "cr", "pre", "preview", "ea", "eap", "dev", "snapshot")

    // Release markers, the platform a library is built for, and build dates
    private val NO_DIFFERENCE = Regex("""(?<![a-z])(final|ga|release|android|jre\d*|jdk\d*(on)?|v\d{6,})(?![a-z\d])""")

    // A whole version: numbers and perhaps a qualifier, but not a range (1.0-2.0) or a wildcard (4.x)
    private val WHOLE = Regex("""\d+(\.\d+)*([.-](?![xX]\b)[A-Za-z]\w*([.-](?![xX]\b)\w+)*)?""")
    private val RANGE = Regex("""-\d+\.\d""")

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
