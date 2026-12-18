package de.frelina.vorrat.data.repo

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import de.frelina.vorrat.domain.ShoppingLogic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gemerkte Namen von Freitext-Einträgen der Einkaufsliste → Produkt, als das sie gekauft wurden ("Milch" →
 * "Weihenstephan H-Milch"). Damit wird derselbe Freitext beim nächsten Mal gleich mit dem Produkt verknüpft.
 * Nur pro Gerät (kein Sync), als JSON-Datei; Schlüssel siehe [ShoppingLogic.aliasKey].
 */
@Singleton
class ShoppingAliasStore(private val file: File) {

    @Inject
    constructor(@ApplicationContext context: Context) : this(File(context.filesDir, FILE_NAME))

    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private val state = MutableStateFlow<Map<String, String>?>(null)

    val aliases: Flow<Map<String, String>> = state.onStart { ensureLoaded() }.filterNotNull()

    suspend fun all(): Map<String, String> = mutex.withLock { loadLocked() }

    /** [name] künftig dem Produkt [productId] zuordnen (überschreibt eine frühere Zuordnung). */
    suspend fun remember(name: String, productId: String) {
        val key = ShoppingLogic.aliasKey(name) ?: return
        mutex.withLock {
            val map = loadLocked()
            if (map[key] == productId) return
            val updated = map + (key to productId)
            save(updated)
            state.value = updated
        }
    }

    private suspend fun ensureLoaded() {
        if (state.value == null) mutex.withLock { loadLocked() }
    }

    private suspend fun loadLocked(): Map<String, String> {
        state.value?.let { return it }
        val map = withContext(Dispatchers.IO) {
            runCatching { if (file.exists()) json.decodeFromString<Map<String, String>>(file.readText()) else emptyMap() }
                .getOrDefault(emptyMap())
        }
        state.value = map
        return map
    }

    private suspend fun save(map: Map<String, String>) = withContext(Dispatchers.IO) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(json.encodeToString(map))
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }

    companion object {
        const val FILE_NAME = "shopping_aliases.json"
    }
}
