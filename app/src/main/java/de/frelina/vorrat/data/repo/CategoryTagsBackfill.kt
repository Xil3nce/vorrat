package de.frelina.vorrat.data.repo

import de.frelina.vorrat.data.db.LookupCacheDao
import de.frelina.vorrat.data.db.ProductDao
import de.frelina.vorrat.data.off.LookupResult
import de.frelina.vorrat.data.off.ProductLookupSource
import de.frelina.vorrat.data.settings.SettingsRepository
import de.frelina.vorrat.data.sync.RemoteWriter
import de.frelina.vorrat.domain.CategoryResolver
import de.frelina.vorrat.domain.CategoryTagsBackfillLogic
import kotlinx.coroutines.delay
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lädt für bestehende Produkte mit Barcode, aber ohne [de.frelina.vorrat.data.db.ProductEntity.categoryTags], die
 * OFF-Kategorie-Tags nach (einmal pro Produkt). Läuft auch ohne Haushalt (Room ist das Lesemodell; der
 * [RemoteWriter] schreibt dann nichts, ein späterer Upload enthält die Tags).
 *
 * Geschrieben wird nur über Room + [RemoteWriter.putProduct]; es entsteht kein Verlauf-Eintrag (nur
 * [de.frelina.vorrat.data.repo.StockRepository] protokolliert), also auch kein Hinweis auf dem anderen Handy.
 * Wurden Produkte ohne Ergebnis (nicht gefunden, keine Tags, Kategorie vom Nutzer geändert) versucht, merkt sich
 * das Gerät sie ([SettingsRepository.addCategoryTagsTried]) und fragt nicht erneut. Netzwerkfehler → [Outcome.RETRY].
 */
@Singleton
class CategoryTagsBackfill @Inject constructor(
    private val productDao: ProductDao,
    private val cacheDao: LookupCacheDao,
    private val source: ProductLookupSource,
    private val remote: RemoteWriter,
    private val settings: SettingsRepository,
) {
    enum class Outcome { DONE, RETRY }

    /** Pause zwischen zwei OFF-Abfragen (die Quelle erlaubt 15 pro Minute); in Tests auf 0 setzen. */
    var throttleMs: Long = THROTTLE_MS

    suspend fun run(maxLookups: Int = MAX_LOOKUPS_PER_RUN): Outcome {
        val tried = settings.categoryTagsTried()
        val candidates = productDao.getAll().filter {
            !it.barcode.isNullOrBlank() && it.categoryTags == null && it.id !in tried
        }
        var lookups = 0
        for (candidate in candidates) {
            val barcode = candidate.barcode!!.trim()
            var tags = cacheDao.get(barcode)?.takeIf { it.found }?.categoryTags
            if (tags == null) {
                if (lookups >= maxLookups) return Outcome.RETRY
                if (lookups > 0) delay(throttleMs)
                lookups++
                when (val result = source.lookup(barcode)) {
                    is LookupResult.Failed -> return Outcome.RETRY
                    LookupResult.NotFound -> {
                        settings.addCategoryTagsTried(listOf(candidate.id))
                        continue
                    }
                    is LookupResult.Found -> tags = result.product.categoryTags
                }
                if (tags != null) updateCache(barcode, tags)
            }
            apply(candidate.id, tags)
            settings.addCategoryTagsTried(listOf(candidate.id))
        }
        return Outcome.DONE
    }

    /** Produkt direkt vor dem Schreiben neu lesen: nur schreiben, wenn es noch keine Tags hat. */
    private suspend fun apply(productId: String, tags: String?) {
        val current = productDao.getById(productId) ?: return
        val updated = CategoryTagsBackfillLogic.apply(current, tags) ?: return
        productDao.update(updated)
        // previousImage = aktuelles Bild: das Bild wird nicht erneut hochgeladen.
        remote.putProduct(updated, previousImage = updated.imagePath)
    }

    private suspend fun updateCache(barcode: String, tags: String) {
        val row = cacheDao.get(barcode) ?: return
        if (!row.found || row.categoryTags != null) return
        val most = CategoryResolver.decodeTags(tags).lastOrNull() ?: return
        val category = row.category?.trim().orEmpty()
        if (category.isNotEmpty() && category != most) return
        cacheDao.upsert(row.copy(category = most, categoryTags = tags))
    }

    companion object {
        const val THROTTLE_MS = 4_500L
        const val MAX_LOOKUPS_PER_RUN = 60
    }
}
