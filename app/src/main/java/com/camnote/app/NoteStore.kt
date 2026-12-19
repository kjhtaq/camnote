package com.camnote.app

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.runtime.mutableStateListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 사진 1장 + 메모 + (선택) 음성메모 */
data class Note(
    val id: String,
    val photoUri: String,     // 기기 갤러리(MediaStore)에 저장된 JPEG
    val memo: String,
    val audioPath: String?,   // 앱 내부 저장소의 m4a 파일
    val createdAt: Long,
)

/**
 * 메모/음성 연결 정보는 앱 내부 notes.json 에 저장.
 * 사진 자체는 일반 JPEG 로 Pictures/CamNote 폴더에 저장되므로
 * 갤러리·파일 앱·PC 연결 등으로 그대로 꺼내 쓸 수 있다.
 */
object NoteStore {
    val notes = mutableStateListOf<Note>()
    private lateinit var file: File
    private lateinit var audioDir: File
    private lateinit var appContext: Context

    fun init(context: Context) {
        if (::file.isInitialized) return
        appContext = context.applicationContext
        file = File(context.filesDir, "notes.json")
        audioDir = File(context.filesDir, "audio").apply { mkdirs() }
        notes.clear()
        notes.addAll(load())
    }

    fun newAudioFile(): File = File(audioDir, "rec_${System.currentTimeMillis()}.m4a")

    fun get(id: String): Note? = notes.firstOrNull { it.id == id }

    /** 촬영한 임시 JPEG 를 갤러리에 저장하고 메모/음성과 연결한다. */
    suspend fun saveNew(context: Context, tempPhoto: File, memo: String, audio: File?): Note {
        val now = System.currentTimeMillis()
        val name = titleFor(memo, now)
        val uri = withContext(Dispatchers.IO) {
            insertIntoGallery(context, tempPhoto, name).also { tempPhoto.delete() }
        }
        val note = Note(
            id = now.toString(),
            photoUri = uri.toString(),
            memo = memo.trim(),
            audioPath = audio?.takeIf { it.exists() && it.length() > 0 }?.absolutePath,
            createdAt = now,
        )
        notes.add(0, note)
        persist()
        return note
    }

    fun update(note: Note) {
        val i = notes.indexOfFirst { it.id == note.id }
        val old = notes.getOrNull(i)
        if (i >= 0) notes[i] = note
        persist()
        // 메모가 바뀌면 갤러리의 사진 파일 이름(제목)도 바꾼다
        if (old != null && old.memo != note.memo) renamePhoto(note)
    }

    /**
     * 사진 파일 제목 = 텍스트 메모의 첫 줄.
     * 파일 이름에 쓸 수 없는 문자는 빼고, 너무 길면 자른다. 메모가 없으면 날짜로.
     */
    fun titleFor(memo: String, time: Long): String {
        val firstLine = memo.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
        val clean = firstLine
            .replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim().trim('.')
            .take(50).trim()
        return clean.ifEmpty { "CamNote_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(time)) }
    }

    private fun renamePhoto(note: Note) {
        try {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, titleFor(note.memo, note.createdAt) + ".jpg")
            }
            appContext.contentResolver.update(Uri.parse(note.photoUri), values, null, null)
        } catch (e: Exception) {
            // 갤러리에서 사진이 지워졌거나 이름을 바꿀 수 없는 경우: 메모만 저장
        }
    }

    /** 갤러리에 저장된 실제 파일 이름 (확장자 제외) */
    private fun photoTitle(context: Context, note: Note): String {
        val name = try {
            context.contentResolver.query(
                Uri.parse(note.photoUri), arrayOf(MediaStore.Images.Media.DISPLAY_NAME), null, null, null,
            )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        } catch (e: Exception) {
            null
        }
        return name?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: titleFor(note.memo, note.createdAt)
    }

    /**
     * 선택한 사진(+ 음성메모)을 휴대폰의 Download/CamNote 폴더로 복사한다.
     * @return 복사에 성공한 사진 수
     */
    suspend fun exportToDownloads(context: Context, selected: List<Note>): Int = withContext(Dispatchers.IO) {
        var ok = 0
        for (note in selected) {
            val title = photoTitle(context, note)
            val copied = runCatching {
                context.contentResolver.openInputStream(Uri.parse(note.photoUri))!!.use { input ->
                    insertDownload(context, "$title.jpg", "image/jpeg") { out -> input.copyTo(out) }
                }
            }.isSuccess
            if (copied) ok++
            note.audioPath?.let { File(it) }?.takeIf { it.exists() }?.let { audio ->
                runCatching {
                    audio.inputStream().use { input ->
                        insertDownload(context, "$title.m4a", "audio/mp4") { out -> input.copyTo(out) }
                    }
                }
            }
        }
        ok
    }

    private fun insertDownload(context: Context, name: String, mime: String, write: (java.io.OutputStream) -> Unit) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/CamNote")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: error("다운로드 폴더에 저장할 수 없습니다")
        try {
            resolver.openOutputStream(uri)!!.use(write)
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    /** @return 갤러리 사진까지 지웠으면 true */
    fun delete(context: Context, note: Note, alsoPhoto: Boolean): Boolean {
        note.audioPath?.let { File(it).delete() }
        notes.removeAll { it.id == note.id }
        persist()
        if (!alsoPhoto) return false
        return try {
            context.contentResolver.delete(Uri.parse(note.photoUri), null, null) > 0
        } catch (e: Exception) {
            false
        }
    }

    private fun insertIntoGallery(context: Context, src: File, name: String): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$name.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/CamNote")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: error("갤러리에 저장할 수 없습니다")
        resolver.openOutputStream(uri)!!.use { out -> src.inputStream().use { it.copyTo(out) } }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return uri
    }

    private fun load(): List<Note> {
        if (!file.exists()) return emptyList()
        return try {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Note(
                    id = o.getString("id"),
                    photoUri = o.getString("photoUri"),
                    memo = o.optString("memo"),
                    audioPath = o.optString("audioPath").ifEmpty { null },
                    createdAt = o.getLong("createdAt"),
                )
            }.sortedByDescending { it.createdAt }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun persist() {
        val arr = JSONArray()
        notes.forEach {
            arr.put(JSONObject().apply {
                put("id", it.id)
                put("photoUri", it.photoUri)
                put("memo", it.memo)
                put("audioPath", it.audioPath ?: "")
                put("createdAt", it.createdAt)
            })
        }
        val tmp = File(file.parentFile, "notes.json.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(file)
    }
}
