package de.frelina.vorrat.data.purchase

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import de.frelina.vorrat.data.db.PurchaseDraftDao
import de.frelina.vorrat.data.db.PurchaseDraftEntity
import de.frelina.vorrat.data.db.newId
import de.frelina.vorrat.data.image.ImageStore
import de.frelina.vorrat.data.sync.RemoteMapper
import de.frelina.vorrat.data.sync.RemoteWriter
import de.frelina.vorrat.domain.SimilarProduct
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Ein beim Einkauf ("+ Bestand"-Scan) erfasster, noch nicht übernommener Artikel. Alle Eingaben als Text wie im
 * Formular, damit unvollständige Angaben gespeichert und später ergänzt werden können.
 * [id] wird beim Übernehmen die ID des Bestandseintrags (NFC-Chips können so schon vorher beschrieben werden).
 */
@Serializable
data class PurchaseDraft(
    val id: String = newId(),
    val barcode: String? = null,
    /** Lokal bekanntes Produkt; null = neues Produkt aus den Feldern unten. */
    val productId: String? = null,
    val name: String = "",
    val brand: String = "",
    val category: String = "",
    /** OFF-Kategorie-Tags (siehe ProductEntity.categoryTags), solange sie zur [category] passen. */
    val categoryTags: String? = null,
    val packageSize: String = "",
    val unitId: String? = null,
    val imagePath: String? = null,
    /** Bild stammt aus dem OFF-Cache und wird beim Übernehmen kopiert. */
    val imageFromCache: Boolean = false,
    val fromOff: Boolean = false,
    val minStock: String = "",
    val ingredientGroup: String? = null,
    val locationId: String? = null,
    val level: String = "",
    val shelf: String = "",
    /** Ablaufdatum im Formularformat (TT.MM.JJJJ), leer = keins. */
    val expiry: String = "",
    val quantity: String = "1",
    val quantityTypeId: String? = null,
    val note: String = "",
    val frozen: Boolean = false,
    val frozenAt: String = "",
    val nfcTagId: String? = null,
    /** Vom Nutzer im Formular geprüft/ergänzt. */
    val edited: Boolean = false,
    /**
     * Im Einkaufsmodus abgehakt: Schlüssel des Eintrags der Einkaufsliste ("s-<Produkt>" unter Mindestbestand,
     * "i-<Listeneintrag>" manuell). null = per Scan erfasst.
     */
    val shoppingKey: String? = null,
    /** Name des Listeneintrags (bei "i-…"-Schlüsseln), um ihn beim Übernehmen dem Produkt zuzuordnen. */
    val shoppingName: String? = null,
    /** Produkt, das ursprünglich auf der Einkaufsliste stand und beim Scan durch dieses hier ersetzt wurde. */
    val replacedProductId: String? = null,
    /** Wie oft ein abgehakter Artikel danach gescannt wurde (0 = nur abgehakt, noch ohne Scan-Angaben). */
    val scans: Int = 0,
    /** Anlegezeit (ms), bestimmt die Reihenfolge; 0 = noch nicht gespeichert. */
    val createdAt: Long = 0,
)

/** JSON-Umwandlung der Artikel (Spalte `data` in Room, Feld `data` in Firestore). */
object PurchaseDraftCodec {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    fun encode(draft: PurchaseDraft): String = json.encodeToString(draft)

    fun decode(data: String): PurchaseDraft? = runCatching { json.decodeFromString<PurchaseDraft>(data) }.getOrNull()
}

/**
 * Einkaufsliste des Mehrfachscans – gemeinsam im Haushalt: Room ([PurchaseDraftDao]) und Firestore ([RemoteWriter]).
 * Die Reihenfolge ergibt sich aus [PurchaseDraft.createdAt]. [legacyFile]: bisherige JSON-Datei pro Gerät, die beim
 * ersten Zugriff übernommen, hochgeladen und gelöscht wird.
 */
