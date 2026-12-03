package com.mia.hybrid.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.os.StatFs
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipInputStream

/** Metadata for a locally imported GGUF model. The runtime is a separate native component. */
data class LocalModel(
    val id: String,
    val displayName: String,
    val fileName: String,
    val absolutePath: String,
    val sizeBytes: Long,
    val sha256: String,
    val importedAt: Long,
    val sourceName: String
)

class LocalModelStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("mia_local_models", Context.MODE_PRIVATE)
    private val modelDir = File(context.filesDir, "models").apply { mkdirs() }

    fun all(): List<LocalModel> {
        val raw = prefs.getString("items", "[]") ?: "[]"
        val array = JSONArray(raw)
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val path = item.optString("path")
                if (File(path).isFile) add(
                    LocalModel(
                        id = item.optString("id"),
                        displayName = item.optString("name"),
                        fileName = item.optString("file"),
                        absolutePath = path,
                        sizeBytes = item.optLong("size"),
                        sha256 = item.optString("sha256"),
                        importedAt = item.optLong("date"),
                        sourceName = item.optString("source")
                    )
                )
            }
        }
    }

    fun importModel(contextUri: Uri): LocalModel {
        val sourceName = queryDisplayName(contextUri) ?: "modelo_importado"
        val temporary = File(context.cacheDir, "mia_import_${UUID.randomUUID()}.part")
        try {
            val availableBeforeCopy = StatFs(context.filesDir.absolutePath).availableBytes
            require(availableBeforeCopy > 512L * 1024L * 1024L) { "Não há espaço livre suficiente para importar o arquivo." }
            context.contentResolver.openInputStream(contextUri)?.use { input ->
                FileOutputStream(temporary).use { output ->
                    val buffer = ByteArray(1024 * 1024)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= availableBeforeCopy - 256L * 1024L * 1024L) { "O arquivo é maior que o espaço disponível para importação." }
                        output.write(buffer, 0, count)
                    }
                }
            } ?: error("Não foi possível abrir o arquivo selecionado.")

            val extension = sourceName.substringAfterLast('.', "").lowercase()
            val selectedModel = when (extension) {
                "gguf" -> {
                    requireValidGguf(temporary)
                    temporary
                }
                "zip" -> extractSingleGguf(temporary)
                else -> error("Formato não suportado. Selecione um arquivo GGUF ou ZIP contendo um único GGUF.")
            }

            val baseName = sourceName.substringBeforeLast('.', "modelo_importado")
                .replace(Regex("[^A-Za-z0-9._-]"), "_").take(72).ifBlank { "modelo_importado" }
            val destination = File(modelDir, "${UUID.randomUUID()}_${baseName}.gguf")
            if (selectedModel != temporary) {
                if (!selectedModel.renameTo(destination)) {
                    selectedModel.copyTo(destination, overwrite = false)
                    selectedModel.delete()
                }
            } else {
                temporary.copyTo(destination, overwrite = false)
            }
            requireValidGguf(destination)

            val item = LocalModel(
                id = UUID.randomUUID().toString(),
                displayName = baseName.take(60),
                fileName = destination.name,
                absolutePath = destination.absolutePath,
                sizeBytes = destination.length(),
                sha256 = sha256(destination),
                importedAt = System.currentTimeMillis(),
                sourceName = sourceName
            )
            save(all() + item)
            return item
        } finally {
            temporary.delete()
        }
    }


    fun importDownloaded(file: File): LocalModel {
        require(file.isFile && file.length() >= 4) { "Download incompleto ou arquivo não encontrado." }
        requireValidGguf(file)
        val baseName = file.nameWithoutExtension
            .replace(Regex("[^A-Za-z0-9._-]"), "_").take(72).ifBlank { "modelo_catalogo" }
        val destination = File(modelDir, "${UUID.randomUUID()}_${baseName}.gguf")
        file.copyTo(destination, overwrite = false)
        val item = LocalModel(
            id = UUID.randomUUID().toString(),
            displayName = baseName.take(60),
            fileName = destination.name,
            absolutePath = destination.absolutePath,
            sizeBytes = destination.length(),
            sha256 = sha256(destination),
            importedAt = System.currentTimeMillis(),
            sourceName = "Catálogo MIA • ${file.name}"
        )
        save(all() + item)
        return item
    }

    fun verifyIntegrity(model: LocalModel): Boolean {
        val file = File(model.absolutePath)
        if (!file.isFile || file.length() != model.sizeBytes) return false
        return runCatching { sha256(file).equals(model.sha256, ignoreCase = true) }.getOrDefault(false)
    }

    fun delete(model: LocalModel) {
        File(model.absolutePath).delete()
        save(all().filterNot { it.id == model.id })
    }

    private fun extractSingleGguf(zipFile: File): File {
        val storage = StatFs(modelDir.absolutePath)
        val available = storage.availableBytes
        require(available > 512L * 1024L * 1024L) { "Não há espaço livre suficiente para importar o modelo." }
        val maxExpandedBytes = available - 256L * 1024L * 1024L
        val output = File(modelDir, "extract_${UUID.randomUUID()}.gguf.tmp")
        var found = 0
        var totalExpanded = 0L
        try {
            ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zip ->
                var entry = zip.nextEntry
                var entryCount = 0
                while (entry != null) {
                    entryCount++
                    require(entryCount <= 10000) { "O ZIP contém entradas demais para ser importado com segurança." }
                    val isGguf = !entry.isDirectory && entry.name.substringAfterLast('/').endsWith(".gguf", ignoreCase = true)
                    if (isGguf) {
                        found++
                        require(found == 1) { "Este ZIP contém vários GGUFs. Importe um único modelo por vez." }
                    }
                    val fileOut = if (isGguf) FileOutputStream(output) else null
                    try {
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val count = zip.read(buffer)
                            if (count <= 0) break
                            totalExpanded += count
                            require(totalExpanded <= maxExpandedBytes) {
                                "O conteúdo descompactado excede o limite seguro de espaço disponível."
                            }
                            fileOut?.write(buffer, 0, count)
                        }
                    } finally {
                        fileOut?.close()
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
            require(found == 1) { "Não encontrei um arquivo GGUF único dentro do ZIP." }
            requireValidGguf(output)
            return output
        } catch (error: Exception) {
            output.delete()
            throw error
        }
    }

    private fun requireValidGguf(file: File) {
        require(file.isFile && file.length() >= 4) { "O arquivo está vazio ou incompleto." }
        FileInputStream(file).use { input ->
            val magic = ByteArray(4)
            require(input.read(magic) == 4 && magic.contentEquals(byteArrayOf(0x47, 0x47, 0x55, 0x46))) {
                "O arquivo selecionado não possui cabeçalho GGUF válido."
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) return cursor.getString(0)
        }
        return uri.lastPathSegment
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun save(items: List<LocalModel>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(JSONObject().apply {
                put("id", item.id)
                put("name", item.displayName)
                put("file", item.fileName)
                put("path", item.absolutePath)
                put("size", item.sizeBytes)
                put("sha256", item.sha256)
                put("date", item.importedAt)
                put("source", item.sourceName)
            })
        }
        prefs.edit().putString("items", array.toString()).apply()
    }
}

fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> "%.1f GB".format(bytes / (1024.0 * 1024.0 * 1024.0))
    bytes >= 1024L * 1024L -> "%.0f MB".format(bytes / (1024.0 * 1024.0))
    else -> "$bytes bytes"
}
