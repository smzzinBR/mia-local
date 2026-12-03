package com.mia.hybrid.runtime

import kotlinx.coroutines.flow.Flow

interface LocalInferenceRuntime {
    val isAvailable: Boolean
    suspend fun validateModel(absolutePath: String)
    suspend fun loadModel(absolutePath: String)
    fun sendUserPrompt(prompt: String): Flow<String>
    suspend fun destroy()
}