@Singleton
class PurchaseDraftStore(
    private val dao: PurchaseDraftDao,
    private val remote: RemoteWriter,
    private val imageStore: ImageStore,
    private val legacyFile: File? = null,
) {

    @Inject
    constructor(
        dao: PurchaseDraftDao,
        remote: RemoteWriter,
        imageStore: ImageStore,
        @ApplicationContext context: Context,
    ) : this(dao, remote, imageStore, File(context.filesDir, FILE_NAME))

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val mutex = Mutex()
    private var imported = false

    val drafts: Flow<List<PurchaseDraft>> = dao.observeAll().onStart { ensureImported() }.map { it.toDrafts() }

    suspend fun all(): List<PurchaseDraft> = mutex.withLock { loadLocked() }

    suspend fun get(id: String): PurchaseDraft? = all().firstOrNull { it.id == id }

    /**
     * Gescannten Artikel hinzufügen. Gleicher Barcode mit gleichem Ablaufdatum und Ort (und noch nicht bearbeitet)
     * erhöht nur die Anzahl des vorhandenen Artikels. [linkTo]: im Scanner gewählter
     * Artikel der Liste, den der Scan ergänzt (nur mit Namen abgehakt) oder ersetzt (anderes Produkt). Liefert den
     * betroffenen Artikel.
     */
    suspend fun addScanned(draft: PurchaseDraft, linkTo: String? = null): PurchaseDraft = modify { list ->
        // Im Einkaufsmodus abgehakt und jetzt zum ersten Mal gescannt: Artikel ergänzen statt verdoppeln.
        val chosen = linkTo?.let { id -> list.indexOfFirst { it.id == id && it.scans == 0 } } ?: -1
        val checked = if (chosen >= 0) chosen else PurchaseLogic.checkedIndex(list, draft)
        val index = if (checked >= 0) checked else PurchaseLogic.twinIndex(list, draft)
        if (index < 0) {
            (list + draft) to draft
        } else {
            val merged = when {
                chosen >= 0 && PurchaseLogic.isKnown(list[index]) -> PurchaseLogic.replaceChecked(list[index], draft)
                checked >= 0 -> PurchaseLogic.fillChecked(list[index], draft)
                else -> PurchaseLogic.increment(list[index])
            }
            list.toMutableList().also { it[index] = merged } to merged
        }
    }

    /**
     * Eintrag der Einkaufsliste im Einkaufsmodus abhaken: Artikel anlegen, falls für diesen Eintrag noch keiner da ist
     * (doppeltes Antippen). Liefert true, wenn er neu angelegt wurde.
     */
    suspend fun addChecked(draft: PurchaseDraft): Boolean = modify { list ->
        if (draft.shoppingKey == null || list.any { it.shoppingKey == draft.shoppingKey }) list to false
        else (list + draft) to true
    }

    suspend fun update(draft: PurchaseDraft) = modify { list ->
        list.map { if (it.id == draft.id) draft else it } to Unit
    }

    suspend fun remove(id: String): PurchaseDraft? = modify { list ->
        list.filterNot { it.id == id } to list.firstOrNull { it.id == id }
    }

    /** Artikel wieder einfügen (Rückgängig); [PurchaseDraft.createdAt] bleibt, damit er an alter Stelle erscheint. */
    suspend fun restore(draft: PurchaseDraft, index: Int) = modify { list ->
        if (list.any { it.id == draft.id }) list to Unit
        else list.toMutableList().also { it.add(index.coerceIn(0, it.size), draft) } to Unit
    }

    suspend fun clear() = modify { emptyList<PurchaseDraft>() to Unit }

    /** Bilder, die von Artikeln verwendet werden (dürfen beim Aufräumen nicht gelöscht werden). */
    suspend fun imagePaths(): Set<String> = all().mapNotNull { it.imagePath }.toSet()

    private fun List<PurchaseDraftEntity>.toDrafts(): List<PurchaseDraft> =
        mapNotNull { e -> PurchaseDraftCodec.decode(e.data)?.copy(id = e.id, createdAt = e.createdAt) }

    private suspend fun ensureImported() {
        if (!imported) mutex.withLock { importLegacyLocked() }
    }

    private suspend fun loadLocked(): List<PurchaseDraft> {
        importLegacyLocked()
        return dao.getAll().toDrafts()
    }

    /**
     * Ändert die Liste: Unterschiede zur gespeicherten Liste werden in Room geschrieben und an den Haushalt
     * gesendet. Neue Artikel bekommen einen [PurchaseDraft.createdAt] hinter allen vorhandenen; Bilder aus dem
     * OFF-Cache werden dabei in den [ImageStore] kopiert (sonst hätte das andere Handy sie nicht).
     */
    private suspend fun <T> modify(change: (List<PurchaseDraft>) -> Pair<List<PurchaseDraft>, T>): T = mutex.withLock {
        importLegacyLocked()
        val oldEntities = dao.getAll()
        val old = oldEntities.toDrafts()
        val (list, result) = change(old)
        val oldById = old.associateBy { it.id }
        var last = old.maxOfOrNull { it.createdAt } ?: 0L
        val prepared = list.map { d ->
            var draft = d
            if (draft.createdAt == 0L) {
                val known = oldById[draft.id]?.createdAt ?: 0L
                last = if (known != 0L) last else maxOf(System.currentTimeMillis(), last + 1)
                draft = draft.copy(createdAt = if (known != 0L) known else last)
            }
            if (draft.imageFromCache) {
                // Schlägt das Kopieren fehl (Datei weg), bleibt das Bild ohne Verweis.
                draft = draft.copy(imagePath = draft.imagePath?.let { imageStore.copy(it) }, imageFromCache = false)
            }
            draft
        }
        val newIds = prepared.map { it.id }.toSet()
        val removed = oldEntities.filter { it.id !in newIds }
        val oldEntityById = oldEntities.associateBy { it.id }
        val changed = prepared.mapNotNull { d ->
            val entity = PurchaseDraftEntity(d.id, d.createdAt, PurchaseDraftCodec.encode(d))
            entity.takeIf { it != oldEntityById[d.id] }
        }
        removed.forEach { dao.deleteById(it.id) }
        if (changed.isNotEmpty()) dao.upsertAll(changed)
        removed.forEach { remote.deletePurchase(it.id) }
        changed.forEach { remote.putPurchase(it, previousImage = oldEntityById[it.id]?.let(RemoteMapper::purchaseImage)) }
        result
    }

    /** Einmalig: Datei der früheren Version (nur dieses Gerät) in Room übernehmen, hochladen und löschen. */
    private suspend fun importLegacyLocked() {
        if (imported) return
        val file = legacyFile
        if (file != null) {
            withContext(Dispatchers.IO) {
                if (file.exists()) {
                    val list = runCatching { json.decodeFromString<List<PurchaseDraft>>(file.readText()) }.getOrNull()
                    if (list != null) {
                        val base = System.currentTimeMillis()
                        val entities = list.mapIndexed { i, d ->
                            var draft = d.copy(createdAt = base + i)
                            // Wie in [modify]: Cache-Bild kopieren, sonst fehlt es dem anderen Handy bzw. verschwindet
                            // mit dem OFF-Cache.
                            if (draft.imageFromCache) {
                                draft = draft.copy(imagePath = draft.imagePath?.let { imageStore.copy(it) }, imageFromCache = false)
                            }
                            PurchaseDraftEntity(draft.id, draft.createdAt, PurchaseDraftCodec.encode(draft))
                        }
                        if (entities.isNotEmpty()) dao.upsertAll(entities)
                        entities.forEach { remote.putPurchase(it) }
                    }
                    file.delete()
                }
            }
        }
        imported = true
    }

    companion object {
        const val FILE_NAME = "purchase_drafts.json"
    }
}

