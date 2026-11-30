package com.camnote.app

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import java.io.File

/**
 * 메인 화면: 촬영 → (같은 화면에서) 메모 입력 + 음성 녹음 → 저장 → 다시 촬영 대기
 */
@Composable
fun CaptureScreen(onOpenGallery: () -> Unit) {
    val context = LocalContext.current
    var hasCamera by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasCamera = it[Manifest.permission.CAMERA] == true || hasCamera
    }
    DisposableEffect(Unit) {
        if (!hasCamera) permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        onDispose { }
    }

    if (!hasCamera) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("사진을 찍으려면 카메라 권한이 필요합니다.")
            Button(
                onClick = { permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) },
                modifier = Modifier.padding(top = 16.dp),
            ) { Text("권한 허용") }
            TextButton(onClick = onOpenGallery) { Text("갤러리 보기") }
        }
        return
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE)
            imageCaptureMode = ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
        }
    }
    DisposableEffect(lifecycleOwner) {
        controller.bindToLifecycle(lifecycleOwner)
        onDispose { controller.unbind() }
    }

    val scope = rememberCoroutineScope()
    var captured by remember { mutableStateOf<File?>(null) }
    var memo by remember { mutableStateOf("") }
    var audio by remember { mutableStateOf<File?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }

    fun reset() {
        captured?.delete(); audio?.delete()
        captured = null; audio = null; memo = ""
    }

    fun shoot() {
        if (busy) return
        busy = true
        val f = File(context.cacheDir, "shot_${System.currentTimeMillis()}.jpg")
        controller.takePicture(
            ImageCapture.OutputFileOptions.Builder(f).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    busy = false; captured = f
                }
                override fun onError(e: ImageCaptureException) {
                    busy = false
                    Toast.makeText(context, "촬영 실패: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            },
        )
    }

    fun save() {
        val photo = captured ?: return
        busy = true
        scope.launch {
            val result = runCatching { NoteStore.saveNew(context.applicationContext, photo, memo, audio) }
            busy = false
            result.onSuccess {
                captured = null; audio = null; memo = ""
                Toast.makeText(context, "저장했습니다 (갤러리 > CamNote)", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "저장 실패: ${it.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    if (captured != null) {
        BackHandler { if (memo.isNotBlank() || audio != null) confirmDiscard = true else reset() }
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            text = { Text("저장하지 않고 버릴까요?") },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; reset() }) { Text("버리기") } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("취소") } },
        )
    }

    Column(
        Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding().imePadding()
    ) {
        // 상단 바
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("캠노트", color = Color.White, fontSize = 20.sp, modifier = Modifier.weight(1f))
            GalleryThumb(onOpenGallery)
        }

        // 카메라 미리보기 또는 방금 찍은 사진
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val photo = captured
            if (photo == null) {
                AndroidView(
                    factory = { ctx -> PreviewView(ctx).apply { this.controller = controller } },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                AsyncImage(model = photo, contentDescription = "촬영한 사진", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
            if (busy) CircularProgressIndicator(color = Color.White)
        }

        if (captured == null) {
            // 셔터
            Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(76.dp).clip(CircleShape).border(4.dp, Color.White, CircleShape)
                        .padding(8.dp).clip(CircleShape).background(Color.White)
                        .semantics { contentDescription = "촬영" }
                        .clickable(enabled = !busy) { shoot() }
                )
            }
        } else {
            // 메모 + 음성 + 저장 (같은 화면)
            Column(
                Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = memo,
                    onValueChange = { memo = it },
                    placeholder = { Text("메모 입력") },
                    modifier = Modifier.fillMaxWidth().height(110.dp),
                )
                VoiceMemoBar(
                    audioFile = audio,
                    onRecorded = { audio?.delete(); audio = it },
                    onDelete = { audio?.delete(); audio = null },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { if (memo.isNotBlank() || audio != null) confirmDiscard = true else reset() },
                        modifier = Modifier.weight(1f).height(52.dp),
                        enabled = !busy,
                    ) { Text("다시 찍기") }
                    Button(
                        onClick = { save() },
                        modifier = Modifier.weight(2f).height(52.dp),
                        enabled = !busy,
                    ) { Text("저장", fontSize = 18.sp) }
                }
            }
        }
    }
}

@Composable
private fun GalleryThumb(onClick: () -> Unit) {
    val latest = NoteStore.notes.firstOrNull()
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(Color.DarkGray).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (latest != null) {
            AsyncImage(model = latest.photoUri, contentDescription = "갤러리", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text("갤러리", color = Color.White, fontSize = 10.sp)
        }
    }
}
