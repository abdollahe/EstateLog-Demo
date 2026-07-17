package au.com.boundless_systems.estatelog.data.speech

import kotlinx.coroutines.flow.Flow

interface SpeechRepository {
    fun startListening(): Flow<SpeechResult>
    fun stopListening()
}