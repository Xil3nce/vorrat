package de.frelina.vorrat.data.repo

import de.frelina.vorrat.data.db.CategoryRuleDao
import de.frelina.vorrat.data.db.CategoryRuleEntity
import de.frelina.vorrat.data.sync.RemoteMapper
import de.frelina.vorrat.data.sync.RemoteWriter
import de.frelina.vorrat.data.db.StockItem
import de.frelina.vorrat.domain.CategoryRules
import de.frelina.vorrat.domain.PantryEntry
import de.frelina.vorrat.domain.toPantryEntry
import de.frelina.vorrat.domain.IngredientGroups
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gelernte Zuordnungen Kategorie → Zutatengruppe im Haushalt (Room + Firestore `categoryRules`, letzte Änderung
 * gewinnt). Gelernt wird, wenn der Nutzer im Produktformular eine Gruppe von Hand wählt ([learn]); die Wahl
 * "automatisch" entfernt die Regel wieder ([forget]). Schlüssel siehe [CategoryRules.key].
 */
@Singleton
class CategoryRuleStore @Inject constructor(
    private val dao: CategoryRuleDao,
    private val remote: RemoteWriter,
) {
    /** Schlüssel → Gruppen-ID. */
    val rules: Flow<Map<String, String>> = dao.observeAll().map { list -> list.associate { it.key to it.groupId } }

    /** Regeln samt Zeitstempel, nach Schlüssel sortiert (für die Einstellungen). */
    val entries: Flow<List<CategoryRuleEntity>> = dao.observeAll().map { list -> list.sortedBy { it.key } }

    /** Bestand als Rezeptabgleich-Einträge, mit den gelernten Regeln für die automatische Gruppe. */
    fun observePantry(items: Flow<List<StockItem>>): Flow<List<PantryEntry>> =
        combine(items, rules) { list, r -> list.map { it.toPantryEntry(r) } }

    suspend fun all(): Map<String, String> = dao.getAll().associate { it.key to it.groupId }

    /** Für Produkte der [category] künftig [groupId] annehmen. Unbekannte Gruppen und leere Kategorien zählen nicht. */
    suspend fun learn(category: String?, groupId: String?) {
        val key = CategoryRules.key(category) ?: return
        if (groupId == null || !IngredientGroups.isKnown(groupId) || !RemoteMapper.isValidAliasKey(key)) return
        if (dao.getAll().firstOrNull { it.key == key }?.groupId == groupId) return
        val entity = CategoryRuleEntity(key, groupId, System.currentTimeMillis())
        dao.upsert(entity)
        remote.putCategoryRule(entity)
    }

    /** Die Regel der [category] löschen – nur, wenn sie auf [previousGroupId] zeigt (sonst gehört sie jemand anderem). */
    suspend fun forget(category: String?, previousGroupId: String?) {
        val key = CategoryRules.key(category) ?: return
        val existing = dao.getAll().firstOrNull { it.key == key } ?: return
        if (existing.groupId != previousGroupId) return
        delete(key)
    }

    /** Regel löschen (Einstellungen). */
    suspend fun delete(key: String) {
        dao.deleteByKey(key)
        remote.deleteCategoryRule(key)
    }
}
