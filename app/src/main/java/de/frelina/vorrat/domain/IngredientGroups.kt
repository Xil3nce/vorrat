package de.frelina.vorrat.domain

import java.text.Normalizer

/**
 * Zutatengruppe für den Rezeptabgleich (z. B. "pasta" = Nudeln). Produkte und Rezept-Zutaten werden denselben
 * Gruppen zugeordnet; so passt "Penne" im Vorrat zu "Nudeln" im Rezept.
 *
 * @param id stabile ID (englisch, wird synchronisiert und im Backup gespeichert – nie umbenennen)
 * @param label deutscher Anzeigename
 * @param basic Grundvorrat (Salz, Öl, Gewürze …): wird vorausgesetzt und nie als fehlend gewertet
 * @param nameKeywords deutsche Stichwörter für den Produktnamen
 * @param categoryKeywords englische Stichwörter für die Open-Food-Facts-Kategorie
 */
class IngredientGroup internal constructor(
    val id: String,
    val label: String,
    val basic: Boolean,
    internal val nameKeywords: List<String>,
    internal val categoryKeywords: List<String>,
)

/** Feste Liste der Zutatengruppen. */
object IngredientGroups {

    private fun g(id: String, label: String, names: String, cats: String = "", basic: Boolean = false) =
        IngredientGroup(
            id = id,
            label = label,
            basic = basic,
            nameKeywords = names.split(',').map(String::trim).filter(String::isNotEmpty),
            categoryKeywords = cats.split(',').map(String::trim).filter(String::isNotEmpty),
        )

