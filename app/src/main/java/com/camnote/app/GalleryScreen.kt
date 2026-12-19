package com.camnote.app

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

/**
 * 갤러리: 탭하면 상세 화면, 길게 누르거나 [선택]을 누르면 여러 장 선택 → 한번에 다운로드.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun GalleryScreen(onBack: () -> Unit, onOpen: (Note) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var busy by remember { mutableStateOf(false) }

    fun exitSelection() { selecting = false; selected = emptySet() }
    fun toggle(id: String) { selected = if (id in selected) selected - id else selected + id }

    fun download() {
        val picked = NoteStore.notes.filter { it.id in selected }
        if (picked.isEmpty() || busy) return
        busy = true
        scope.launch {
            val ok = NoteStore.exportToDownloads(context.applicationContext, picked)
            busy = false
            val msg = if (ok == picked.size) "${ok}장을 다운로드 폴더(Download/CamNote)에 저장했습니다"
            else "${picked.size}장 중 ${ok}장을 다운로드 폴더(Download/CamNote)에 저장했습니다"
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            if (ok > 0) exitSelection()
        }
    }

    BackHandler(enabled = selecting) { exitSelection() }

    Scaffold(
        topBar = {
            if (selecting) {
                TopAppBar(
                    title = { Text("${selected.size}개 선택") },
                    navigationIcon = { IconButton(onClick = { exitSelection() }) { Icon(Icons.Filled.Close, "선택 취소") } },
                    actions = {
                        val all = NoteStore.notes.isNotEmpty() && selected.size == NoteStore.notes.size
                        TextButton(onClick = {
                            selected = if (all) emptySet() else NoteStore.notes.map { it.id }.toSet()
                        }) { Text(if (all) "전체 해제" else "전체 선택") }
                    },
                )
            } else {
                TopAppBar(
                    title = { Text("갤러리 (${NoteStore.notes.size})") },
                    navigationIcon = {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "카메라로") }
                    },
                    actions = {
                        if (NoteStore.notes.isNotEmpty()) TextButton(onClick = { selecting = true }) { Text("선택") }
                    },
                )
            }
        },
        bottomBar = {
            if (selecting) {
                Surface(shadowElevation = 8.dp) {
                    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp)) {
                        Button(
                            onClick = { download() },
                            enabled = selected.isNotEmpty() && !busy,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                            else Text("다운로드 (${selected.size})", fontSize = 16.sp)
                        }
                    }
                }
            }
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
                val isSelected = note.id in selected
                Box(
                    Modifier.aspectRatio(1f).combinedClickable(
                        onClick = { if (selecting) toggle(note.id) else onOpen(note) },
                        onLongClick = { if (!selecting) selecting = true; toggle(note.id) },
                    )
                ) {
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
                    if (selecting) {
                        if (isSelected) {
                            Box(Modifier.fillMaxSize().background(Color(0x551E6FD9)).border(3.dp, MaterialTheme.colorScheme.primary))
                        }
                        Box(
                            Modifier.align(Alignment.TopStart).padding(6.dp).size(24.dp).clip(CircleShape)
                                .background(if (isSelected) Color.White else Color(0x66000000))
                                .border(2.dp, Color.White, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isSelected) Icon(Icons.Filled.CheckCircle, "선택됨", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        }
    }
}
