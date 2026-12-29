package com.pambrose.advisories

/** A library's Maven coordinates. */
internal data class Library(
  val group: String,
  val name: String,
  val version: String,
) {
  /** The coordinates without the version, `group:name`. */
  val id: String get() = "$group:$name"

  /**
   * The multiplatform library that this is the JVM module of, if its name says so. Advisories usually name that one,
   * and a build can ship the JVM module alone.
   */
  val multiplatform: Library? get() = if (name.endsWith("-jvm")) copy(name = name.removeSuffix("-jvm")) else null

  override fun toString() = "$id:$version"

  companion object {
    fun parse(text: String): Library {
      val parts = text.split(":")
      require(parts.size == 3 && parts.none { it.isBlank() }) { "\"$text\" is not group:name:version" }
      return Library(parts[0], parts[1], parts[2])
    }
  }
}
