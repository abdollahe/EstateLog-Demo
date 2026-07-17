package au.com.boundless_systems.estatelog.data.speech

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.Locale

// data/speech/SpeechRepositoryImpl.kt
class SpeechRepositoryImpl(
    private val context: Context
) : SpeechRepository {

    private var speechRecognizer: SpeechRecognizer? = null

    override fun startListening(): Flow<SpeechResult> = callbackFlow {

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            trySend(
                SpeechResult.Error(
                    code = -1,
                    message = "Speech recognition not available on this device"
                )
            )
            close()
            return@callbackFlow
        }

        speechRecognizer = SpeechRecognizer
            .createSpeechRecognizer(context)

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE,
                    Locale.getDefault()
                )
            }

        speechRecognizer?.setRecognitionListener(
            object : RecognitionListener {

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION
                    )
                    matches?.firstOrNull()?.let {
                        trySend(SpeechResult.Success(it))
                    }
                    close()
                }

                override fun onError(error: Int) {
                    Log.e("EstateLog", "Speech error code: $error")
                    // Send error as a value — flow completes cleanly
                    trySend(
                        SpeechResult.Error(
                            code = error,
                            message = when (error) {
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                                    "Microphone permission not granted — please enable in Settings"
                                SpeechRecognizer.ERROR_NO_MATCH ->
                                    "No speech detected — please try again"
                                SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                                    "Listening timed out — please try again"
                                SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                                    "Voice recogniser is busy — please try again"
                                SpeechRecognizer.ERROR_NETWORK ->
                                    "Network error — please check connection"
                                else ->
                                    "Voice recognition error ($error)"
                            }
                        )
                    )
                    close() // closes cleanly — no exception
                }

                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(results: Bundle?) {}
                override fun onEvent(type: Int, params: Bundle?) {}
            }
        )

        speechRecognizer?.startListening(intent)
        awaitClose { speechRecognizer?.destroy() }
    }

    override fun stopListening() {
        speechRecognizer?.stopListening()
    }
}