package de.frelina.vorrat.domain

/** Ergebnis des Abgleichs der Open-Food-Facts-Kategorie-Tags mit den Zutatengruppen. */
sealed interface TagVerdict {
    /** Eindeutig zugeordnet (zuverlässig, weil exakte Taxonomie-ID). */
    data class Group(val groupId: String) : TagVerdict

    /** Verarbeitetes Produkt (Suppe, Soße, Getränk, Snack …), nicht die Rohzutat. */
    data object Blocked : TagVerdict

    /** Kein Tag der Liste ist bekannt. */
    data object Unknown : TagVerdict
}

/**
 * Exakte Zuordnung kanonischer Open-Food-Facts-Kategorie-IDs (Taxonomie "categories", z. B. "en:pastas") zu
 * Zutatengruppen. Die Tag-Liste eines Produkts enthält auch alle Oberkategorien (allgemein → spezifisch,
 * siehe [CategoryResolver]); abgeglichen wird vom spezifischsten Tag aus rückwärts. Der erste Tag, der entweder
 * einer Gruppe zugeordnet ist oder auf der Sperrliste steht, entscheidet:
 * - Gruppen-Tag: diese Gruppe (z. B. ["en:sauces", "en:tomato-sauces"] → Tomatensoße).
 * - Sperr-Tag: verarbeitetes Produkt → keine Gruppe (z. B. ["en:soups", "en:chicken-soups"]: "en:chicken-soups" ist
 *   unbekannt, "en:soups" sperrt → nicht Hähnchen, obwohl "en:poultries" weiter vorne stehen könnte).
 * Ein spezifischerer Gruppen-Tag hinter einem Sperr-Tag gewinnt also, ein Sperr-Tag hinter einem Gruppen-Tag
 * sperrt.
 *
 * Unbekannte Tags (nicht in der Tabelle) werden übersprungen. Nicht in der Tabelle stehende, aber wirklich
 * vorhandene IDs sind unschädlich; die Tabelle ist aus der OFF-Taxonomie nachgebaut und deshalb bewusst
 * großzügig mit Schreibvarianten.
 */
object OffCategoryMapping {

    private val groupByTag: Map<String, String> by lazy {
        val map = LinkedHashMap<String, String>()
        TABLE.forEach { (groupId, tags) ->
            tags.split(',').map(String::trim).filter(String::isNotEmpty).forEach { map[it] = groupId }
        }
        map
    }

    private val blocking: Set<String> by lazy {
        BLOCKING.split(',').map(String::trim).filter(String::isNotEmpty).toSet()
    }

    /** Gruppen-ID für genau diesen Tag oder null. */
    fun groupOf(tag: String): String? = groupByTag[tag]

    fun isBlocking(tag: String): Boolean = tag in blocking

    /** Alle zugeordneten Tags (für Tests und Dokumentation). */
    val mappedTags: Set<String> get() = groupByTag.keys

    val blockingTags: Set<String> get() = blocking

    /** [tags] allgemein → spezifisch (wie von Open Food Facts geliefert). */
    fun classify(tags: List<String>): TagVerdict {
        for (i in tags.indices.reversed()) {
            val tag = tags[i]
            groupByTag[tag]?.let { return TagVerdict.Group(it) }
            if (tag in blocking) return TagVerdict.Blocked
        }
        return TagVerdict.Unknown
    }

