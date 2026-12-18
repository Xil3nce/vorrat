package de.frelina.vorrat.data.repo

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import de.frelina.vorrat.data.db.ShoppingAliasDao
import de.frelina.vorrat.data.db.ShoppingAliasEntity
import de.frelina.vorrat.data.sync.RemoteWriter
import de.frelina.vorrat.domain.ShoppingLogic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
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
 * Gemeinsam im Haushalt (Room + Firestore); Schlüssel siehe [ShoppingLogic.aliasKey]. [legacyFile]: bisherige
 * JSON-Datei pro Gerät, die beim ersten Zugriff übernommen, hochgeladen und gelöscht wird.
 */
@Singleton
class ShoppingAliasStore(
    private val dao: ShoppingAliasDao,
    private val remote: RemoteWriter,
    private val legacyFile: File? = null,
) {

    @Inject
    constructor(dao: ShoppingAliasDao, remote: RemoteWriter, @ApplicationContext context: Context) :
        this(dao, remote, File(context.filesDir, FILE_NAME))

    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private var imported = false

    val aliases: Flow<Map<String, String>> =
        dao.observeAll().onStart { mutex.withLock { importLegacyLocked() } }.map { list -> list.associate { it.key to it.productId } }

    suspend fun all(): Map<String, String> = mutex.withLock {
        importLegacyLocked()
        dao.getAll().associate { it.key to it.productId }
    }

    /** [name] künftig dem Produkt [productId] zuordnen (überschreibt eine frühere Zuordnung). */
    suspend fun remember(name: String, productId: String) {
        val key = ShoppingLogic.aliasKey(name) ?: return
        mutex.withLock {
            importLegacyLocked()
            if (dao.getAll().firstOrNull { it.key == key }?.productId == productId) return
            val entity = ShoppingAliasEntity(key, productId, System.currentTimeMillis())
            dao.upsert(entity)
            remote.putAlias(entity.key, entity.productId, entity.updatedAt)
        }
    }

    /** Einmalig: Datei der früheren Version (nur dieses Gerät) in Room übernehmen, hochladen und löschen. */
    private suspend fun importLegacyLocked() {
        if (imported) return
        val file = legacyFile
        if (file != null) {
            withContext(Dispatchers.IO) {
                if (file.exists()) {
                    val map = runCatching { json.decodeFromString<Map<String, String>>(file.readText()) }.getOrNull()
                    if (map != null) {
                        val now = System.currentTimeMillis()
                        val entities = map.map { (key, productId) -> ShoppingAliasEntity(key, productId, now) }
                        if (entities.isNotEmpty()) dao.upsertAll(entities)
                        entities.forEach { remote.putAlias(it.key, it.productId, it.updatedAt) }
                    }
                    file.delete()
                }
            }
        }
        imported = true
    }

    companion object {
        const val FILE_NAME = "shopping_aliases.json"
    }
}
