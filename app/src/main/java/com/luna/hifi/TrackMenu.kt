package com.luna.hifi

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.launch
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackMenu(uri: Uri, title: String, artist: String, artworkUri: Uri?) {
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

    MenuDots(onClick = { open = true })

    if (open) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val scope = rememberCoroutineScope()
        // Сначала шторка плавно уезжает, потом выполняется выбранное действие.
        fun closeThen(action: () -> Unit) {
            scope.launch { sheetState.hide() }.invokeOnCompletion {
                open = false
                action()
            }
        }
        ModalBottomSheet(
            onDismissRequest = { open = false },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = Panel,
            dragHandle = { BottomSheetDefaults.DragHandle(color = PanelLight) }
        ) {
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp)) {
                    AlbumArt(artworkUri, Modifier.size(48.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(title, color = MainText, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(artist, color = MutedText, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.height(12.dp))
                MenuAction(Icons.Filled.Edit, "Переименовать") { closeThen { renaming = true } }
                MenuAction(Icons.Filled.Search, "Найти обложку") { closeThen { AutoTags.findCover(context, uri, title, artist) } }
                if (AutoTags.canRevert(context, uri)) {
                    MenuAction(Icons.Filled.Refresh, "Вернуть как было") { closeThen { AutoTags.revert(context, uri.toString()) } }
                }
                MenuAction(Icons.Filled.Share, "Поделиться") { closeThen { share(context, uri) } }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    MenuAction(Icons.Filled.Delete, "Удалить файл", Danger) {
                        closeThen {
                            // Подтверждение показывает сам Android.
                            val request = MediaStore.createDeleteRequest(context.contentResolver, listOf(uri))
                            deleteLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
                        }
                    }
                }
            }
        }
    }

    if (renaming) {
        var newTitle by remember { mutableStateOf(title) }
        var newArtist by remember { mutableStateOf(artist) }
        val fieldColors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = MainText,
            unfocusedTextColor = MainText,
            focusedBorderColor = Accent,
            unfocusedBorderColor = PanelLight,
            focusedLabelColor = Accent,
            unfocusedLabelColor = MutedText,
            cursorColor = Accent
        )
        AlertDialog(
            onDismissRequest = { renaming = false },
            containerColor = Panel,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Переименовать", color = MainText) },
            text = {
                Column {
                    OutlinedTextField(newTitle, { newTitle = it }, label = { Text("Название") }, singleLine = true, shape = RoundedCornerShape(14.dp), colors = fieldColors)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(newArtist, { newArtist = it }, label = { Text("Исполнитель") }, singleLine = true, shape = RoundedCornerShape(14.dp), colors = fieldColors)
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
                ) { Text("Сохранить", color = Accent) }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Отмена", color = MutedText) } }
        )
    }
}

private val Danger = Color(0xFFFF6B6B)

/** Кнопка меню: три точки в том же духе, что и точки под обложкой в плеере. */
@Composable
private fun MenuDots(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .padding(start = 8.dp)
            .size(28.dp)
            .clip(CircleShape)
            .background(Panel)
            .border(1.dp, PanelLight, CircleShape)
            .clickable(onClickLabel = "Меню трека", onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(width = 16.dp, height = 4.dp)) {
            val radius = size.height / 2f
            for (i in 0..2) {
                drawCircle(Accent, radius * 0.85f, Offset(radius + i * (size.width - 2f * radius) / 2f, radius))
            }
        }
    }
}

@Composable
private fun MenuAction(icon: ImageVector, label: String, tint: Color = Accent, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Text(label, color = if (tint == Danger) Danger else MainText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}
