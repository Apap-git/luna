@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package com.luna.hifi

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun PermissionPanel(onGrant: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Filled.LibraryMusic, contentDescription = null, tint = Accent, modifier = Modifier.size(58.dp))
        Spacer(Modifier.height(18.dp))
        Text("Твоя музыка ждёт", color = MainText, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "Разреши доступ к аудиофайлам, чтобы LUNA нашла музыку на телефоне.",
            color = MutedText,
            fontSize = 14.sp,
            lineHeight = 21.sp
        )
        Spacer(Modifier.height(22.dp))
        Button(
            onClick = onGrant,
            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Background)
        ) {
            Text("ОТКРЫТЬ БИБЛИОТЕКУ", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun LibraryScreen(
    tracks: List<AudioTrack>,
    totalTracks: Int,
    search: String,
    onSearchChange: (String) -> Unit,
    sort: TrackSort,
    sortDescending: Boolean,
    onSortChange: (TrackSort, Boolean) -> Unit,
    listState: LazyListState,
    bottomPadding: androidx.compose.ui.unit.Dp,
    controllerReady: Boolean,
    onTrackClick: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Музыка", color = MainText, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                SortPill(sort, sortDescending) { picked, descending ->
                    // Без этого список держался бы за прежний первый трек и уезжал вместе с ним.
                    listState.requestScrollToItem(0)
                    onSortChange(picked, descending)
                }
                Spacer(Modifier.width(10.dp))
                Text("$totalTracks треков", color = MutedText, fontSize = 12.sp)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = search,
                onValueChange = onSearchChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = MutedText) },
                placeholder = { Text("Название, альбом или исполнитель", color = MutedText, fontSize = 13.sp) },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = MainText,
                    unfocusedTextColor = MainText,
                    focusedBorderColor = Accent,
                    unfocusedBorderColor = PanelLight,
                    cursorColor = Accent,
                    focusedContainerColor = Panel,
                    unfocusedContainerColor = Panel
                )
            )
            Spacer(Modifier.height(8.dp))
        }

        if (tracks.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Музыка не найдена на устройстве", color = MutedText, fontSize = 14.sp)
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomPadding),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
                    TrackRow(
                        track = track,
                        onClick = { if (controllerReady) onTrackClick(index) },
                        // animateItem: строки плавно переезжают и проявляются при поиске. cascadeIn: каскад при первом показе.
                        modifier = Modifier.animateItem().cascadeIn(index)
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackRow(track: AudioTrack, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .pressScale(source, 0.97f)
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .clickable(interactionSource = source, indication = LocalIndication.current, onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumArt(track.artworkUri, Modifier.size(52.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(track.title, color = MainText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Text(track.artist, color = MutedText, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        // Значок только у lossless: так FLAC видно сразу, а «MP3» ничего не добавлял.
        if (isLosslessFormat(track.format)) {
            Text(
                track.format, color = Accent, fontSize = 9.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .border(1.dp, Accent.copy(alpha = 0.6f), RoundedCornerShape(5.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(formatTime(track.durationMs), color = MutedText, fontSize = 11.sp)
        TrackMenu(track.uri, track.title, track.artist, track.artworkUri)
    }
}

/** «Таблетка» сортировки: тап по слову открывает список, тап по стрелке переворачивает порядок. */
@Composable
private fun SortPill(sort: TrackSort, descending: Boolean, onChange: (TrackSort, Boolean) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val pill = RoundedCornerShape(50)
    Box {
        Row(
            modifier = Modifier.clip(pill).background(Panel).border(1.dp, PanelLight, pill),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                sort.label, color = MainText, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { open = true }.padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp)
            )
            Icon(
                if (descending) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
                contentDescription = "Перевернуть порядок",
                tint = Accent,
                modifier = Modifier
                    .clickable { onChange(sort, !descending) }
                    .padding(start = 6.dp, end = 10.dp, top = 7.dp, bottom = 7.dp)
                    .size(16.dp)
            )
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(18.dp),
            containerColor = Panel,
            border = BorderStroke(1.dp, PanelLight)
        ) {
            TrackSort.entries.forEach { option ->
                val selected = option == sort
                DropdownMenuItem(
                    text = {
                        Text(
                            option.label,
                            color = if (selected) Accent else MainText,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    trailingIcon = if (selected) {
                        { Icon(Icons.Filled.Check, contentDescription = null, tint = Accent) }
                    } else null,
                    onClick = {
                        open = false
                        if (!selected) onChange(option, option.descendingByDefault)
                    }
                )
            }
        }
    }
}
