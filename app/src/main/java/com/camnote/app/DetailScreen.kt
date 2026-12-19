package com.camnote.app

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(noteId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val note = NoteStore.get(noteId)
    if (note == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    var memo by remember(noteId) { mutableStateOf(note.memo) }
    var askDelete by remember { mutableStateOf(false) }
    val dateText = remember(note.createdAt) {
        SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.KOREA).format(Date(note.createdAt))
    }

    if (askDelete) {
        AlertDialog(
            onDismissRequest = { askDelete = false },
            title = { Text("삭제") },
            text = { Text("무엇을 삭제할까요?") },
            confirmButton = {
                TextButton(onClick = {
                    askDelete = false
                    val gone = NoteStore.delete(context, note, alsoPhoto = true)
                    if (!gone) Toast.makeText(context, "메모는 삭제됐지만 사진은 갤러리에 남아 있습니다", Toast.LENGTH_LONG).show()
                    onBack()
                }) { Text("사진까지 모두") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        askDelete = false
                        NoteStore.delete(context, note, alsoPhoto = false)
                        onBack()
                    }) { Text("메모·음성만") }
                    TextButton(onClick = { askDelete = false }) { Text("취소") }
                }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(dateText) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로") } },
                actions = {
                    IconButton(onClick = { sharePhoto(context, note.photoUri) }) { Icon(Icons.Filled.Share, "사진 내보내기") }
                    IconButton(onClick = { askDelete = true }) { Icon(Icons.Filled.Delete, "삭제") }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SubcomposeAsyncImage(
                model = note.photoUri,
                contentDescription = "사진",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp).background(Color.Black),
                error = {
                    Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                        Text("갤러리에서 사진이 삭제되었습니다", color = Color.White)
                    }
                },
            )

            OutlinedTextField(
                value = memo,
                onValueChange = { memo = it },
                label = { Text("메모") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp),
            )
            if (memo != note.memo) {
                Button(
                    onClick = {
                        NoteStore.update(note.copy(memo = memo.trim()))
                        Toast.makeText(context, "메모를 저장했습니다", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("메모 저장") }
            }

            VoiceMemoBar(
                audioFile = note.audioPath?.let { File(it) },
                onRecorded = { f ->
                    note.audioPath?.let { File(it).delete() }
                    NoteStore.update(NoteStore.get(noteId)!!.copy(audioPath = f.absolutePath))
                },
                onDelete = {
                    note.audioPath?.let { File(it).delete() }
                    NoteStore.update(NoteStore.get(noteId)!!.copy(audioPath = null))
                },
            )

            Text(
                "사진은 휴대폰 갤러리의 'CamNote' 앨범에 일반 JPG 파일로 저장되며, 파일 이름은 메모의 첫 줄입니다. 메모를 고치면 파일 이름도 바뀝니다.",
                color = Color.Gray,
            )
        }
    }
}

private fun sharePhoto(context: android.content.Context, uri: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/jpeg"
        putExtra(Intent.EXTRA_STREAM, Uri.parse(uri))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "사진 내보내기"))
}
