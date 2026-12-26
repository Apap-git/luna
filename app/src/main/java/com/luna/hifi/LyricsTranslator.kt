package com.luna.hifi

import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { continuation.resume(it) }
    addOnFailureListener { continuation.resumeWithException(it) }
    addOnCanceledListener { continuation.cancel() }
}

/** Перевод лирики на русский прямо на телефоне (ML Kit). Интернет нужен только для загрузки модели. */
object LyricsTranslator {
    suspend fun toRussian(lines: List<String>): Map<String, String> {
        val foreign = lines.filter(::needsTranslation).distinct()
        if (foreign.isEmpty()) return emptyMap()
        val identifier = LanguageIdentification.getClient()
        val tag = try {
            identifier.identifyLanguage(foreign.joinToString("\n")).await()
        } finally {
            identifier.close()
        }
        val source = TranslateLanguage.fromLanguageTag(tag) ?: TranslateLanguage.ENGLISH
        if (source == TranslateLanguage.RUSSIAN) return emptyMap()
        val translator = Translation.getClient(
            TranslatorOptions.Builder()
                .setSourceLanguage(source)
                .setTargetLanguage(TranslateLanguage.RUSSIAN)
                .build()
        )
        try {
            withTimeoutOrNull(120_000L) {
                translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
                true
            } ?: error("Модель перевода не скачалась")
            return foreign.associateWith { translator.translate(it).await() }
        } finally {
            translator.close()
        }
    }
}
