package com.pambrose.advisories

import com.pambrose.advisories.Answer.NO
import com.pambrose.advisories.Answer.UNREADABLE
import com.pambrose.advisories.Answer.YES
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

// The ranges and names are ones maintainers have published
class MatchingTest : StringSpec() {
  init {
    "reads one or two bounds" {
      check("2.21.7", ">= 2.19.0, <= 2.21.7", YES)
      check("2.21.8", ">= 2.19.0, <= 2.21.7", NO)
      check("2.18.9", ">= 2.19.0, <= 2.21.7", NO)
      check("1.330", "< 1.331", YES)
      check("1.331", "< 1.331", NO)
      check("4.2.16.Final", "<=4.1.136.Final", NO)
      check("5.2.0", "5.2.0", YES)
      check("5.2.1", "5.2.0", NO)
      check("4.2", "= 4.2.0", YES)
      check("2.0", "> 2.0", NO)
    }

    "reads signs and words" {
      check("4.4.0", "≥ 4.0.0 and ≤ 4.6.1", YES)
      check("4.6.2", "≥ 4.0.0 and ≤ 4.6.1", NO)
    }

    "reads intervals" {
      check("4.5.32", "[4.0.0,4.5.37]", YES)
      check("4.5.32", "[4.0.0,4.5.29],[5.0.0,5.1.4]", NO)
      check("5.0.11", "[4.3.4, 4.5.26] U [5.0.0, 5.0.11]", YES)
      check("5.0.0", "[4.0,5.0)", NO)
      check("4.0", "(4.0,5.0)", NO)
      check("1.0", "(,2.0]", YES)
      check("3.0", "[2.0,)", YES)
    }

    "doesn't guess at anything else" {
      // One limit per release line, which only a reader can tell apart
      check("4.2.1", "<= 4.2.12.Final, <=4.1.132.Final", UNREADABLE)
      check("2.18.0", "2.10.0 - 2.18.7", UNREADABLE)
      check("4.5.32", "[4.0.0,4.5.29] and more", UNREADABLE)
      check("4.5.32", "[4.0.0,latest]", UNREADABLE)
      check("4.5.32", "All", UNREADABLE)
      check("4.5.32", "", UNREADABLE)
      check("4.5.32", null, UNREADABLE)
      check("v1beta4-rev20261018-2.9.2", "< 2.0", UNREADABLE)
    }

    "a version at or above the highest fixed one is fixed" {
      isFixed("4.28.2", "3.25.5, 4.27.5, 4.28.2") shouldBe true
      isFixed("4.5.30", "4.5.30") shouldBe true
      isFixed("4.2.23.Final", ">= 4.2.22.Final") shouldBe true
    }

    "a version below the highest fixed one, or that can't be compared, isn't known to be fixed" {
      isFixed("3.25.9", "3.25.5, 4.27.5, 4.28.2") shouldBe false
      isFixed("1.0", "") shouldBe false
      isFixed("1.0", null) shouldBe false
      isFixed("1.0", "None") shouldBe false
      isFixed("v1beta4-rev20261018-2.9.2", "1.0") shouldBe false
    }

    "a pre-release comes before its release, and other qualifiers don't count" {
      isFixed("1.3.0-beta", "1.3.0") shouldBe false
      isFixed("1.3.0", "1.3.0-beta") shouldBe true
      isFixed("2.0-rc.7", "2.0-rc.8") shouldBe false
      isFixed("2.0-rc.13", "2.0-rc.8") shouldBe true
      isFixed("10.0.0.beta2", "10.0.0") shouldBe false
      isFixed("4.2.22.Final", "4.2.22") shouldBe true
      isFixed("33.8.0-android", "33.8.0-jre") shouldBe true
      check("1.3.0-beta", "< 1.3.0", YES)
      check("2.0-rc.7", ">= 2.0.0-alpha-1, < 2.0-rc.8", YES)
      check("2.0-rc.8", ">= 2.0.0-alpha-1, < 2.0-rc.8", NO)
    }

    "suggests the lowest fixed version above this one" {
      fixedVersion("4.5.32", "{4.5.30,5.1.5}") shouldBe "5.1.5"
      fixedVersion("3.25.1", "4.28.2, 3.25.5, 4.27.5") shouldBe "3.25.5"
      fixedVersion("4.2.16.Final", " 4.2.22.Final") shouldBe "4.2.22.Final"
      fixedVersion("33.7.1-jre", ">= 33.8.0-jre") shouldBe "33.8.0-jre"
      fixedVersion("42.7.15", "") shouldBe null
      fixedVersion("42.7.15", null) shouldBe null
    }

    "suggests the lowest fixed version when this one can't be compared" {
      fixedVersion("v1beta4-rev20261018-2.9.2", "2.0, 1.5") shouldBe "1.5"
    }

    "finds a library by its coordinates, its name or its group" {
      checkName("org.postgresql:postgresql", YES)
      checkName("postgresql", YES)
      checkName("org.postgresql", YES)
      checkName("com.auth0:java-jwt, org.postgresql:postgresql  ", YES)
      checkName("com.auth0:java-jwt (all), org.postgresql:postgresql", YES)
    }

    "knows another library's name" {
      checkName("org.postgresql:other", NO)
      checkName("com.other:postgresql", NO)
      checkName("other", NO)
    }

    "doesn't guess at a name it can't read" {
      checkName(null, UNREADABLE)
      checkName("  ", UNREADABLE)
      checkName("io.modelcontextprotocol:kotlin-sdk-client (and umbrella kotlin-sdk)", UNREADABLE)
      checkName("org.postgresql:other, everything else", UNREADABLE)
    }
  }

  private fun check(
    version: String,
    range: String?,
    expected: Answer,
  ) = withClue("$version in \"$range\"") { inRange(version, range) shouldBe expected }

  private fun checkName(
    name: String?,
    expected: Answer,
  ) = withClue("\"$name\"") { names(name, Library("org.postgresql", "postgresql", "42.7.15")) shouldBe expected }
}