    /**
     * Stichwort-Syntax: Normalisierung macht Groß-/Kleinschreibung und Umlaute egal (ä = ae, ß = ss, é = e).
     * Ein Stichwort trifft, wenn es am Wortanfang oder am Wortende steht (Wortende = Kopf eines deutschen
     * Kompositums: "Vollkornspaghetti"); Stichwörter unter 4 Buchstaben und solche mit "=" davor müssen
     * ein ganzes Wort sein.
     */
    val all: List<IngredientGroup> = listOf(
        g("pasta", "Nudeln",
            "nudel, nudeln, spaghetti, penne, fusilli, farfalle, tagliatelle, makkaroni, maccheroni, rigatoni, " +
                "spirelli, lasagne, pasta, linguine, fettuccine, bandnudel, hörnchennudel, " +
                "eiernudel, cannelloni, orecchiette, spiralen, gabelspaghetti, suppennudel, hartweizengrieß",
            "pasta, spaghetti, penne, macaroni, fusilli, tagliatelle, lasagne, egg noodle, egg pasta"),
        g("rice", "Reis", "reis, basmati, risotto, jasmin, parboiled, milchreis, langkornreis, rundkornreis",
            "rice"),
        g("potatoes", "Kartoffeln",
            "kartoffel, kartoffeln, pommes, kroketten, rösti, kartoffelpüree, püree, bratkartoffel, kloßteig",
            "potato, potatoes, french fries, fries, mashed potato"),
        g("minced_meat", "Hackfleisch", "hackfleisch, hack, gehacktes, =mett, hackbällchen, hackepeter, =tatar, hacksteak",
            "minced meat, ground beef, minced, ground meat, mince"),
        g("chicken", "Hähnchen / Geflügel",
            "hähnchen, hühnchen, huhn, hühner, chicken, geflügel, pute, putenbrust, puten, hähnchenschnitzel, " +
                "putenschnitzel, hähnchenbrust, entenbrust, ente",
            "chicken, poultry, turkey, duck"),
        g("pork", "Schwein", "schwein, schweinefleisch, schnitzel, kotelett, nacken, schweinebraten, bratwurstfleisch, " +
            "gyros, lende, schweinefilet", "pork"),
        g("beef", "Rind", "=rind, rinder, rindfleisch, rindsteak, gulasch, rouladen, rumpsteak, entrecote, hüftsteak, " +
            "suppenfleisch", "beef"),
        g("cream", "Sahne", "sahne, schlagsahne, kochsahne, cremefine, creme fine, rahm, schlagobers, kaffeesahne, " +
            "küchensahne", "cream, whipping cream, fresh cream, creams"),
        g("sour_cream", "Schmand / saure Sahne", "schmand, saure sahne, sauerrahm, saurer rahm, smetana",
            "sour cream, smetana"),
        g("creme_fraiche", "Crème fraîche", "creme fraiche, cremefraiche, fraiche", "creme fraiche, creme fraiche"),
        g("milk", "Milch", "milch, vollmilch, frischmilch, buttermilch, h-milch, haltbare milch, trinkmilch, " +
            "fettarme milch", "milk, milks, whole milk"),
        g("cheese", "Käse",
            "käse, gouda, edamer, emmentaler, cheddar, bergkäse, schnittkäse, reibekäse, raclette, gruyère, " +
                "tilsiter, camembert, =brie, appenzeller, maasdam, butterkäse, ziegenkäse, hartkäse, scheibenkäse, " +
                "gratinkäse, pizzakäse, burgerkäse, leerdammer",
            "cheese, cheeses, cheddar, gouda, emmental, camembert"),
        g("cream_cheese", "Frischkäse", "frischkäse, doppelrahmfrischkäse, philadelphia, hüttenkäse, körniger frischkäse",
            "cream cheese, cottage cheese, spreadable cheese"),
        g("mozzarella", "Mozzarella", "mozzarella, büffelmozzarella, burrata", "mozzarella, burrata"),
        g("parmesan", "Parmesan", "parmesan, grana padano, pecorino, parmigiano", "parmesan, parmigiano, grana padano, pecorino"),
        g("feta", "Feta / Hirtenkäse", "feta, hirtenkäse, schafskäse, salakis", "feta"),
        g("eggs", "Eier", "ei, eier, vollei, freilandeier, bio-eier, eigelb, eiweiß", "egg, eggs"),
        g("butter", "Butter", "butter, süßrahmbutter, butterschmalz, margarine, streichfett", "butter, butters, margarine"),
        g("yogurt", "Joghurt", "joghurt, jogurt, yoghurt, naturjoghurt, griechischer joghurt",
            "yogurt, yoghurt, yogurts, yoghurts, yogourt"),
        g("quark", "Quark / Skyr", "quark, magerquark, speisequark, skyr", "quark, skyr, fromage frais"),
        g("canned_tomatoes", "Dosentomaten",
            "dosentomaten, gehackte tomaten, passierte tomaten, stückige tomaten, tomatenstücke, pizzatomaten, " +
                "passata, geschälte tomaten, tomaten passiert",
            "canned tomato, chopped tomato, passata, peeled tomato, tomato puree"),
        g("tomato_paste", "Tomatenmark", "tomatenmark, tomatenpüree, tomatenkonzentrat", "tomato paste, tomato concentrate"),
        g("tomato_sauce", "Tomatensoße", "tomatensauce, tomatensoße, pastasauce, nudelsauce, arrabbiata, pizzasauce",
            "tomato sauce, pasta sauce, pizza sauce"),
        g("tomatoes", "Tomaten", "tomate, tomaten, cherrytomaten, kirschtomaten, rispentomaten, datteltomaten, " +
            "romatomaten", "tomato, tomatoes, cherry tomato"),
        g("bell_pepper", "Paprika", "paprika, spitzpaprika, snackpaprika", "bell pepper, paprika, sweet pepper"),
        g("onions", "Zwiebeln", "zwiebel, zwiebeln, schalotte, frühlingszwiebel, lauchzwiebel, röstzwiebeln",
            "onion, onions, shallot"),
        g("garlic", "Knoblauch", "knoblauch", "garlic"),
        g("zucchini", "Zucchini", "zucchini, zucchetti", "zucchini, courgette"),
        g("eggplant", "Aubergine", "aubergine", "eggplant, aubergine"),
        g("pumpkin", "Kürbis", "kürbis, hokkaido, butternut", "pumpkin, squash"),
        g("carrots", "Karotten / Möhren", "karotte, karotten, möhre, möhren, mohrrübe", "carrot, carrots"),
        g("mushrooms", "Pilze", "pilz, pilze, champignon, champignons, steinpilz, pfifferling, kräuterseitling, shiitake",
            "mushroom, mushrooms"),
        g("spinach", "Spinat", "spinat, blattspinat, rahmspinat, babyspinat", "spinach"),
        g("broccoli", "Brokkoli", "brokkoli, broccoli", "broccoli"),
        g("cauliflower", "Blumenkohl", "blumenkohl, romanesco", "cauliflower"),
        g("cabbage", "Kohl", "kohl, weißkohl, rotkohl, wirsing, spitzkohl, kohlrabi, grünkohl, sauerkraut, chinakohl",
            "cabbage, kale, sauerkraut"),
        g("bacon", "Speck / Bacon", "speck, bacon, schinkenspeck, frühstücksspeck, pancetta, bauchspeck, würfelspeck, " +
            "räucherspeck, speckwürfel", "bacon, pancetta, lardons"),
        g("ham", "Schinken", "schinken, kochschinken, nussschinken, lachsschinken, parmaschinken, kasseler, " +
            "schinkenwürfel", "ham, hams, cooked ham"),
        g("sausage", "Wurst", "wurst, würstchen, bratwurst, bockwurst, salami, fleischwurst, chorizo, mettwurst, " +
            "currywurst, wiener würstchen, cabanossi, kabanos", "sausage, sausages, salami, chorizo"),
        g("fish", "Fisch", "fisch, fischfilet, seelachs, kabeljau, forelle, pangasius, dorade, scholle, hering, " +
            "matjes, rotbarsch, makrele, zander, garnelen, shrimps", "fish, cod, herring, trout, mackerel, shrimp, prawn"),
        g("tuna", "Thunfisch", "thunfisch, tunfisch", "tuna"),
        g("salmon", "Lachs", "lachs, räucherlachs, lachsfilet", "salmon"),
        g("fish_sticks", "Fischstäbchen", "fischstäbchen, backfisch, fischburger, fish sticks",
            "fish stick, fish finger, breaded fish"),
        g("flour", "Mehl / Stärke", "mehl, weizenmehl, dinkelmehl, vollkornmehl, kartoffelmehl, kartoffelstärke, " +
            "speisestärke, maisstärke", "flour, flours, starch"),
        g("sugar", "Zucker", "zucker, puderzucker, vanillezucker, rohrzucker, brauner zucker", "sugar, sugars"),
        g("bread", "Brot / Brötchen", "brot, brötchen, baguette, ciabatta, vollkornbrot, mischbrot, fladenbrot, " +
            "semmel, weckle, laugenbrezel, knäckebrot, baguettebrötchen", "bread, breads, baguette, bread roll"),
        g("toast", "Toast", "toast, toastbrot, sandwichbrot, sandwichtoast", "toast, sandwich bread"),
        g("tortilla", "Tortilla / Wraps", "tortilla, tortillas, wrap, wraps, tacoschalen, fladen", "tortilla, wraps, flatbread"),
        g("puff_pastry", "Blätterteig", "blätterteig, strudelteig, plunderteig, filoteig, yufka", "puff pastr, filo"),
        g("pizza_dough", "Pizzateig", "pizzateig, pizzaboden, hefeteig, flammkuchenteig, flammkuchen, pizza teig",
            "pizza dough, pizza base, pizza crust"),
        g("gnocchi", "Gnocchi", "gnocchi", "gnocchi"),
        g("filled_pasta", "Tortellini / Ravioli", "tortellini, tortelloni, ravioli, cappelletti, agnolotti, girasoli, " +
            "mezzelune, gefüllte pasta, gefüllte nudel", "stuffed pasta, filled pasta, tortellini, ravioli"),
        g("noodles_asian", "Asia-Nudeln", "glasnudel, reisnudel, mienudel, mie nudel, ramen, udon, soba, " +
            "instantnudel, asia nudel, wok nudel, chinesische nudel", "rice noodle, instant noodle, ramen, udon, soba, noodle"),
        g("spaetzle", "Spätzle", "spätzle, spatzle, knöpfle", "spaetzle, spatzle"),
        g("dumplings", "Klöße / Knödel", "knödel, =kloß, klöße, kartoffelklöße, semmelknödel, serviettenknödel, " +
            "kartoffelknödel, maultasche, pierogi", "dumpling, knodel"),
        g("lentils", "Linsen", "linse, linsen, belugalinsen", "lentil, lentils"),
        g("chickpeas", "Kichererbsen", "kichererbse, kichererbsen, hummus", "chickpea, chickpeas, hummus"),
        g("beans", "Bohnen", "bohne, bohnen, kidneybohnen, schnittbohnen, baked beans", "bean, beans, kidney"),
        g("corn", "Mais", "mais, zuckermais, maiskolben, maiskörner", "corn, sweet corn, maize"),
        g("peas", "Erbsen", "erbse, erbsen, zuckerschoten, tiefkühlerbsen", "pea, peas, mange tout"),
        g("coconut_milk", "Kokosmilch", "kokosmilch, kokosnussmilch, kokoscreme, coconut milk", "coconut milk, coconut cream"),
        g("stock", "Brühe", "brühe, bouillon, gemüsebrühe, hühnerbrühe, rinderbrühe, =fond, brühwürfel, gemüsefond, " +
            "instantbrühe, suppenwürfel", "broth, bouillon, stock cube, stock"),
        g("apples", "Äpfel", "apfel, äpfel, apfelmus", "apple, apples, applesauce, apple sauce"),
        g("bananas", "Bananen", "banane, bananen", "banana, bananas"),
        g("lemons", "Zitronen / Limetten", "zitrone, zitronen, limette, limetten", "lemon, lemons, lime, limes"),
        g("oats", "Haferflocken / Müsli", "haferflocken, haferflocke, hafer, müsli, porridge, kernige haferflocken",
            "oat, oats, oatmeal, rolled oats, muesli, granola"),
        g("tofu", "Tofu", "tofu, räuchertofu, seidentofu, tempeh", "tofu, tempeh"),
        g("leek", "Lauch", "lauch, porree, stangenlauch", "leek, leeks"),
        g("cucumber", "Gurke", "gurke, gurken, salatgurke", "cucumber, cucumbers"),
        g("salad", "Salat", "salat, eisbergsalat, kopfsalat, feldsalat, rucola, blattsalat, romanasalat, " +
            "salatmischung, endivie, römersalat", "salad, lettuce, arugula, rocket, mixed salad"),
        g("berries", "Beeren", "beere, beeren, erdbeere, himbeere, heidelbeere, blaubeere, brombeere, johannisbeere, " +
            "waldbeeren, tk beeren, cranberry", "berry, berries, strawberry, raspberry, blueberry"),
        g("chocolate", "Schokolade", "schokolade, schoki, kuvertüre, kakao, zartbitter, nutella, nuss-nougat-creme, " +
            "schokostreusel, schokotropfen", "chocolate, cocoa, hazelnut spread"),
        g("honey", "Honig / Sirup", "honig, ahornsirup, sirup, agavendicksaft", "honey, honeys, syrup, maple syrup"),
        g("pesto", "Pesto", "pesto", "pesto, pestos"),
        g("soy_sauce", "Sojasoße", "sojasoße, sojasauce, soja sauce, tamari, teriyaki", "soy sauce, soya sauce, tamari, teriyaki"),
        g("curry_paste", "Currypaste", "currypaste, curry paste, thai curry, rote currypaste, grüne currypaste",
            "curry paste, thai curry"),
        g("frozen_vegetables", "TK-Gemüse", "tk gemüse, tiefkühlgemüse, gemüsemischung, rahmgemüse, pfannengemüse, " +
            "wokgemüse, buttergemüse, gemüse", "frozen vegetable, vegetable mix, mixed vegetables"),
        g("herbs", "Kräuter", "kräuter, petersilie, schnittlauch, basilikum, dill, koriander, minze, bärlauch, " +
            "salbei, kerbel, rosmarin, thymian", "herb, herbs, basil, parsley, chive, coriander, mint"),
        // Grundvorrat – wird vorausgesetzt und nie als fehlend gewertet.
        g("spices", "Salz, Pfeffer & Gewürze", "salz, pfeffer, gewürz, gewürze, paprikapulver, currypulver, curry, " +
            "zimt, muskat, oregano, kreuzkümmel, kümmel, chili, lorbeer, vanille, backpulver, natron, hefe, senf, " +
            "ketchup, mayonnaise, mayo, zitronensaft, gewürzmischung, pfefferkörner", "spice, spices, salt, pepper, condiment, ketchup, mustard, mayonnaise", basic = true),
        g("oil", "Öl & Essig", "=öl, olivenöl, sonnenblumenöl, rapsöl, speiseöl, pflanzenöl, sesamöl, kokosöl, " +
            "essig, balsamico, apfelessig, weißweinessig", "oil, oils, olive oil, vinegar", basic = true),
        g("water", "Wasser", "wasser, mineralwasser, sprudel, leitungswasser", "water, waters", basic = true),
    )

