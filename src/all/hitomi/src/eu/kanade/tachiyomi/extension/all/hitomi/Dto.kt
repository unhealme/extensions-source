package eu.kanade.tachiyomi.extension.all.hitomi

import keiyoushi.source.model.SManga
import keiyoushi.source.model.UpdateStrategy
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.HttpUrl

interface HasTagForm {
    val tagged: String
}

@Serializable
class Gallery(
    val id: JsonPrimitive,
    val galleryurl: String,
    val title: String,
    @SerialName("japanese_title")
    val japaneseTitle: String?,
    val date: String,
    val type: String?,
    val language: String?,
    val tags: List<Tag>?,
    val artists: List<Artist>?,
    val groups: List<Group>?,
    val characters: List<Character>?,
    val parodys: List<Parody>?,
    val files: List<ImageFile>,
    val related: List<Int> = emptyList(),
)

@Serializable
class ImageFile(
    val hash: String,
    private val hasavif: Int?,
    private val name: String,
) {
    val ext
        get() = if ((isGif && !hasNewDecoder) || hasavif != 1) {
            "webp"
        } else {
            "avif"
        }
    val isGif get() = name.endsWith(".gif") || name.endsWith(".webp")
}

@Serializable
class Tag(
    private val female: JsonPrimitive?,
    private val male: JsonPrimitive?,
    private val tag: String,
) : HasTagForm {
    override val tagged
        get() = (
            if (female?.content == "1") {
                "Female:"
            } else if (male?.content == "1") {
                "Male:"
            } else {
                "Tag:"
            }
            ) + tag.toCamelCase()
}

@Serializable
class Artist(
    private val artist: String,
) : HasTagForm {
    val formatted get() = artist.toCamelCase()
    override val tagged get() = "Artist:$formatted"
}

@Serializable
class Group(
    private val group: String,
) : HasTagForm {
    val formatted get() = group.toCamelCase()
    override val tagged get() = "Group:$formatted"
}

@Serializable
class Character(
    private val character: String,
) : HasTagForm {
    override val tagged get() = "Character:${character.toCamelCase()}"
}

@Serializable
class Parody(
    private val parody: String,
) : HasTagForm {
    override val tagged get() = "Series:${parody.toCamelCase()}"
}

internal fun Gallery.toSManga() = SManga(galleryurl, title).apply {
    author = groups?.joinToString { it.formatted }
    artist = artists?.joinToString { it.formatted }
    genre = buildList {
        artists?.tagAll()?.forEach { add(it) }
        groups?.tagAll()?.forEach { add(it) }
        type?.let { add("Type:" + galleryType.getOrElse(it) { it }) }
        language?.let { add("Language:" + it.replaceFirstChar { ch -> ch.uppercase() }) }
        parodys?.tagAll()?.forEach { add(it) }
        characters?.tagAll()?.forEach { add(it) }
        tags?.tagAll()?.sorted()?.forEach { add(it) }
    }.joinToString()
    thumbnailUrl = files.firstOrNull()?.let {
        HttpUrl.Builder().apply {
            scheme("https")
            host(IMAGE_LOOPBACK_HOST)
            addQueryParameter(IMAGE_THUMBNAIL, "true")
            addQueryParameter(IMAGE_EXT, it.ext)
            fragment(it.hash)
        }.toString()
    }
    description = buildString {
        append("Gallery ID: ${id.content}")
        if (!japaneseTitle.isNullOrBlank()) append("\nJapanese Title: $japaneseTitle")
    }
    status = SManga.Status.COMPLETED
    updateStrategy = UpdateStrategy.ONLY_FETCH_ONCE
    memo = buildJsonObject {
        put("gallery_id", id)
        put("date", date)
        putJsonArray("files") {
            files.forEach {
                addJsonObject {
                    put("hash", it.hash)
                    put("ext", it.ext)
                }
            }
        }
    }
}

fun List<HasTagForm>.tagAll(): List<String> = this.map { it.tagged }

private fun String.toCamelCase(): String = buildString(length) {
    var capitalize = true
    for (char in this@toCamelCase) {
        append(
            if (capitalize) {
                char.uppercase()
            } else {
                char.lowercase()
            },
        )
        capitalize = char.isWhitespace() or (char in ":.+-!/\\")
    }
}
