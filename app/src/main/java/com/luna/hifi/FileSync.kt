package com.luna.hifi

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/** Запись тегов и имён в сами файлы. Старый блок тегов и имя сохраняются для возврата. */
object FileSync {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var busy = false

    private fun prefs(c: Context) = c.getSharedPreferences("file_sync", Context.MODE_PRIVATE)
    private fun path(c: Context, uri: Uri): String? =
        c.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }

    /** Собирает новую версию во временном файле: новый заголовок + звук из оригинала. */
    private fun build(file: File, header: ByteArray, skip: Int, temp: File) {
        temp.outputStream().use { out ->
            out.write(header)
            file.inputStream().use { it.channel.position(skip.toLong()); it.copyTo(out) }
        }
    }

    /** Пишет поверх оригинала (id в MediaStore не меняется). Временный файл жив, пока копия не дописана. */
    private fun commit(temp: File, file: File) {
        temp.inputStream().use { input -> FileOutputStream(file).use { input.copyTo(it); it.fd.sync() } }
        temp.delete()
    }

    private fun rename(c: Context, uri: Uri, name: String) {
        val safe = name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        runCatching { c.contentResolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, safe) }, null, null) }
        path(c, uri)?.let { MediaScannerConnection.scanFile(c, arrayOf(it), null, null) }
    }

    private fun write(c: Context, track: AudioTrack): Boolean {
        val key = track.uri.toString()
        if (key == AutoTags.current || prefs(c).contains(key)) return false
        val file = File(path(c, track.uri) ?: return false)
        val ext = file.extension.lowercase()
        val artist = if (track.artist == UNKNOWN_ARTIST) "" else track.artist
        val cover = AutoTags.coverFile(c, key)?.readBytes()
        val (old, new) = file.inputStream().buffered().use { TagWriter.headers(it, ext, track.title, artist, cover) } ?: return false
        val temp = File(c.filesDir, "tmp_${key.hashCode()}")
        build(file, new, old.size, temp)
        File(c.filesDir, "tags_${key.hashCode()}").writeBytes(old)
        val record = JSONObject().put("p", file.path).put("n", file.name).put("len", new.size).put("t", temp.path)
        prefs(c).edit().putString(key, record.toString()).commit()
        commit(temp, file)
        rename(c, track.uri, (if (artist.isEmpty()) track.title else "$artist - ${track.title}") + ".$ext")
        return true
    }

    /** Дописывает то, что оборвалось на середине. */
    private fun recover(c: Context) = prefs(c).all.forEach { (key, value) ->
        val record = JSONObject(value.toString())
        val temp = File(record.optString("t"))
        if (temp.isFile) commit(temp, File(path(c, Uri.parse(key)) ?: record.getString("p")))
    }

    private fun restore(c: Context, key: String) {
        val record = JSONObject(prefs(c).getString(key, null) ?: return)
        val uri = Uri.parse(key)
        val file = File(path(c, uri) ?: return)
        val backup = File(c.filesDir, "tags_${key.hashCode()}")
        val temp = File(c.filesDir, "tmp_${key.hashCode()}")
        build(file, backup.readBytes(), record.getInt("len"), temp)
        prefs(c).edit().putString(key, record.put("t", temp.path).toString()).commit()
        commit(temp, file)
        rename(c, uri, record.getString("n"))
        prefs(c).edit().remove(key).commit()
        backup.delete()
        AutoTags.revert(c, key)
    }

    fun run(c: Context, back: Boolean) {
        if (busy) return
        busy = true
        val app = c.applicationContext
        scope.launch {
            var done = 0
            var failed = 0
            try {
                recover(app)
                if (back) {
                    prefs(app).all.keys.toList().filter { it != AutoTags.current }.forEach {
                        runCatching { restore(app, it) }.onSuccess { done++ }.onFailure { failed++ }
                    }
                } else {
                    queryAudioTracks(app)
                        .filter { AutoTags.confirmed(app, it.uri.toString()) || TrackNames.title(app, it.uri) != null }
                        .forEach { track ->
                            runCatching { write(app, track) }.onSuccess { if (it) done++ }.onFailure { failed++ }
                        }
                }
            } catch (e: Exception) {
                failed++
            } finally {
                busy = false
            }
            AutoTags.version++
            val message = (if (back) "Возвращено: $done" else "Записано: $done") + if (failed > 0) ", ошибок: $failed" else ""
            withContext(Dispatchers.Main) { Toast.makeText(app, message, Toast.LENGTH_LONG).show() }
        }
    }
}

@Composable
fun FileSyncButtons() {
    val context = LocalContext.current
    var sure by remember { mutableStateOf("") }
    fun act(back: Boolean) {
        val id = if (back) "back" else "write"
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            Toast.makeText(context, "Нужен Android 11 или новее", Toast.LENGTH_SHORT).show()
        } else if (!Environment.isExternalStorageManager()) {
            context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}")))
        } else if (sure != id) {
            sure = id
        } else {
            sure = ""
            FileSync.run(context, back)
        }
    }
    TextButton(onClick = { act(false) }) { Text(if (sure == "write") "Точно? Файлы изменятся" else "Записать в файлы", color = Accent) }
    TextButton(onClick = { act(true) }) { Text(if (sure == "back") "Точно вернуть?" else "Вернуть файлы как были", color = MutedText) }
}
