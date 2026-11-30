package com.camnote.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(onBack: () -> Unit, onOpen: (Note) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("갤러리 (${NoteStore.notes.size})") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "카메라로") }
                },
            )
        },
    ) { pad ->
        if (NoteStore.notes.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                Text("아직 저장된 사진이 없습니다.")
            }
            return@Scaffold
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxSize().padding(pad),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(NoteStore.notes, key = { it.id }) { note ->
                Box(Modifier.aspectRatio(1f).clickable { onOpen(note) }) {
                    AsyncImage(
                        model = note.photoUri,
                        contentDescription = note.memo,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().background(Color.LightGray),
                    )
                    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()) {
                        if (note.memo.isNotBlank()) {
                            Text(
                                note.memo,
                                maxLines = 1,
                                color = Color.White,
                                fontSize = 11.sp,
                                modifier = Modifier.fillMaxWidth().background(Color(0x88000000)).padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                        }
                    }
                    if (note.audioPath != null) {
                        Row(
                            Modifier.align(Alignment.TopEnd).padding(4.dp).clip(RoundedCornerShape(6.dp))
                                .background(Color(0x88000000)).padding(horizontal = 4.dp),
                        ) { Text("🎤", fontSize = 12.sp) }
                    }
                }
            }
        }
    }
}
