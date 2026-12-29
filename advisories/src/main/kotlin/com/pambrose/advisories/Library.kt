package com.pambrose.advisories

/** A library's Maven coordinates. */
internal data class Library(
  val group: String,
  val name: String,
  val version: String,
) {
  /** The coordinates without the version, `group:name`. */
  val id: String get() = "$group:$name"

  override fun toString() = "$id:$version"

  companion object {
    fun parse(text: String): Library {
      val parts = text.split(":")
      require(parts.size == 3 && parts.none { it.isBlank() }) { "\"$text\" is not group:name:version" }
      return Library(parts[0], parts[1], parts[2])
    }
  }
}
