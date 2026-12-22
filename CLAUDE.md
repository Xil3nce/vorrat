# CLAUDE.md – Vorrat

## Techstack
Kotlin 2.4 · AGP 9.5 (eingebautes Kotlin, kein `kotlin-android`-Plugin) · Gradle 9.9 · Compose (BOM) + Material 3 ·
Navigation Compose (typsichere `@Serializable`-Routen) · Hilt (KSP) · Room 2.8 (Schema in `app/schemas`) ·
DataStore · WorkManager (HiltWorker) · CameraX + ML Kit Barcode · Retrofit/OkHttp + kotlinx.serialization · Coil 3 ·
Firebase (BoM, Auth anonym + Firestore, Plugin `com.google.gms.google-services`).
minSdk 34 (Melinas Handy: Android 14), compile/targetSdk 37. Versionen nur in `gradle/libs.versions.toml`.

## Befehle
```bash
./gradlew assembleDebug        # bauen
./gradlew testDebugUnitTest    # alle Tests (JVM + Robolectric, sdk=34 in src/test/resources)
./gradlew lintDebug            # Lint (soll "No issues found" bleiben)
```
SDK-Pfad steht in `local.properties`, Firebase-Konfiguration in `app/google-services.json` (beide nicht eingecheckt).
`firestore.rules` wird in der Firebase-Konsole eingefügt (Projekt `frelina-vorrat-app`).

## Architektur (Sync)
- Gemeinsamer Haushalt über Firestore; **Room ist Lesemodell** (UI, Suche, ReminderWorker lesen nur Room).
- Schreiben: Repository → Room sofort, dann `RemoteWriter` → `RemoteStore` (Firestore puffert offline).
  Ohne Haushalt (vor dem Onboarding) schreibt `RemoteWriter` nichts.
- Lesen aus Firestore: `SyncManager` (Snapshot-Listener je Sammlung) → `SyncApplier` (Upsert/Delete in einer
  Transaktion, stellt Datensätze mit fehlenden Eltern zurück).
- Firebase nur über `RemoteStore` ansprechen (Tests nutzen `FakeRemoteStore`); Firestore-Feldnamen nur in
  `RemoteMapper`. Neue Sammlung → `RemoteCollection`, `RemoteMapper`, `SyncApplier` und `firestore.rules`.
- IDs sind String-UUIDs (`newId()`); keine UNIQUE-Indizes in Room (Eindeutigkeit im Repository/Formular).
- Anzahl ± nur über `StockRepository.changeQuantity` (FieldValue.increment; 0 → Dokument löschen).
- `purchases` (Einkauf, `PurchaseDraftStore`) und `shoppingAliases` (gemerkte Listennamen, `ShoppingAliasStore`) sind
  Haushaltsdaten (Room v12, nur `DATA`, nicht `BULK`/Backup); letzte Änderung gewinnt. Alias-Doc-ID = URL-kodierter
  Schlüssel. Bilder der Artikel gehen als `images/{name}` hoch (Cache-Bild wird beim Speichern in den `ImageStore` kopiert).
- Ersatzkauf ("+ Bestand", `PurchaseLogic.replaceChecked`, `PurchaseDraft.replacedProductId`): steht als Alias mit dem
  Schlüssel `ersatz:<Produkt>:<Ersatz>` in `shoppingAliases`; `ShoppingLogic.shortages` zählt den Bestand des Ersatzes mit.
- `categoryRules` (gelernte Zuordnung Kategorie → Zutatengruppe, `CategoryRuleStore`, Room v14) wie `shoppingAliases`:
  nur `DATA`, Doc-ID = URL-kodierter Schlüssel. Reihenfolge der Gruppe: manuell > Regel > `OffCategoryMapping` > Stichwörter.
  Seit 2.29 hat das Produktformular kein Gruppenfeld mehr: keine neuen Handwerte/Regeln, Altdaten wirken weiter
  (Regeln in den Einstellungen nur noch löschbar, Abschnitt ohne Regeln ausgeblendet).
  `products.categoryTags` = alle "en:"-Tags von OFF (nur gültig, wenn der letzte Tag = `category`);
  Altbestand füllt `CategoryTagsBackfillWorker` einmal pro Produkt nach.