    private val TABLE: List<Pair<String, String>> = listOf(
        "pasta" to "en:pastas, en:dry-pastas, en:fresh-pastas, en:egg-pastas, en:durum-wheat-pastas, " +
            "en:whole-wheat-pastas, en:wholemeal-pastas, en:spaghetti, en:penne, en:fusilli, en:farfalle, " +
            "en:tagliatelle, en:macaroni, en:rigatoni, en:fettuccine, en:linguine, en:egg-noodles",
        "filled_pasta" to "en:stuffed-pastas, en:filled-pastas, en:tortellini, en:tortelloni, en:ravioli, " +
            "en:cappelletti",
        "gnocchi" to "en:gnocchi, en:potato-gnocchi",
        "noodles_asian" to "en:instant-noodles, en:rice-noodles, en:asian-noodles, en:ramen, en:udon, en:soba",
        "spaetzle" to "en:spaetzle, en:spatzle",
        "rice" to "en:rices, en:rice, en:white-rices, en:brown-rices, en:long-grain-rices, en:basmati-rices, " +
            "en:jasmine-rices, en:parboiled-rices, en:round-grain-rices, en:risotto-rices, en:wholegrain-rices",
        "potatoes" to "en:potatoes, en:fresh-potatoes, en:mashed-potatoes, en:french-fries, en:fries, " +
            "en:frozen-french-fries, en:potato-croquettes",
        "dumplings" to "en:potato-dumplings, en:bread-dumplings, en:dumplings, en:knodel",
        "minced_meat" to "en:minced-meats, en:ground-meats, en:ground-beef, en:minced-beef, en:minced-pork, " +
            "en:ground-pork, en:mixed-minced-meats, en:minced-meat",
        "chicken" to "en:chickens, en:chicken-meat, en:chicken-breasts, en:chicken-thighs, en:chicken-legs, " +
            "en:poultries, en:poultry-meat, en:turkeys, en:turkey-meat, en:ducks, en:duck-meat, en:fresh-chickens",
        "pork" to "en:pork, en:pork-meat, en:fresh-pork, en:pork-chops, en:pork-loins, en:pork-cutlets, " +
            "en:pork-escalopes, en:pork-fillets",
        "beef" to "en:beef, en:beef-meat, en:fresh-beef, en:beef-steaks, en:beef-roasts, en:beef-fillets",
        "cream" to "en:creams, en:whipping-creams, en:fresh-creams, en:heavy-creams, en:light-creams, " +
            "en:cooking-creams, en:whipped-creams",
        "sour_cream" to "en:sour-creams, en:smetana",
        "creme_fraiche" to "en:creme-fraiche, en:cremes-fraiches",
        "milk" to "en:milks, en:cow-milks, en:whole-milks, en:semi-skimmed-milks, en:skimmed-milks, " +
            "en:uht-milks, en:pasteurised-milks, en:fresh-milks, en:buttermilks, en:lactose-free-milks",
        "cheese" to "en:cheeses, en:cow-cheeses, en:sliced-cheeses, en:grated-cheeses, en:hard-cheeses, " +
            "en:semi-hard-cheeses, en:soft-cheeses, en:goat-cheeses, en:gouda, en:cheddar, en:emmental, " +
            "en:camembert, en:edam",
        "cream_cheese" to "en:cream-cheeses, en:cottage-cheeses, en:fresh-cheeses, en:spreadable-cheeses",
        "mozzarella" to "en:mozzarella, en:mozzarellas, en:burrata, en:buffalo-mozzarellas",
        "parmesan" to "en:parmesan, en:parmigiano-reggiano, en:grana-padano, en:pecorino, en:pecorino-romano",
        "feta" to "en:feta, en:fetas, en:shepherd-cheeses",
        "eggs" to "en:eggs, en:chicken-eggs, en:hen-eggs, en:free-range-eggs, en:organic-eggs",
        "butter" to "en:butters, en:salted-butters, en:unsalted-butters, en:margarines, en:cow-butters",
        "yogurt" to "en:yogurts, en:plain-yogurts, en:natural-yogurts, en:greek-yogurts, en:fruit-yogurts, " +
            "en:stirred-yogurts, en:set-yogurts, en:unsweetened-yogurts",
        "quark" to "en:quark, en:quarks, en:skyr, en:fromage-frais",
        "canned_tomatoes" to "en:canned-tomatoes, en:peeled-tomatoes, en:chopped-tomatoes, en:diced-tomatoes, " +
            "en:crushed-tomatoes, en:passata, en:tomato-passata, en:strained-tomatoes",
        "tomato_paste" to "en:tomato-pastes, en:tomato-concentrates, en:double-concentrated-tomato-pastes",
        "tomato_sauce" to "en:tomato-sauces, en:pizza-sauces",
        "tomatoes" to "en:tomatoes, en:fresh-tomatoes, en:cherry-tomatoes, en:vine-tomatoes",
        "bell_pepper" to "en:bell-peppers, en:sweet-peppers, en:red-bell-peppers, en:green-bell-peppers",
        "onions" to "en:onions, en:red-onions, en:shallots, en:spring-onions, en:fried-onions, en:white-onions",
        "garlic" to "en:garlic, en:garlics, en:fresh-garlic",
        "zucchini" to "en:zucchini, en:zucchinis, en:courgettes",
        "eggplant" to "en:eggplants, en:aubergines",
        "pumpkin" to "en:pumpkins, en:squashes, en:butternut-squashes, en:winter-squashes",
        "carrots" to "en:carrots, en:fresh-carrots",
        "mushrooms" to "en:mushrooms, en:button-mushrooms, en:champignons, en:cultivated-mushrooms",
        "spinach" to "en:spinaches, en:spinach, en:frozen-spinach",
        "broccoli" to "en:broccoli, en:broccolis",
        "cauliflower" to "en:cauliflowers",
        "cabbage" to "en:cabbages, en:red-cabbages, en:white-cabbages, en:kales, en:sauerkrauts, en:sauerkraut",
        "bacon" to "en:bacons, en:bacon, en:pancetta, en:lardons, en:smoked-bacons",
        "ham" to "en:hams, en:cooked-hams, en:raw-hams, en:smoked-hams, en:dry-cured-hams, en:parma-hams",
        "sausage" to "en:sausages, en:salamis, en:chorizos, en:fresh-sausages, en:pork-sausages",
        "fish" to "en:fishes, en:fresh-fishes, en:white-fishes, en:cods, en:herrings, en:trouts, en:mackerels, " +
            "en:shrimps, en:prawns, en:seafood-fillets",
        "tuna" to "en:tunas, en:canned-tunas, en:tuna-in-oil, en:tuna-in-water",
        "salmon" to "en:salmons, en:smoked-salmons, en:atlantic-salmons, en:salmon-fillets",
        "fish_sticks" to "en:fish-sticks, en:fish-fingers, en:breaded-fishes, en:breaded-fish-fillets",
        "flour" to "en:flours, en:wheat-flours, en:spelt-flours, en:wholemeal-flours, en:potato-starches, " +
            "en:starches, en:cornstarches, en:corn-starches",
        "sugar" to "en:sugars, en:white-sugars, en:brown-sugars, en:icing-sugars, en:powdered-sugars, " +
            "en:cane-sugars, en:vanilla-sugars",
        "bread" to "en:breads, en:wheat-breads, en:rye-breads, en:wholemeal-breads, en:baguettes, " +
            "en:bread-rolls, en:crispbreads, en:ciabattas",
        "toast" to "en:toasts, en:toast-breads, en:sandwich-breads",
        "tortilla" to "en:tortillas, en:wheat-tortillas, en:corn-tortillas, en:wraps, en:tortilla-wraps",
        "puff_pastry" to "en:puff-pastries, en:puff-pastry-doughs, en:filo-pastries, en:phyllo-doughs",
        "pizza_dough" to "en:pizza-doughs, en:pizza-bases, en:pizza-crusts",
        "lentils" to "en:lentils, en:green-lentils, en:red-lentils, en:brown-lentils",
        "chickpeas" to "en:chickpeas, en:hummus, en:hummuses",
        "beans" to "en:beans, en:kidney-beans, en:white-beans, en:green-beans, en:baked-beans, en:black-beans",
        "corn" to "en:sweet-corn, en:sweetcorn, en:canned-sweet-corn, en:corn-on-the-cob",
        "peas" to "en:peas, en:green-peas, en:garden-peas, en:frozen-peas, en:canned-peas",
        "coconut_milk" to "en:coconut-milks, en:coconut-creams",
        "stock" to "en:broths, en:bouillons, en:stock-cubes, en:bouillon-cubes, en:vegetable-broths, " +
            "en:chicken-broths, en:beef-broths",
        "apples" to "en:apples, en:fresh-apples, en:applesauces, en:apple-sauces, en:apple-purees",
        "bananas" to "en:bananas",
        "lemons" to "en:lemons, en:limes",
        "oats" to "en:oat-flakes, en:rolled-oats, en:oats, en:mueslis, en:granolas, en:porridges, en:oatmeals",
        "tofu" to "en:tofu, en:tofus, en:tempeh, en:smoked-tofus",
        "leek" to "en:leeks",
        "cucumber" to "en:cucumbers",
        "salad" to "en:lettuces, en:iceberg-lettuces, en:lamb-s-lettuces, en:arugulas, en:rocket, " +
            "en:mixed-leaf-salads",
        "berries" to "en:berries, en:strawberries, en:raspberries, en:blueberries, en:blackberries, " +
            "en:currants, en:red-berries, en:cranberries",
        "chocolate" to "en:chocolates, en:dark-chocolates, en:milk-chocolates, en:white-chocolates, " +
            "en:baking-chocolates, en:cooking-chocolates, en:chocolate-chips, en:cocoa-powders, " +
            "en:hazelnut-spreads, en:chocolate-spreads",
        "honey" to "en:honeys, en:syrups, en:maple-syrups, en:agave-syrups",
        "pesto" to "en:pestos, en:pesto-sauces, en:green-pestos, en:red-pestos",
        "soy_sauce" to "en:soy-sauces, en:soya-sauces, en:teriyaki-sauces, en:tamari",
        "curry_paste" to "en:curry-pastes, en:thai-curry-pastes, en:red-curry-pastes, en:green-curry-pastes",
        "frozen_vegetables" to "en:frozen-vegetables, en:mixed-vegetables, en:vegetable-mixes",
        "herbs" to "en:herbs, en:fresh-herbs, en:aromatic-herbs, en:parsleys, en:basils, en:chives, en:dills",
        "spices" to "en:spices, en:salts, en:table-salts, en:black-peppers, en:ketchup, en:ketchups, " +
            "en:mustards, en:mustard, en:mayonnaises, en:mayonnaise, en:condiments-spices, en:curry-powders",
        "oil" to "en:vegetable-oils, en:olive-oils, en:sunflower-oils, en:rapeseed-oils, en:sesame-oils, " +
            "en:coconut-oils, en:cooking-oils, en:vinegars, en:balsamic-vinegars, en:wine-vinegars",
        "water" to "en:waters, en:mineral-waters, en:spring-waters, en:sparkling-waters, en:still-waters",
    )

