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
      val order = if (mine == theirs) 0 else compareParts(mine, theirs)
      if (order != 0) return order
    }
    // rc comes before rc.1, but an added word could mean anything
    val extra = qualifier.drop(others.size) + others.drop(qualifier.size)
    return if (extra.all { it.toBigIntegerOrNull() != null }) qualifier.size.compareTo(others.size) else null
  }

  // Two numbers, or two stages of release. Any other word has no place in the order
  private fun compareParts(
    mine: String,
    theirs: String,
  ): Int? =
    compareKnown(mine.toBigIntegerOrNull(), theirs.toBigIntegerOrNull()) ?: compareKnown(STAGES[mine], STAGES[theirs])

  private fun <T : Comparable<T>> compareKnown(
    mine: T?,
    theirs: T?,
  ): Int? = if (mine == null || theirs == null) null else mine.compareTo(theirs)

  companion object {
    private val NUMBERS = Regex("""\d+(\.\d+)*""")
    private val PARTS = Regex("""\d+|[a-z]+""")
    private val STAGES = mapOf("alpha" to 1, "beta" to 2, "m" to 3, "milestone" to 3, "rc" to 4, "cr" to 4)
    private val STAGE = STAGES.keys.joinToString("|")
    private val PRE_RELEASES = STAGES.keys + setOf("pre", "preview", "ea", "eap", "dev", "snapshot")
    private const val BUILD_DATE = """v\d{6,}"""

    // Release markers, the platform a library is built for, and build dates
    private const val PLAIN = """final|ga|release|android|jre\d*|jdk\d*(?:on)?|$BUILD_DATE"""
    private val NO_DIFFERENCE = Regex("""(?<![a-z])(?:$PLAIN)(?![a-z\d])""")

    // The other qualifiers that Maven libraries' advisories use, which have no place in the order
    private val UNORDERED = setOf("a", "b", "ee", "fp", "ga", "incubating", "r", "sp", "sr", "u")

    // A whole version: numbers, and only qualifiers known here, or a commit as in 1229.v3039470161a_d. With any other
    // word it could be a range, such as 4.2-and-later or 4.2-to-5.1, or a wildcard, such as 4.x.
    private val WHOLE =
      Regex(
        """\d+(\.\d+)*([.-]?((${(PRE_RELEASES + UNORDERED).joinToString("|")})([.-]?\d+)?|$PLAIN)|\.v[\da-f_]+)*""",
        RegexOption.IGNORE_CASE,
      )

    // A version anywhere in a text, with its wildcard or its stage
    private val MENTION =
      Regex("""(\d+(?:\.\d+)*)(\.[x*+])?([.-]?(?:$STAGE)\d*(?![a-z\d]))?""", RegexOption.IGNORE_CASE)
    private val MENTIONED_DATE = Regex("""\.$BUILD_DATE""")

    /** The version a library has, or null when it doesn't start with a number, so there is nothing to compare. */
    fun parse(text: String): Version? {
      val numbers = NUMBERS.matchAt(text, 0)?.value ?: return null
      val qualifier = text.substring(numbers.length).lowercase().replace(NO_DIFFERENCE, "")
      return Version(numbers.split(".").map { it.toBigInteger() }, PARTS.findAll(qualifier).map { it.value }.toList())
    }

    /** The version an advisory names, or null when [text] is anything but one whole version. */
    fun parseWhole(text: String): Version? = if (WHOLE.matches(text)) parse(text) else null

    /** The last version that each number in [text] could mean, whatever is written around it. 4.x is all of 4. */
    fun mentionedIn(text: String): Sequence<Version> =
      MENTION.findAll(text.replace(MENTIONED_DATE, "")).map { mention ->
        val (numbers, wildcard, stage) = mention.destructured
        checkNotNull(parse(if (wildcard.isEmpty()) numbers + stage else "$numbers.${Int.MAX_VALUE}"))
      }
  }
}
