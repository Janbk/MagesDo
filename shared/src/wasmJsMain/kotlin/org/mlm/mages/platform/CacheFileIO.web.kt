package org.mlm.mages.platform

// The web build has no arbitrary filesystem access; the todo cache stays
// in-memory there (TodoViewModel falls back to TodoCache automatically).

actual suspend fun readTextFileOrNull(path: String): String? = null

actual suspend fun writeTextFile(path: String, content: String) {}

actual fun fileExists(path: String): Boolean = false
