package com.example.mytranscribeapp.data.repository

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.core.net.toFile
import androidx.core.net.toUri
import androidx.room.withTransaction
import com.example.mytranscribeapp.data.local.TranscriptionsDatabase
import com.example.mytranscribeapp.data.local.dao.SegmentsDao
import com.example.mytranscribeapp.data.local.dao.TranscribedAudioDao
import com.example.mytranscribeapp.data.local.dao.TranscriptionDao
import com.example.mytranscribeapp.data.local.entity.TranscribedAudioDbModel
import com.example.mytranscribeapp.data.mapper.toDbModel
import com.example.mytranscribeapp.data.mapper.toDomain
import com.example.mytranscribeapp.data.remote.TranscriptionApi
import com.example.mytranscribeapp.data.remote.TranslateRequestDto
import com.example.mytranscribeapp.domain.entity.Segment
import com.example.mytranscribeapp.domain.entity.TranscribedAudio
import com.example.mytranscribeapp.domain.entity.Transcription
import com.example.mytranscribeapp.domain.entity.TranslationLanguage
import com.example.mytranscribeapp.domain.repository.TranscriptionRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlin.collections.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody

class TranscriptionRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val transcriptionApi: TranscriptionApi,
    private val database: TranscriptionsDatabase,
    private val transcribedAudioDao: TranscribedAudioDao,
    private val transcriptionDao: TranscriptionDao,
    private val segmentsDao: SegmentsDao,
) : TranscriptionRepository {

    override suspend fun transcribeAudio(
        audioFileUri: String,
        separateVocals: Boolean,
    ): TranscribedAudio = withContext(Dispatchers.IO) {
        val uri = audioFileUri.toUri()

        val metadata = extractMetadata(uri)
        val coverUri = metadata.coverBytes?.let { saveCoverToFile(it) }

        val transcription = transcribe(uri, separateVocals)

        TranscribedAudio(
            id = 0,
            audioFileUri = uri.toString(),
            coverUri = coverUri,
            title = metadata.title,
            author = metadata.author,
            duration = metadata.durationMs,
            transcription = transcription,
        )
    }

    private suspend fun transcribe(audioFileUri: Uri, separateVocals: Boolean): Transcription {
        val file = uriToFile(audioFileUri)
        try {
            val requestBody = file.asRequestBody("audio/*".toMediaType())
            val part = MultipartBody.Part.createFormData("file", file.name, requestBody)

            val separateVocalsPart = separateVocals.toString()
                .toRequestBody("text/plain".toMediaType())
            val transcription = transcriptionApi.transcribeAudio(part, separateVocalsPart)
            return transcription.toDomain()
        } finally {
            if (file.exists() && !file.delete()) {
                Log.w(TAG, "Failed to delete temp audio file: ${file.path}")
            }
        }
    }

    private fun extractMetadata(uri: Uri): AudioMetadata {
        val displayName = getDisplayName(uri)
        val fallbackTitle = displayName?.substringBeforeLast('.') ?: "Неизвестно"

        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)

            val title = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_TITLE,
            )
            val author = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_ARTIST,
            )
            val duration = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION,
            )?.toLongOrNull() ?: 0L
            val coverBytes = retriever.embeddedPicture

            Log.d(
                TAG,
                "Metadata: title=$title, author=$author, " +
                    "duration=$duration, hasCover=${coverBytes != null}",
            )

            AudioMetadata(
                title = title ?: fallbackTitle,
                author = author ?: "Неизвестный",
                durationMs = duration,
                coverBytes = coverBytes,
            )
        } catch (e: Exception) {
            Log.e(TAG, "MediaMetadataRetriever failed for $uri", e)
            AudioMetadata(
                title = fallbackTitle,
                author = "Неизвестный",
                durationMs = 0L,
                coverBytes = null,
            )
        } finally {
            retriever.release()
        }
    }

    private fun getDisplayName(uri: Uri): String? = context.contentResolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME),
        null,
        null,
        null,
    )?.use { cursor ->
        if (cursor.moveToFirst()) {
            cursor.getString(
                cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME),
            )
        } else {
            null
        }
    }

    private fun saveCoverToFile(coverBytes: ByteArray): String {
        val coverFile = File(context.filesDir, "cover_${System.currentTimeMillis()}.jpg")
        coverFile.writeBytes(coverBytes)
        return coverFile.toUri().toString()
    }

    class AudioMetadata(
        val title: String,
        val author: String,
        val durationMs: Long,
        val coverBytes: ByteArray?,
    )

    override suspend fun saveTranscribedAudio(transcribedAudio: TranscribedAudio) {
        // Атомарно чтобы подписчики Flow не получили аудио без транскрипции и сегментов.
        database.withTransaction {
            val audioId = transcribedAudioDao.insert(transcribedAudio.toDbModel())

            val transcriptionId = transcriptionDao.insert(
                transcribedAudio.transcription.toDbModel(audioId.toInt()),
            )

            segmentsDao.insertAll(
                transcribedAudio.transcription.segments.toDbModel(transcriptionId.toInt()),
            )
        }
    }

    override suspend fun deleteTranscribedAudio(transcribeAudioId: Int) =
        withContext(Dispatchers.IO) {
            val audio = transcribedAudioDao.getTranscribedAudioById(transcribeAudioId)
            audio?.coverUri?.let { coverUriString ->
                deleteCoverFile(coverUriString)
            }
            transcribedAudioDao.deleteById(transcribeAudioId)
        }

    private fun deleteCoverFile(coverUriString: String) {
        val coverFile = try {
            coverUriString.toUri().toFile()
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Invalid cover uri: $coverUriString", e)
            return
        }
        if (coverFile.exists() && !coverFile.delete()) {
            Log.w(TAG, "Failed to delete cover file: ${coverFile.path}")
        }
    }

    private fun Flow<List<TranscribedAudioDbModel>>.toDomain(): Flow<List<TranscribedAudio>> {
        return this.map { transcribedAudioDbList ->

            transcribedAudioDbList.mapNotNull { transcribedAudioDbModel ->
                val transcriptionDbModel = transcriptionDao.getTranscriptionByAudioId(
                    transcribedAudioDbModel.id,
                ) ?: run {
                    Log.w(
                        TAG,
                        "Audio id=${transcribedAudioDbModel.id} has no transcription, skipping",
                    )
                    return@mapNotNull null
                }
                val segmentsDbModel = segmentsDao.getSegmentsByTranscriptionId(
                    transcriptionDbModel.id,
                )

                val segments = segmentsDbModel.toDomain()
                val transcription = transcriptionDbModel.toDomain(segments)
                transcribedAudioDbModel.toDomain(transcription)
            }
        }
    }

    override fun getAllTranscribedAudio(): Flow<List<TranscribedAudio>> =
        transcribedAudioDao.getAllTranscribedAudio().toDomain()

    override fun searchTranscribedAudio(query: String): Flow<List<TranscribedAudio>> =
        transcribedAudioDao.searchTranscribedAudio(query).toDomain()

    override suspend fun addTranslation(transcriptionId: Int, language: TranslationLanguage) =
        withContext(Dispatchers.IO) {
            val transcription = transcriptionDao.getTranscriptionById(transcriptionId)
            val segments = segmentsDao.getSegmentsByTranscriptionId(transcriptionId)

            if (segments.isEmpty()) {
                transcriptionDao.update(
                    transcription.copy(translationLanguageCode = language.code),
                )
                return@withContext
            }

            // Сетевой вызов вне транзакции иначе долгий HTTP держит БД на запись.
            val response = transcriptionApi.translate(
                TranslateRequestDto(
                    segments = segments.map { it.text },
                    sourceLanguage = transcription.languageCode,
                    targetLanguage = language.code,
                ),
            )

            val translated = response.translatedSegments
            if (translated.size != segments.size) {
                throw IOException(
                    "Translation service returned ${translated.size} segments " +
                        "for a request of ${segments.size}",
                )
            }

            val updatedSegments = segments.mapIndexed { index, seg ->
                seg.copy(translatedText = translated[index])
            }

            database.withTransaction {
                segmentsDao.updateAll(updatedSegments)
                transcriptionDao.update(
                    transcription.copy(translationLanguageCode = language.code),
                )
            }
        }

    override suspend fun updateSegments(transcriptionId: Int, segments: List<Segment>) {
        database.withTransaction {
            segmentsDao.deleteByTranscriptionId(transcriptionId)
            segmentsDao.insertAll(segments.toDbModel(transcriptionId))
        }
    }

    private fun uriToFile(uri: Uri): File {
        val extension = getFileExtension(uri)
        val tempFile = File(context.cacheDir, "audio_${System.currentTimeMillis()}$extension")
        context.contentResolver.openInputStream(uri)?.use { input ->
            tempFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: throw IOException("Cannot open uri: $uri")
        return tempFile
    }

    private fun getFileExtension(uri: Uri): String {
        val mimeType = context.contentResolver.getType(uri)
        val extension = mimeType?.let {
            MimeTypeMap.getSingleton().getExtensionFromMimeType(it)
        }
        return if (extension != null) ".$extension" else ""
    }

    companion object {
        private const val TAG = "TranscriptionRepo"
    }
}