/** Reine Regeln für die Einkaufsliste des Mehrfachscans. */
object PurchaseLogic {
    /** Index eines unbearbeiteten Artikels mit gleichem Barcode, Ablaufdatum, Ort, Ebene und Fach, sonst -1. */
    fun twinIndex(list: List<PurchaseDraft>, scanned: PurchaseDraft): Int {
        val barcode = scanned.barcode ?: return -1
        return list.indexOfFirst {
            !it.edited && it.barcode == barcode && it.expiry == scanned.expiry && it.locationId == scanned.locationId &&
                it.level == scanned.level && it.shelf == scanned.shelf
        }
    }

    /** Gespeicherter Ort für neue Artikel, nur wenn es ihn noch gibt (gelöschter Ort → kein Ort). */
    fun resolveLocation(savedId: String?, existingIds: Collection<String>): String? =
        savedId?.takeIf { it in existingIds }

    /**
     * Gespeicherte Ebene bzw. gespeichertes Fach, nur wenn der Ort so viele hat ([max] = Anzahl Ebenen/Fächer des
     * Orts; null = Ort ohne Ebenen/Fächer).
     */
    fun resolveSlot(saved: Int?, max: Int?): Int? = saved?.takeIf { max != null && it in 1..max }

    /**
     * Weiterer Scan desselben Artikels: Anzahl + 1. Bei einem abgehakten Artikel zählt die Anzahl von der
     * Einkaufsliste, bis mehr Packungen gescannt wurden ("2×" abgehakt: zwei Scans bleiben 2, der dritte ergibt 3).
     */
    fun increment(draft: PurchaseDraft): PurchaseDraft {
        val n = draft.quantity.trim().toIntOrNull() ?: 0
        if (draft.shoppingKey != null && draft.scans > 0) {
            val scans = draft.scans + 1
            return draft.copy(scans = scans, quantity = maxOf(n, scans).coerceAtMost(MAX_QUANTITY).toString())
        }
        return draft.copy(quantity = (n + 1).coerceAtMost(MAX_QUANTITY).toString())
    }

    /**
     * Index eines im Einkaufsmodus abgehakten, noch nicht gescannten oder bearbeiteten Artikels zum gescannten
     * Produkt (gleiches Produkt oder gleicher Barcode), sonst -1.
     */
    fun checkedIndex(list: List<PurchaseDraft>, scanned: PurchaseDraft): Int = list.indexOfFirst {
        it.shoppingKey != null && it.scans == 0 && !it.edited &&
            ((it.productId != null && it.productId == scanned.productId) || (it.barcode != null && it.barcode == scanned.barcode))
    }

