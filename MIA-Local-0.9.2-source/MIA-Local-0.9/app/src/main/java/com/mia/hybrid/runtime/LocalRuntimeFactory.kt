package com.mia.hybrid.runtime

import android.os.Build
import dev.ffmpegkit.llama.Llama
import dev.ffmpegkit.llama.LlamaConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

/**
 * Single-APK GGUF runtime. The selected native library currently ships arm64-v8a only.
 * Generation is executed on-device; prompts and model weights remain on the device during inference.
 */
object LocalRuntimeFactory {
    fun create(): LocalInferenceRuntime = LlamaLocalRuntime()
}

private class LlamaLocalRuntime : LocalInferenceRuntime {
    private var generate: (suspend (String) -> String)? = null
    private var release: (suspend () -> Unit)? = null

    override val isAvailable: Boolean
        get() = Build.SUPPORTED_ABIS.any { it == "arm64-v8a" }

    override suspend fun validateModel(absolutePath: String) {
        check(isAvailable) {
            "A execução local desta versão requer um aparelho Android com arquitetura ARM64 (arm64-v8a)."
        }
        val file = File(absolutePath)
        require(file.isFile && file.length() > 4L) { "Arquivo GGUF não encontrado ou incompleto." }
        FileInputStream(file).use { input ->
            val magic = ByteArray(4)
            require(input.read(magic) == 4 && magic.contentEquals(byteArrayOf(0x47, 0x47, 0x55, 0x46))) {
                "O arquivo selecionado não possui cabeçalho GGUF válido."
            }
        }
    }

    override suspend fun loadModel(absolutePath: String) {
        validateModel(absolutePath)
        destroy()
        withContext(Dispatchers.IO) {
            val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
            val model = Llama.loadModel(
                modelPath = File(absolutePath).absolutePath,
                config = LlamaConfig(contextSize = 1536, threads = threads)
            )
            generate = { prompt ->
                Llama.complete(
                    model,
                    prompt = prompt,
                    systemPrompt = "Você é a MIA, uma assistente útil. Responda em português brasileiro quando adequado.",
                    maxTokens = 256
                ).text
            }
            release = { Llama.releaseModel(model) }
        }
    }

    override fun sendUserPrompt(prompt: String): Flow<String> = flow {
        val runner = generate ?: error("Carregue um modelo local antes de conversar.")
        // This library version returns a complete result, not token-by-token streaming.
        emit(withContext(Dispatchers.IO) { runner(prompt) })
    }

    override suspend fun destroy() {
        val releaseCurrent = release
        generate = null
        release = null
        if (releaseCurrent != null) {
            withContext(Dispatchers.IO) { releaseCurrent() }
        }
    }
}
