package com.pambrose.advisories

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

class LibraryTest : StringSpec() {
  init {
    "parses coordinates and writes them back" {
      val library = Library.parse("a.b:c:1.0")

      library shouldBe Library("a.b", "c", "1.0")
      library.id shouldBe "a.b:c"
      library.toString() shouldBe "a.b:c:1.0"
    }

    "rejects anything but three non-empty parts" {
      listOf("a.b:c", "a::1", "a:b:c:d", "", ":b:1", "a:b:").forEach { text ->
        shouldThrow<IllegalArgumentException> { Library.parse(text) }.message shouldContain "\"$text\""
      }
    }
  }
}
