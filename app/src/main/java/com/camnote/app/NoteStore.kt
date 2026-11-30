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

    fun init(context: Context) {
        if (::file.isInitialized) return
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
        val name = "CamNote_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(now))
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
        if (i >= 0) notes[i] = note
        persist()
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