    private val byId: Map<String, IngredientGroup> = all.associateBy { it.id }

    fun byId(id: String?): IngredientGroup? = id?.let(byId::get)

    fun isKnown(id: String?): Boolean = id != null && id in byId

    fun label(id: String?): String? = byId(id)?.label

    /** Grundvorrat (Salz, Öl, Gewürze …) wird nie als fehlend gewertet. */
    fun isBasic(id: String?): Boolean = byId(id)?.basic == true

    /** Alle Gruppen alphabetisch nach Anzeigename (für Auswahllisten). */
    val sortedByLabel: List<IngredientGroup> by lazy {
        all.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }

    /**
     * Treffer, die ausdrücklich keiner Gruppe zugeordnet werden sollen (Fehltreffer-Schutz). Gewinnt eines von ihnen
     * den Wettbewerb um das beste Stichwort, ist das Ergebnis "unklar" (null).
     */
    internal val excluded: List<String> = listOf(
        "erdnussbutter", "erdnußbutter", "butterkeks", "peanut butter", "buttermilchbrot",
        "hafermilch", "sojamilch", "mandelmilch", "reismilch", "haferdrink", "sojadrink", "mandeldrink",
        "reisdrink", "kokosdrink", "pflanzendrink", "kaffeebohne", "vanillebohne", "kakaobohne",
        "popcorn", "cornflakes", "corn flakes", "cornichon", "honigmelone", "ice cream", "eiscreme", "speiseeis",
        "kartoffelchips", "chips", "paprikapulver", "paprikachips", "tomatenketchup",
        "suppe", "saft", "schorle", "juice", "marmelade", "konfitüre", "konfiture", "jam", "dressing",
        "essiggurke", "gewürzgurke", "senfgurke", "pickle", "gherkin", "dillgurke", "fondue", "fondant",
        "milchschnitte", "kinderschokolade", "milchschokolade", "gummibär", "kaugummi",
    )

