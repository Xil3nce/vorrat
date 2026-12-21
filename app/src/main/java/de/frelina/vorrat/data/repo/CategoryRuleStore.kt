package de.frelina.vorrat.data.repo

import de.frelina.vorrat.data.db.CategoryRuleDao
import de.frelina.vorrat.data.db.CategoryRuleEntity
import de.frelina.vorrat.data.sync.RemoteWriter
import de.frelina.vorrat.data.db.StockItem
import de.frelina.vorrat.domain.PantryEntry
import de.frelina.vorrat.domain.toPantryEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gelernte Zuordnungen Kategorie → Zutatengruppe im Haushalt (Room + Firestore `categoryRules`, letzte Änderung
 * gewinnt). Sie stammen aus Versionen bis 2.28, in denen die Gruppe im Produktformular von Hand gewählt wurde;
 * neue entstehen nicht mehr. Bestehende wirken weiter im Rezeptabgleich und lassen sich in den Einstellungen löschen.
 * Schlüssel siehe `CategoryRules.key`.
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

    /** Regel löschen (Einstellungen). */
    suspend fun delete(key: String) {
        dao.deleteByKey(key)
        remote.deleteCategoryRule(key)
    }
}
