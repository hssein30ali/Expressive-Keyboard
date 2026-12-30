package com.expressive.keyboard

import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * On-device offline translator powered by Google ML Kit Translate.
 * Downloads compact language packs on first use, then translates completely offline.
 */
object OfflineTranslator {
    private val clients = ConcurrentHashMap<String, com.google.mlkit.nl.translate.Translator>()

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }
        addOnFailureListener { error ->
            if (cont.isActive) cont.resumeWithException(error)
        }
        addOnCanceledListener {
            if (cont.isActive) cont.cancel()
        }
    }

    /** Maps Expressive Keyboard language codes (e.g. "en-GB", "zh-CN", "ar") to ML Kit TranslateLanguage tags. */
    fun mlKitCode(code: String): String? {
        val norm = code.trim().lowercase()
        val base = when {
            norm.startsWith("zh") -> "zh"
            norm.startsWith("en") -> "en"
            norm.startsWith("pt") -> "pt"
            norm.startsWith("es") -> "es"
            norm.startsWith("fr") -> "fr"
            norm.startsWith("de") -> "de"
            norm.startsWith("ar") -> "ar"
            norm == "nb" || norm == "nn" -> "no"
            norm == "he" || norm == "iw" -> "he"
            norm == "id" || norm == "in" -> "id"
            else -> norm.substringBefore('-').substringBefore('_')
        }
        return TranslateLanguage.fromLanguageTag(base)
    }

    fun isSupported(code: String): Boolean = mlKitCode(code) != null

    /** Heuristic source language detection for offline translation when source is "auto". */
    fun detectSource(text: String, targetMlKit: String, hints: List<String>): String {
        val hintMl = hints.mapNotNull { mlKitCode(it) }.distinct()
        val detected = when {
            text.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' } -> {
                val hasPersian = text.any { it in "پچژگ" }
                val hasUrdu = text.any { it in "ٹڈڑںے" }
                when {
                    hasUrdu -> TranslateLanguage.URDU
                    hasPersian -> TranslateLanguage.PERSIAN
                    else -> hintMl.firstOrNull {
                        it == TranslateLanguage.ARABIC || it == TranslateLanguage.PERSIAN || it == TranslateLanguage.URDU
                    } ?: TranslateLanguage.ARABIC
                }
            }
            text.any { it in '\u0400'..'\u04FF' } -> when {
                text.any { it in "іїєґІЇЄҐ" } -> TranslateLanguage.UKRAINIAN
                text.any { it in "ўЎ" } -> TranslateLanguage.BELARUSIAN
                else -> hintMl.firstOrNull {
                    it == TranslateLanguage.RUSSIAN || it == TranslateLanguage.UKRAINIAN ||
                        it == TranslateLanguage.BELARUSIAN || it == TranslateLanguage.BULGARIAN
                } ?: TranslateLanguage.RUSSIAN
            }
            text.any { it in '\u3040'..'\u30FF' } -> TranslateLanguage.JAPANESE
            text.any { it in '\uAC00'..'\uD7AF' } -> TranslateLanguage.KOREAN
            text.any { it in '\u4E00'..'\u9FFF' } -> TranslateLanguage.CHINESE
            text.any { it in '\u0590'..'\u05FF' } -> TranslateLanguage.HEBREW
            text.any { it in '\u0370'..'\u03FF' } -> TranslateLanguage.GREEK
            text.any { it in '\u0E00'..'\u0E7F' } -> TranslateLanguage.THAI
            text.any { it in '\u0900'..'\u097F' } -> TranslateLanguage.HINDI
            text.any { it in '\u0980'..'\u09FF' } -> TranslateLanguage.BENGALI
            else -> {
                // Latin script: prefer English unless translating into English and user has another Latin language
                if (targetMlKit == TranslateLanguage.ENGLISH) {
                    hintMl.firstOrNull { it != TranslateLanguage.ENGLISH } ?: TranslateLanguage.ENGLISH
                } else {
                    TranslateLanguage.ENGLISH
                }
            }
        }
        return if (detected == targetMlKit) {
            hintMl.firstOrNull { it != targetMlKit }
                ?: if (targetMlKit == TranslateLanguage.ENGLISH) TranslateLanguage.ARABIC else TranslateLanguage.ENGLISH
        } else {
            detected
        }
    }

    suspend fun downloadedModels(): Set<String> = withContext(Dispatchers.IO) {
        runCatching {
            val models = RemoteModelManager.getInstance()
                .getDownloadedModels(TranslateRemoteModel::class.java)
                .awaitResult()
            models.map { it.language }.toSet()
        }.getOrDefault(emptySet())
    }

    suspend fun isModelDownloaded(code: String): Boolean {
        val tag = mlKitCode(code) ?: return false
        return tag in downloadedModels()
    }

    suspend fun translate(
        text: String,
        from: String,
        target: String,
        hints: List<String> = emptyList(),
        onStatus: ((String) -> Unit)? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        val clean = text.trim()
        if (clean.isEmpty()) return@withContext Result.success("")
        val to = mlKitCode(target)
            ?: return@withContext Result.failure(IOException("Offline model not supported for $target"))
        val src = if (from == "auto") detectSource(clean, to, hints) else (mlKitCode(from) ?: detectSource(clean, to, hints))
        if (src == to) return@withContext Result.success(EnglishVariants.apply(clean, target))

        runCatching {
            val key = "$src->$to"
            val client = clients.getOrPut(key) {
                Translation.getClient(
                    TranslatorOptions.Builder()
                        .setSourceLanguage(src)
                        .setTargetLanguage(to)
                        .build()
                )
            }
            val downloaded = downloadedModels()
            if (src !in downloaded || to !in downloaded) {
                onStatus?.invoke("Downloading offline pack…")
            }
            val conditions = DownloadConditions.Builder().build()
            client.downloadModelIfNeeded(conditions).awaitResult()
            val translated = client.translate(clean).awaitResult().trim()
            if (translated.isEmpty()) throw IOException("Empty offline translation")
            EnglishVariants.apply(translated, target)
        }
    }
}
