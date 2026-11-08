package eu.kanade.tachiyomi.extension.all.komga

import eu.kanade.tachiyomi.source.model.Filter

// Filters with the same key are OR-ed
internal interface ConditionFilter {
    val key: String
    val appliesToBooks: Boolean get() = true
    fun alternatives(separator: String): List<ConditionDto>
}

internal class TypeSelect :
    Filter.Select<String>(
        "Search for",
        arrayOf(
            Komga.TYPE_SERIES,
            Komga.TYPE_READLISTS,
            Komga.TYPE_BOOKS,
        ),
    )

internal class SeriesSort(selection: Selection? = null) :
    Filter.Sort(
        "Sort",
        arrayOf(
            "Relevance",
            "Alphabetically",
            "Date added",
            "Date updated",
            "Date read",
            "Release date",
            "Books count",
            "Folder name",
            "Random",
        ),
        selection ?: Selection(0, true),
    )

internal abstract class ReadStatusFilter(name: String, private val statuses: List<String>) :
    Filter.TriState(name, 0),
    ConditionFilter {
    override val key = "readStatus"
    override fun alternatives(separator: String) = when (state) {
        0 -> emptyList()
        1 -> statuses.map { ConditionDto(readStatus = OperatorDto("is", it)) }
        2 -> statuses.map { ConditionDto(readStatus = OperatorDto("isNot", it)) }
        else -> error("Unreachable.")
    }
}

internal class UnreadFilter : ReadStatusFilter("Unread", listOf("UNREAD", "IN_PROGRESS"))

internal class InProgressFilter : ReadStatusFilter("In Progress", listOf("IN_PROGRESS"))

internal class ReadFilter : ReadStatusFilter("Read", listOf("READ"))

internal class LibraryFilter(
    libraries: List<LibraryDto>,
    defaultLibraries: Set<String>,
) : MultiSelectFilter(
    "Libraries",
    libraries.map {
        MultiSelectOption(it.name, it.id).apply {
            state = if (defaultLibraries.contains(it.id)) 1 else 0
        }
    },
    toCondition = { ConditionDto(libraryId = OperatorDto("is", it)) },
)

internal class MultiSelectOption(name: String, val id: String = name) : Filter.TriState(name, 0)

internal open class MultiSelectFilter(
    name: String,
    options: List<MultiSelectOption>,
    override val appliesToBooks: Boolean = true,
    private val toCondition: (String) -> ConditionDto,
) : Filter.Group<MultiSelectOption>(name, options),
    ConditionFilter {
    override val key = name
    val selectedIds get() = state.filter { it.state == 1 }.map { it.id }
    override fun alternatives(separator: String) = state.filter { it.state != 0 }.map {
        when (it.state) {
            1 -> toCondition(it.id)
            2 -> toCondition(it.id).negate()
            else -> error("Unreachable.")
        }
    }
}

internal class AuthorFilter(val author: AuthorDto) : Filter.TriState(author.name, 0)

internal class AuthorGroup(
    role: String,
    authors: List<AuthorFilter>,
) : Filter.Group<AuthorFilter>(role.replaceFirstChar { it.titlecase() }, authors),
    ConditionFilter {
    override val key = "author"
    override fun alternatives(separator: String) = state.filter { it.state != 0 }.map {
        when (it.state) {
            1 -> ConditionDto(author = OperatorDto("is", AuthorMatchDto(it.author.name, it.author.role)))
            2 -> ConditionDto(author = OperatorDto("isNot", AuthorMatchDto(it.author.name, it.author.role)))
            else -> error("Unreachable.")
        }
    }
}

internal class CollectionSelect(
    val collections: List<CollectionFilterEntry>,
) : Filter.Select<String>("Collection", collections.map { it.name }.toTypedArray())

internal data class CollectionFilterEntry(val name: String, val id: String? = null, val ordered: Boolean = false)

internal class TagSepFilter(name: String) : Filter.Text(name)

internal class TextFilter(
    name: String,
    override val key: String = name,
    private val toCondition: (String) -> ConditionDto,
) : Filter.Text(name),
    ConditionFilter {
    override fun alternatives(separator: String) = state.split(separator)
        .filter(String::isNotBlank)
        .map {
            it.trim().let { term ->
                if (term.startsWith('-')) {
                    toCondition(term.removePrefix("-")).negate()
                } else {
                    toCondition(term)
                }
            }
        }
}

internal enum class QueryMode { AND, OR }
internal class QueryModeFilter : Filter.Select<QueryMode>("Query Mode", QueryMode.entries.toTypedArray(), 1)
