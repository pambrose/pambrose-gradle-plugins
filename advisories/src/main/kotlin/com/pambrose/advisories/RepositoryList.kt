package com.pambrose.advisories

/** The GitHub repositories that publish each library's advisories, by `group` or `group:name`. */
internal class RepositoryList(private val entries: Map<String, List<String>>) {
  /** Null when [library] isn't listed, and empty when its project has no repository that could publish any. */
  fun repositoriesFor(library: Library): List<String>? =
    library.identities.firstNotNullOfOrNull { entries[it.id] } ?: entries[library.group]

  /** This list with [more] added, whose entries win. */
  operator fun plus(more: Map<String, List<String>>) = RepositoryList(entries + more)

  companion object {
    private val ENTRY = Regex("""([\w.-]+(?::[\w.-]+)?) =((?: [\w.-]+/[\w.-]+,)* [\w.-]+/[\w.-]+)?""")

    fun parse(text: String): RepositoryList {
      val entries = mutableMapOf<String, List<String>>()
      val lines = text.lines().withIndex().filterNot { (_, line) -> line.isBlank() || line.startsWith("#") }
      lines.forEach { (index, line) ->
        val (library, repositories) =
          requireNotNull(ENTRY.matchEntire(line.trimEnd())) { "Can't read line ${index + 1}: $line" }.destructured
        require(library !in entries) { "The entry for $library on line ${index + 1} repeats an earlier one" }
        entries[library] = repositories.split(",").map { it.trim() }.filter { it.isNotEmpty() }
      }
      return RepositoryList(entries)
    }

    /** The list this plugin ships with. */
    fun bundled(): RepositoryList =
      parse(checkNotNull(RepositoryList::class.java.getResource("repositories.txt")).readText())
  }
}