- Pro Gerät: OFF-Cache, Erinnerungs-Einstellungen, Haushaltszuordnung (`HouseholdStore`), eigener Name im Verlauf.
- Verlauf (`history`): `StockRepository` protokolliert über `HistoryRecorder` (Tests ohne Verlauf: `HistoryRecorder.NONE`).
  Hinweise ans andere Handy ohne Server: `SyncManager` → `HouseholdNotices`; im Hintergrund `HouseholdSyncWorker` (15 min).
  Der Verlauf ist nicht in `RemoteCollection.BULK` (kein Upload beim Anlegen, kein Ersetzen beim Backup-Import).
- Haushalt verwalten (`HouseholdRepository`): `leave`, `renewCode`, `removeMember` (erneuert immer auch den Code).
  Der aktuelle Code steht nach dem ersten Erneuern in `households/{hid}.code`; `SyncManager` übernimmt ihn und prüft
  per `dropIfRemoved`, ob das Handy entfernt wurde (nur bei eindeutiger Server-Antwort). Regeländerungen immer mit
  dem Firestore-Emulator prüfen und danach in der Firebase-Konsole veröffentlichen.
- Orts-Icons: `locations.icon` (Room v15) = Schlüssel aus `ui/components/LocationIcon.kt`, null = Standard. Schlüssel nie
  umbenennen; neues Icon = `ic_loc_*`-Drawable + Name in `strings.xml` + Eintrag im Enum (vor `STANDARD`).
- NFC: Chips enthalten `vorrat://entry/{id}` (`NfcLink`); maßgeblich ist die Chip-Kennung `nfcTagId` am Eintrag.

## Konventionen
- UI-Texte ausschließlich Deutsch in `res/values/strings.xml` (Plurals für Zahlen + Wörter); keine Hardcodes.
- Design: nur dunkel, "Glas"-Look (Mockup/Spezifikation in `docs/redesign-notizen.md`). Feste Palette zentral in
  `ui/theme/Theme.kt` (ColorScheme + `VorratTheme.colors` für Zusatzfarben); keine Hex-Werte in Screens.
  Bausteine in `ui/components/Glass.kt` (`GlassCard` statt `Card`, Ringe, Plaketten, Ablaufbalken).
- Fachlogik als reine Funktionen in `domain/` (testbar ohne Android); Repositories in `data/repo/`.
- Room-Änderung: `VorratDatabase.VERSION` erhöhen, Migration in `MIGRATIONS`, neues Schema-JSON committen,
  Backup-`schemaVersion`-Prüfung beachten.
- Externe Produktdaten nur über `ProductLookupSource` (derzeit nur Open Food Facts; User-Agent + Rate-Limit beachten).
- Bilder nur über `ImageStore` (Dateiname in DB, Datei in `filesDir/images`); Sync als `images/{dateiname}`
  (Base64-JPEG ≤ 1024 px, Ziel ≤ 200 KB) über `RemoteWriter`.
- Nie einchecken: `app/google-services.json`, Keystores, `keystore.properties`.
- Kleine, sprechende Commits auf Deutsch.
- OFF-Kontaktadresse (User-Agent): `OFF_CONTACT` in `app/build.gradle.kts`.
- Selbst-Update: `UpdateManager` fragt `releases/latest` von `UPDATE_REPO` ab (Tag `vX.Y.Z`, APK-Asset).
  Release nur mit `scripts/publish-release.ps1`; vorher `versionCode` +1 und `versionName` erhöhen.
  Release-Notizen als Aufzählung ("- …") schreiben: `WhatsNewManager` zeigt sie nach dem Update einmal in der App.
- Papierkorb (`TrashStore`, JSON in `filesDir`, nur pro Gerät): `StockRepository.deleteEntry` und
  `RecipeRepository.delete` legen dort ab; nach 30 Tagen räumt `VorratApp` auf. Rezeptfotos im Papierkorb gelten als
  referenziert (`TrashStore.imagePaths`).
- Schnellkachel `tile/ScanTileService` öffnet `MainActivity` mit `OPEN_SCAN` → Scanner.