    /**
     * Englische Gegenstücke für die Kategorie-Suche (Kopfwort am Ende der Kategorie, Mehrzahl-s wird toleriert):
     * verarbeitete Produkte, die kein Rohstoff einer Gruppe sind ("chicken soups", "apple juices", "rice cakes").
     * Gewinnt eines davon gegen die Gruppen-Stichwörter, ist die Kategorie "verarbeitet" → keine Gruppe. Längere
     * Stichwörter einer Gruppe schlagen sie ("tomato sauce" → Tomatensoße, nicht "sauce").
     */
    internal val excludedCategory: List<String> = listOf(
        "soup", "juice", "nectar", "smoothie", "drink", "beverage", "soda", "lemonade", "cola", "beer", "wine",
        "cider", "spirit", "liqueur", "cocktail", "tea", "coffee", "flavoured water", "flavored water", "tonic water",
        "cake", "biscuit", "cookie", "cracker", "wafer", "waffle", "pretzel", "snack", "chip", "crisp",
        "sauce", "spread", "dessert", "pudding", "custard", "mousse", "dessert cream", "sweet", "candy", "candies",
        "confectionery", "confectioneries", "gummy", "gummies", "lollipop", "praline", "truffle", "marzipan",
        "jam", "jelly", "jellies", "marmalade", "compote", "sorbet", "ready meal", "meal", "dish", "pizza", "quiche",
        "sandwich", "burger", "nugget", "patty", "patties", "pie", "pastry", "pastries", "potato salad",
        "pasta salad", "rice salad", "fruit salad", "bean salad", "egg salad", "meat salad", "tuna salad",
        "milk alternative", "milk substitute", "oat milk", "soy milk", "soya milk", "almond milk", "rice milk",
        "plant milk", "plant based milk", "nut milk", "nut butter", "almond butter", "cocoa butter", "shea butter",
        "coffee bean", "cocoa bean", "vanilla bean", "pineapple", "baby food", "pet food",
    )
}

