@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package com.luna.hifi

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController

internal data class AudioTrack(
    val id: Long,
    override val title: String,
    override val artist: String,
    override val album: String,
    override val durationMs: Long,
    val uri: Uri,
    val artworkUri: Uri?,
    val format: String = "",
    override val dateAdded: Long = 0L
) : SortableTrack

internal data class PlayerSnapshot(
    val isPlaying: Boolean = false,
    val currentIndex: Int = -1,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val title: String = "Ничего не играет",
    val artist: String = "Выбери музыку из библиотеки",
    val album: String? = null,
    val artworkUri: Uri? = null,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val hasMedia: Boolean = false
)

internal fun queryAudioTracks(context: Context): List<AudioTrack> {
    val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
    val projection = arrayOf(
        MediaStore.Audio.Media._ID,
        MediaStore.Audio.Media.TITLE,
        MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.ALBUM,
        MediaStore.Audio.Media.DURATION,
        MediaStore.Audio.Media.ALBUM_ID,
        MediaStore.Audio.Media.MIME_TYPE,
        MediaStore.Audio.Media.DATE_ADDED
    )
    val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} > 15000"
    val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
    val result = mutableListOf<AudioTrack>()

    context.contentResolver.query(collection, projection, selection, null, sortOrder)?.use { cursor ->
        val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
        val titleColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
        val artistColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
        val albumColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
        val durationColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
        val albumIdColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)

        val mimeColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
        val addedColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)

        while (cursor.moveToNext()) {
            val id = cursor.getLong(idColumn)
            val albumId = cursor.getLong(albumIdColumn)
            val contentUri = Uri.withAppendedPath(collection, id.toString())
            val artwork = if (albumId > 0) {
                Uri.parse("content://media/external/audio/albumart/$albumId")
            } else null

            result += AudioTrack(
                id = id,
                title = cursor.getString(titleColumn)?.takeIf { it.isNotBlank() }?.let(::decodeTrackName) ?: "Без названия",
                artist = cursor.getString(artistColumn)?.takeIf { it.isNotBlank() && it != MediaStore.UNKNOWN_STRING }?.let(::decodeTrackName) ?: UNKNOWN_ARTIST,
                album = cursor.getString(albumColumn).orEmpty(),
                durationMs = cursor.getLong(durationColumn),
                uri = contentUri,
                artworkUri = artwork,
                format = formatLabel(cursor.getString(mimeColumn)),
                dateAdded = cursor.getLong(addedColumn)
            )
        }
    }

    return result.map {
        it.copy(title = TrackNames.title(context, it.uri) ?: it.title, artist = TrackNames.artist(context, it.uri) ?: it.artist)
    }
}

internal fun AudioTrack.toMediaItem(): MediaItem {
    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .setAlbumTitle(album)
        .apply { artworkUri?.let { setArtworkUri(it) } }
        .build()

    return MediaItem.Builder()
        .setMediaId(uri.toString())
        .setUri(uri)
        .setMediaMetadata(metadata)
        .build()
}

internal fun MediaController.toSnapshot(): PlayerSnapshot {
    val item = currentMediaItem
    return PlayerSnapshot(
        isPlaying = isPlaying,
        currentIndex = currentMediaItemIndex,
        positionMs = currentPosition.coerceAtLeast(0L),
        durationMs = duration.takeIf { it != C.TIME_UNSET }?.coerceAtLeast(0L) ?: 0L,
        title = item?.mediaMetadata?.title?.toString() ?: "Ничего не играет",
        artist = item?.mediaMetadata?.artist?.toString() ?: "Выбери музыку из библиотеки",
        album = item?.mediaMetadata?.albumTitle?.toString(),
        artworkUri = item?.mediaMetadata?.artworkUri,
        shuffleEnabled = shuffleModeEnabled,
        repeatMode = repeatMode,
        hasMedia = mediaItemCount > 0
    )
}
