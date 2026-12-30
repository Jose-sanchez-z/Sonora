package com.sonora.player.domain

data class ClassifyTag(
    val name: String,
    val hidden: Boolean = false,
    val uses: Int = 0,
)

val DEFAULT_CLASSIFY_TAGS: List<String> =
    listOf(
        "Vallenato",
        "Reguetón",
        "Salsa",
        "Merengue",
        "Bachata",
        "Cumbia",
        "Champeta",
        "Popular",
        "Ranchera",
        "Llanera",
        "Pop",
        "Rock",
        "Balada",
        "Rap / Hip hop",
        "Trap",
        "Dancehall",
        "Electrónica",
        "Cristiana",
        "Clásica",
    )

fun defaultClassifyTags(): List<ClassifyTag> = DEFAULT_CLASSIFY_TAGS.map(::ClassifyTag)

fun cleanTagName(raw: String): String = raw.trim().replace(Regex("\\s+"), " ")

fun sameClassifyName(a: String, b: String): Boolean = normalizeSearch(a) == normalizeSearch(b)

fun addClassifyTag(tags: List<ClassifyTag>, rawName: String): List<ClassifyTag>? {
    val name = cleanTagName(rawName)
    if (name.isEmpty() || tags.any { sameClassifyName(it.name, name) }) return null
    return tags + ClassifyTag(name)
}

fun renameClassifyTag(
    tags: List<ClassifyTag>,
    oldName: String,
    rawNewName: String,
): List<ClassifyTag>? {
    val index = tags.indexOfFirst { sameClassifyName(it.name, oldName) }
    if (index < 0) return null
    val name = cleanTagName(rawNewName)
    if (name.isEmpty()) return null
    if (tags.indices.any { it != index && sameClassifyName(tags[it].name, name) }) return null
    return tags.toMutableList().apply { this[index] = this[index].copy(name = name) }
}

fun toggleClassifyTagHidden(tags: List<ClassifyTag>, name: String): List<ClassifyTag> {
    val index = tags.indexOfFirst { sameClassifyName(it.name, name) }
    if (index < 0) return tags
    return tags.toMutableList().apply {
        this[index] = this[index].copy(hidden = !this[index].hidden)
    }
}

fun markClassifyTagsUsed(tags: List<ClassifyTag>, names: Collection<String>): List<ClassifyTag> {
    val used = names.map(::normalizeSearch).filter(String::isNotEmpty).toSet()
    if (used.isEmpty()) return tags
    return tags.map { tag ->
        if (normalizeSearch(tag.name) in used) tag.copy(uses = tag.uses + 1) else tag
    }
}

fun visibleClassifyTags(tags: List<ClassifyTag>): List<ClassifyTag> =
    tags.filterNot { it.hidden }.sortedByDescending { it.uses }

fun orderedClassifyTags(tags: List<ClassifyTag>): List<ClassifyTag> =
    tags.sortedWith(compareBy<ClassifyTag> { it.hidden }.thenByDescending { it.uses })