/**
 * Ordnet Produktnamen und Open-Food-Facts-Kategorien einer Zutatengruppe zu.
 *
 * Reihenfolge in [match]:
 * 0. Gelernte Haushaltsregeln (Kategorie → Gruppe, siehe [CategoryRules]) – Parameter `rules`; sie stehen auf
 *    derselben Stufe wie die Tag-Tabelle und gewinnen an demselben Tag. Die manuelle Gruppe am Produkt schlägt
 *    alles (siehe [effectiveIngredientGroup]).
 * 1. Exakte Tag-Zuordnung ([OffCategoryMapping]) über die gespeicherte Tag-Liste (nur wenn sie noch zur Kategorie
 *    passt, siehe [CategoryResolver.tagsMatchCategory]). Gruppen-Tag → Ergebnis (zuverlässig, gewinnt auch gegen den
 *    Namen); Sperr-Tag (verarbeitetes Produkt) → null.
 * 2. Sonst Stichwortsuche: Kategorie (englisch, nur das Kopfwort am Ende zählt, siehe [matchCategory]) und Name
 *    (deutsch). Ergibt die Kategorie eine Gruppe und der Name eine andere, ist das Ergebnis unklar (null); ist
 *    die Kategorie ausdrücklich "verarbeitet" (ausgeschlossen), ebenfalls null.
 */