    /**
     * Tags, die ein verarbeitetes Produkt (kein Rohzutat) kennzeichnen. Gilt nur, wenn dahinter (spezifischer) kein
     * Gruppen-Tag steht. Darf sich nicht mit [TABLE] überschneiden (Test).
     */
    private const val BLOCKING =
        "en:soups, en:soups-and-stews, en:sauces, en:dressings, en:salad-dressings, en:beverages, " +
            "en:snacks, en:sweet-snacks, en:salty-snacks, en:appetizers, en:crisps, en:potato-crisps, " +
            "en:chips-and-fries, en:desserts, en:dairy-desserts, en:frozen-desserts, en:ice-creams-and-sorbets, " +
            "en:ice-creams, en:spreads, en:sweet-spreads, en:fruit-and-vegetable-preserves, en:jams, " +
            "en:marmalades, en:biscuits-and-cakes, en:biscuits, en:cakes, en:cookies, en:pastries, " +
            "en:confectioneries, en:candies, en:prepared-meals, en:meals, en:ready-meals, en:pizzas, " +
            "en:pizzas-pies-and-quiches, en:sandwiches, en:burgers, en:meat-analogues, en:meat-alternatives, " +
            "en:plant-based-milks, en:plant-based-milk-alternatives, en:plant-milks, en:milk-substitutes, " +
            "en:flavoured-milks, en:milkshakes, en:rice-cakes, en:puffed-cereal-cakes, en:pickles, " +
            "en:pickled-vegetables, en:baby-foods, en:nut-butters, en:flavoured-waters"
}
