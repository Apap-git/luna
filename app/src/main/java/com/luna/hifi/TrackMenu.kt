package com.luna.hifi

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Растёт после переименования и удаления, чтобы список перечитался. */
object LibraryRevision {
    var value by mutableIntStateOf(0)
    var deleted: String? = null
}

/** Свои названия живут только внутри LUNA, сами файлы не меняются. */
object TrackNames {
    private fun prefs(context: Context) = context.getSharedPreferences("track_names", Context.MODE_PRIVATE)

    fun title(context: Context, uri: Uri): String? =
        prefs(context).getString("t$uri", null)?.takeIf { it.isNotBlank() }

    fun artist(context: Context, uri: Uri): String? =
        prefs(context).getString("a$uri", null)?.takeIf { it.isNotBlank() }

    fun save(context: Context, uri: Uri, title: String, artist: String) {
        prefs(context).edit().putString("t$uri", title).putString("a$uri", artist).apply()
    }
}

private fun share(context: Context, uri: Uri) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = context.contentResolver.getType(uri) ?: "audio/*"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Поделиться треком"))
}

@Composable
fun TrackMenu(uri: Uri, title: String, artist: String) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            LibraryRevision.deleted = uri.toString()
            LibraryRevision.value++
        }
    }

    Box {
        Text(
            "⋮",
            color = Color(0xFF929BA8),
            fontSize = 20.sp,
            modifier = Modifier.clickable { open = true }.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Переименовать") }, onClick = { open = false; renaming = true })
            DropdownMenuItem(text = { Text("Поделиться") }, onClick = { open = false; share(context, uri) })
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                DropdownMenuItem(
                    text = { Text("Удалить файл") },
                    onClick = {
                        open = false
                        // Подтверждение показывает сам Android.
                        val request = MediaStore.createDeleteRequest(context.contentResolver, listOf(uri))
                        deleteLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
                    }
                )
            }
        }
    }

    if (renaming) {
        var newTitle by remember { mutableStateOf(title) }
        var newArtist by remember { mutableStateOf(artist) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Переименовать") },
            text = {
                Column {
                    OutlinedTextField(newTitle, { newTitle = it }, label = { Text("Название") }, singleLine = true)
                    OutlinedTextField(newArtist, { newArtist = it }, label = { Text("Исполнитель") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = newTitle.isNotBlank(),
                    onClick = {
                        TrackNames.save(context, uri, newTitle.trim(), newArtist.trim())
                        LibraryRevision.value++
                        renaming = false
                    }
                ) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Отмена") } }
        )
    }
}