object IngredientMatcher {

    private class Keyword(val text: String, val exact: Boolean, val groupId: String?)

    /** Ergebnis der Kategorie-Suche. */
    private sealed interface CategoryResult {
        data class Group(val id: String) : CategoryResult
        data object Excluded : CategoryResult
        data object None : CategoryResult
    }

    private val nameIndex: List<Keyword> by lazy { buildIndex(IngredientGroups.excluded) { it.nameKeywords } }
    private val categoryIndex: List<Keyword> by lazy {
        buildIndex(IngredientGroups.excluded + IngredientGroups.excludedCategory) { it.categoryKeywords }
    }

    private val TAG_PREFIX = Regex("^[a-z]{2}:")

    private fun buildIndex(excluded: List<String>, pick: (IngredientGroup) -> List<String>): List<Keyword> {
        val list = mutableListOf<Keyword>()
        IngredientGroups.all.forEach { group ->
            pick(group).forEach { raw ->
                val exactMarker = raw.startsWith("=")
                val text = normalize(raw.removePrefix("="))
                if (text.isNotEmpty()) list += Keyword(text, exactMarker || text.length < MIN_AFFIX_LENGTH, group.id)
            }
        }
        excluded.forEach { raw ->
            val text = normalize(raw)
            if (text.isNotEmpty()) list += Keyword(text, text.length < MIN_AFFIX_LENGTH, null)
        }
        return list
    }

