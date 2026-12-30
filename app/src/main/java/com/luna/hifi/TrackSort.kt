package com.luna.hifi

import java.text.Collator
import java.util.Locale

/** Подпись для треков без исполнителя. При сортировке по артисту такие уходят в конец. */
const val UNKNOWN_ARTIST = "Неизвестный исполнитель"

/** То, по чему можно сортировать трек. Отдельный интерфейс, чтобы порядок проверялся тестами без Android. */
interface SortableTrack {
    val title: String
    val artist: String
    val album: String
    val durationMs: Long
    val dateAdded: Long
}

/** [descendingByDefault] — направление при выборе пункта: по дате сначала новые, остальное по возрастанию. */
enum class TrackSort(val label: String, val descendingByDefault: Boolean) {
    DATE("Дата", true),
    TITLE("Название", false),
    ARTIST("Артист", false),
    ALBUM("Альбом", false),
    DURATION("Длина", false)
}

fun <T : SortableTrack> sortTracks(tracks: List<T>, sort: TrackSort, descending: Boolean): List<T> {
    // Collator сравнивает по-человечески: регистр не важен, «ё» стоит рядом с «е», а не после «я».
    val collator = Collator.getInstance(Locale.forLanguageTag("ru")).apply { strength = Collator.SECONDARY }
    val byTitle = Comparator<T> { a, b -> collator.compare(a.title, b.title) }
    val primary = Comparator<T> { a, b ->
        when (sort) {
            TrackSort.DATE -> a.dateAdded.compareTo(b.dateAdded)
            TrackSort.TITLE -> collator.compare(a.title, b.title)
            TrackSort.ARTIST -> collator.compare(a.artist, b.artist)
            TrackSort.ALBUM -> collator.compare(a.album, b.album)
            TrackSort.DURATION -> a.durationMs.compareTo(b.durationMs)
        }
    }
    // Без артиста или альбома — всегда в конце, в какую сторону ни крути стрелку.
    val unknownLast = compareBy<T> {
        when (sort) {
            TrackSort.ARTIST -> it.artist == UNKNOWN_ARTIST
            TrackSort.ALBUM -> it.album.isBlank()
            else -> false
        }
    }
    val directed = if (descending) Comparator<T> { a, b -> primary.compare(b, a) } else primary
    return tracks.sortedWith(unknownLast.then(directed).then(byTitle))
}
