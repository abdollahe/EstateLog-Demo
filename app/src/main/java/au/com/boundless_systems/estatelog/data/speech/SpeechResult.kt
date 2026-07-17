package au.com.boundless_systems.estatelog.data.speech

sealed class SpeechResult {
    data class Success(val text: String) : SpeechResult()
    data class Error(
        val code: Int,
        val message: String
    ) : SpeechResult()
}