    /**
     * Kleinschreibung, Umlaute (ä = ae, ö = oe, ü = ue, ß = ss), Akzente entfernt, Sonderzeichen → Leerzeichen.
     */
    fun normalize(text: String): String {
        val replaced = buildString(text.length) {
            for (ch in text.lowercase()) {
                when (ch) {
                    'ä' -> append("ae")
                    'ö' -> append("oe")
                    'ü' -> append("ue")
                    'ß' -> append("ss")
                    else -> append(ch)
                }
            }
        }
        val stripped = Normalizer.normalize(replaced, Normalizer.Form.NFD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
        return stripped.map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").trim().replace(Regex(" +"), " ")
    }

    /**
     * Gruppen-ID für ein Produkt (null, wenn unklar). Siehe Klassenbeschreibung für die Reihenfolge.
     *
     * @param category spezifischste OFF-Kategorie ("en:pastas") oder vom Nutzer getippter Freitext
     * @param categoryTags alle OFF-Kategorie-Tags kommagetrennt (siehe [CategoryResolver.encodeTags]); null bei
     *   älteren Produkten ohne gespeicherte Tags
     *
     * Freitext-Kategorien (ohne Sprachpräfix wie "en:") werden zuerst wie eine OFF-Kategorie gelesen; passt kein
     * englisches Stichwort, zählt der Text wie ein Produktname (deutsche Stichwörter, z. B. "Nudeln").
     * Beim Namen gewinnt das längste Stichwort (Kopf eines Kompositums zählt mehr), z. B. "Sahnejoghurt" → Joghurt,
     * nicht Sahne.
     */
    fun match(
        name: String,
        category: String?,
        categoryTags: String? = null,
        rules: Map<String, String> = emptyMap(),
    ): String? {
        val tags = CategoryResolver.decodeTags(categoryTags)
        if (CategoryResolver.tagsMatchCategory(tags, category)) {
            when (val verdict = classify(tags, rules)) {
                is TagVerdict.Group -> return verdict.groupId
                TagVerdict.Blocked -> return null
                TagVerdict.Unknown -> Unit
            }
        } else {
            // Ohne gültige Tags (ältere Produkte, Freitext): gelernte Regel für den Kategorietext.
            CategoryRules.key(category)?.let { rules[it] }?.takeIf(IngredientGroups::isKnown)?.let { return it }
        }
        val fromName = matchText(name, nameIndex)?.groupId
        return when (val fromCategory = matchCategory(category)) {
            is CategoryResult.Group -> fromCategory.id.takeIf { fromName == null || fromName == it }
            CategoryResult.Excluded -> null
            CategoryResult.None -> fromName
        }
    }

    /**
     * Wie [OffCategoryMapping.classify], aber mit gelernten Regeln: von hinten durch die Tags; an einem Tag
     * schlägt die gelernte Regel die Tabelle und den Sperr-Tag, ein Sperr-Tag weiter hinten sperrt aber auch vor
     * einer Regel auf einem allgemeineren Tag.
     */
    private fun classify(tags: List<String>, rules: Map<String, String>): TagVerdict {
        if (rules.isEmpty()) return OffCategoryMapping.classify(tags)
        for (i in tags.indices.reversed()) {
            val tag = tags[i]
            rules[tag]?.takeIf(IngredientGroups::isKnown)?.let { return TagVerdict.Group(it) }
            OffCategoryMapping.groupOf(tag)?.let { return TagVerdict.Group(it) }
            if (OffCategoryMapping.isBlocking(tag)) return TagVerdict.Blocked
        }
        return TagVerdict.Unknown
    }

    /** Wie [match] nur für einen freien Namen (z. B. Zutat eines eigenen Rezepts). */
    fun matchName(name: String): String? = match(name, null)

    private fun matchCategory(category: String?): CategoryResult {
        if (category.isNullOrBlank()) return CategoryResult.None
        // "en:rice-cakes" → "rice cakes"; Freitext bleibt unverändert.
        val shown = CategoryResolver.displayName(category) ?: return CategoryResult.None
        val isTag = TAG_PREFIX.containsMatchIn(category.trim())
        val keyword = bestCategoryKeyword(shown)
            ?: (if (isTag) null else bestKeyword(shown, nameIndex))
            ?: return CategoryResult.None
        return keyword.groupId?.let { CategoryResult.Group(it) } ?: CategoryResult.Excluded
    }

    /** Bester Treffer; ein ausgeschlossenes Stichwort als Gewinner ergibt null (kein Fallback auf Schwächere). */
    private fun matchText(raw: String, index: List<Keyword>): Keyword? {
        val best = bestKeyword(raw, index) ?: return null
        return best.takeIf { it.groupId != null }
    }

    private fun bestKeyword(raw: String, index: List<Keyword>): Keyword? {
        val text = " " + normalize(raw) + " "
        if (text.isBlank()) return null
        var best: Keyword? = null
        var bestScore = 0
        for (k in index) {
            val score = score(text, k)
            if (score > bestScore) {
                best = k
                bestScore = score
            }
        }
        return best
    }

    /**
     * Kategorie-Suche: Das Kopfwort einer englischen Kategorie steht am Ende ("rice cakes" = Kuchen, nicht Reis);
     * nur Stichwörter, die den Text beenden, zählen. Eine Mehrzahl-Endung (s/es) ist erlaubt ("pastas").
     * Gibt auch ausgeschlossene Stichwörter zurück ([Keyword.groupId] = null).
     */
    private fun bestCategoryKeyword(raw: String): Keyword? {
        val text = " " + normalize(raw) + " "
        if (text.isBlank()) return null
        var best: Keyword? = null
        var bestScore = 0
        for (k in categoryIndex) {
            val score = categoryScore(text, k)
            if (score > bestScore) {
                best = k
                bestScore = score
            }
        }
        return best
    }

    private fun categoryScore(text: String, k: Keyword): Int {
        var from = 0
        var best = 0
        while (true) {
            val i = text.indexOf(k.text, from)
            if (i < 0) return best
            val rest = text.substring(i + k.text.length)
            val atEnd = rest == " " || rest == "s " || rest == "es "
            val startOk = text[i - 1] == ' '
            if (atEnd && (startOk || !k.exact)) best = maxOf(best, k.text.length)
            from = i + 1
        }
    }

    private fun score(text: String, k: Keyword): Int {
        var from = 0
        var best = 0
        while (true) {
            val i = text.indexOf(k.text, from)
            if (i < 0) return best
            val start = text[i - 1] == ' '
            val end = text[i + k.text.length] == ' '
            val ok = if (k.exact) start && end else start || end
            if (ok) best = maxOf(best, k.text.length + if (end) HEAD_BONUS else 0)
            from = i + 1
        }
    }

    private const val MIN_AFFIX_LENGTH = 4
    private const val HEAD_BONUS = 3
}
