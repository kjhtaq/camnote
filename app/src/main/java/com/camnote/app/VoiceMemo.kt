package com.camnote.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.io.File

private fun fmt(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

/**
 * 음성메모 한 줄 UI.
 * 녹음 없음 → [🎤 음성 녹음]   녹음 중 → [■ 정지 0:12]   녹음 있음 → [▶ 재생] [삭제]
 */
@Composable
fun VoiceMemoBar(
    audioFile: File?,
    onRecorded: (File) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val latestOnRecorded by rememberUpdatedState(onRecorded)
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordingFile by remember { mutableStateOf<File?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var duration by remember(audioFile) { mutableLongStateOf(durationOf(audioFile)) }

    fun stopPlayer() {
        player?.runCatching { stop(); release() }
        player = null
    }

    fun startRecording() {
        stopPlayer()
        val f = NoteStore.newAudioFile()
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(96_000)
            r.setAudioSamplingRate(44_100)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
            recorder = r
            recordingFile = f
            elapsed = 0
        } catch (e: Exception) {
            r.release()
            Toast.makeText(context, "녹음을 시작할 수 없습니다", Toast.LENGTH_SHORT).show()
        }
    }

    fun stopRecording() {
        val r = recorder ?: return
        val f = recordingFile
        recorder = null
        recordingFile = null
        val ok = runCatching { r.stop() }.isSuccess
        r.release()
        if (ok && f != null && f.length() > 0) onRecorded(f) else f?.delete()
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording()
        else Toast.makeText(context, "마이크 권한이 필요합니다", Toast.LENGTH_SHORT).show()
    }

    LaunchedEffect(recorder, player) {
        while (recorder != null || player != null) {
            elapsed = if (recorder != null) elapsed + 200 else (player?.runCatching { currentPosition.toLong() }?.getOrNull() ?: 0L)
            delay(200)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            recorder?.let { runCatching { it.stop() }; it.release() }
            recordingFile?.let { f -> if (f.length() > 0) latestOnRecorded(f) }
            player?.runCatching { stop(); release() }
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                recorder != null -> {
                    Text("● 녹음 중 ${fmt(elapsed)}", color = Color(0xFFD32F2F), modifier = Modifier.weight(1f))
                    Button(
                        onClick = { stopRecording() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F)),
                    ) { Text("■ 정지") }
                }
                audioFile != null && audioFile.exists() -> {
                    val playing = player != null
                    Button(onClick = {
                        if (playing) stopPlayer() else {
                            player = MediaPlayer().apply {
                                setDataSource(audioFile.absolutePath)
                                setOnCompletionListener { stopPlayer(); elapsed = 0 }
                                prepare()
                                start()
                            }
                        }
                    }) { Text(if (playing) "■ 정지" else "▶ 재생") }
                    Text(
                        if (playing) "${fmt(elapsed)} / ${fmt(duration)}" else "음성메모 ${fmt(duration)}",
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(onClick = { stopPlayer(); onDelete() }) { Text("삭제") }
                }
                else -> {
                    Button(
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        onClick = {
                            if (hasMicPermission(context)) startRecording()
                            else permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                    ) { Text("🎤  음성 녹음") }
                }
            }
        }
    }
}

private fun hasMicPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

private fun durationOf(file: File?): Long {
    if (file == null || !file.exists()) return 0
    return runCatching {
        val mp = MediaPlayer()
        mp.setDataSource(file.absolutePath)
        mp.prepare()
        val d = mp.duration.toLong()
        mp.release()
        d
    }.getOrDefault(0L)
}

