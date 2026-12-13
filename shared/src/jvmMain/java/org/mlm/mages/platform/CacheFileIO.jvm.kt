package org.mlm.mages.platform

import java.io.File

actual suspend fun readTextFileOrNull(path: String): String? =
    runCatching { File(path).readText() }.getOrNull()

actual suspend fun writeTextFile(path: String, content: String) {
    val file = File(path)
    file.parentFile?.mkdirs()
    file.writeText(content)
}

actual fun fileExists(path: String): Boolean = File(path).exists()