    /**
     * Abgehakten Artikel mit den Angaben des Scans ergänzen (Barcode, Produktdaten, Ablaufdatum, Ort);
     * ID, Bezug zur Einkaufsliste und die Anzahl von der Liste bleiben.
     */
    fun fillChecked(checked: PurchaseDraft, scanned: PurchaseDraft): PurchaseDraft = scanned.copy(
        id = checked.id,
        shoppingKey = checked.shoppingKey,
        shoppingName = checked.shoppingName,
        scans = 1,
        createdAt = checked.createdAt,
        quantity = checked.quantity,
        productId = scanned.productId ?: checked.productId,
        name = scanned.name.ifBlank { checked.name },
        quantityTypeId = scanned.quantityTypeId ?: checked.quantityTypeId,
    )

    /** Steht hinter dem Artikel schon ein bestimmtes Produkt (sonst nur ein Name von der Einkaufsliste)? */
    fun isKnown(draft: PurchaseDraft): Boolean = draft.productId != null || draft.barcode != null

    /**
     * Abgehakten Artikel durch ein anderes gescanntes Produkt ersetzen ("Meggle Streichzart" → "Streichzart" von Ja!).
     * Alle Produktangaben kommen vom Scan, nichts wird vermischt; das bisherige Produkt selbst bleibt unberührt.
     * Von der Zeile bleiben ID, Reihenfolge, Bezug zur Einkaufsliste und Anzahl, der Platz nur, wenn der Scan keinen hat.
     */
    fun replaceChecked(checked: PurchaseDraft, scanned: PurchaseDraft): PurchaseDraft {
        val keepPlace = scanned.locationId == null
        return scanned.copy(
            id = checked.id,
            shoppingKey = checked.shoppingKey,
            shoppingName = checked.shoppingName,
            replacedProductId = checked.productId,
            scans = 1,
            createdAt = checked.createdAt,
            quantity = checked.quantity,
            quantityTypeId = scanned.quantityTypeId ?: checked.quantityTypeId,
            locationId = if (keepPlace) checked.locationId else scanned.locationId,
            level = if (keepPlace) checked.level else scanned.level,
            shelf = if (keepPlace) checked.shelf else scanned.shelf,
        )
    }

    /**
     * Artikel der Scan-Liste, zu denen ein Scan gehören könnte – leer, wenn er ohnehin einem abgehakten Artikel
     * zugeordnet wird. Zuerst ähnliche Produkte ([replaceCandidates], werden ersetzt), dann nur mit Namen abgehakte
     * Artikel (Freitext der Einkaufsliste, werden ergänzt), dort passende Namen zuerst.
     */
    fun linkCandidates(list: List<PurchaseDraft>, scanned: PurchaseDraft): List<PurchaseDraft> {
        if (checkedIndex(list, scanned) >= 0) return emptyList()
        val name = scanned.name.trim().lowercase()
        val nameOnly = list.filter { it.shoppingKey != null && it.scans == 0 && !isKnown(it) }
            .sortedByDescending { c ->
                val n = c.name.trim().lowercase()
                n.isNotEmpty() && name.isNotEmpty() && (name.contains(n) || n.contains(name))
            }
        return replaceCandidates(list, scanned) + nameOnly
    }

    /**
     * Abgehakte, noch nicht gescannte oder bearbeitete Artikel mit einem anderen Produkt derselben Art. Leer, wenn das
     * gescannte Produkt schon auf der Liste steht (weitere Packung: keine erneute Nachfrage).
     */
    private fun replaceCandidates(list: List<PurchaseDraft>, scanned: PurchaseDraft): List<PurchaseDraft> {
        val alreadyListed = list.any {
            (it.barcode != null && it.barcode == scanned.barcode) || (it.productId != null && it.productId == scanned.productId)
        }
        if (alreadyListed) return emptyList()
        return list.filter {
            it.shoppingKey != null && it.scans == 0 && !it.edited && isKnown(it) &&
                SimilarProduct.isSimilar(traits(it), traits(scanned))
        }
    }

    private fun traits(d: PurchaseDraft) = SimilarProduct.Traits(d.name, d.brand, d.category, d.categoryTags)

    /**
     * Artikel, die zum Eintrag [key] der Einkaufsliste gehören: dort abgehakt, dasselbe Produkt gescannt oder das
     * Produkt durch ein anderes ersetzt.
     */
    fun forShoppingEntry(list: List<PurchaseDraft>, key: String, productId: String?): List<PurchaseDraft> =
        list.filter {
            it.shoppingKey == key || (productId != null && (it.productId == productId || it.replacedProductId == productId))
        }

    private const val MAX_QUANTITY = 999
}
