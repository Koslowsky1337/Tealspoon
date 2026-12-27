package app.tealspoon.core

/**
 * Sucht zu einem Lebensmittel das passende Bildchen (Fluent Emoji, MIT-Lizenz).
 * Die Regeln stehen vom Genauen zum Allgemeinen. Passt nichts, bleibt das Symbol der Lebensmittelgruppe.
 */
object FoodIcons {
    private fun r(icon: String, vararg words: String) = words.map { it to icon }

    private val fruit = r("strawberry", "erdbeer", "himbeer") + r("cherries", "kirsch", "cranber", "preiselbeer", "johannisbeer") + r("blueberries", "heidelbeer", "blaubeer", "brombeer", "holunder", "aronia") +
        r("grapes", "traube", "rosine", "weinbeer", "korinthe", "sultanine") + r("banana", "banane") + r("pineapple", "ananas") + r("tangerine", "apfelsine", "orange", "mandarine", "clementine", "grapefruit", "pampelmuse", "kumquat", "blutorange") +
        r("lemon", "zitrone", "zitrus") + r("lime", "limette") + r("mango", "mango", "papaya") + r("kiwi-fruit", "kiwi", "stachelbeer") + r("watermelon", "wassermelone") + r("melon", "melone") + r("pear", "birne", "quitte") +
        r("peach", "pfirsich", "nektarine", "aprikose", "mirabelle") + r("coconut", "kokos") + r("avocado", "avocado") + r("red-apple", "apfel", "äpfel") + r("blueberries", "beere", "pflaume", "zwetsch", "feige", "dattel")

    private val vegetable = r("tomato", "tomate") + r("cucumber", "gurke", "zucchini", "cornichon") + r("roasted-sweet-potato", "süßkartoffel", "batate") + r("carrot", "karotte", "möhre", "mohrrübe", "pastinake", "petersilienwurzel", "schwarzwurzel", "rübe", "rote bete", "rettich", "radieschen") +
        r("bell-pepper", "paprika") + r("hot-pepper", "chili", "peperoni") + r("broccoli", "brokkoli", "broccoli", "blumenkohl", "romanesco") + r("eggplant", "aubergine") + r("ear-of-corn", "mais") +
        r("garlic", "knoblauch") + r("onion", "zwiebel", "schalotte", "röstzwiebel") + r("carrot", "meerrettich") + r("jack-o-lantern", "kürbis") + r("olive", "olive") + r("avocado", "avocado") +
        r("beans", "kichererbse") + r("pea-pod", "erbse", "zuckerschote") + r("beans", "bohne", "linse", "linsen", "kichererbse") + r("mushroom", "champignon", "pilz", "pfifferling", "austernseitling", "shiitake", "morchel", "trüffel") +
        r("leafy-green", "salat", "spinat", "mangold", "kohl", "wirsing", "rucola", "chicor", "endivie", "sprosse", "keimling", "lauch", "porree", "sellerie", "fenchel", "artischocke", "spargel", "rhabarber", "blatt", "pak choi", "kresse", "gemüse") +
        r("herb", "ingwer", "petersilie", "schnittlauch", "basilikum", "dill", "kräuter", "minze", "algen", "alge")

    private val nuts = r("peanuts", "erdnuss", "erdnüsse") + r("coconut", "kokos") + r("sunflower", "sonnenblumenkern") + r("jack-o-lantern", "kürbiskern") + r("glass-of-milk", "drink") + r("olive", "olive") +
        r("beans", "kichererbse") + r("pea-pod", "erbse") + r("cheese-wedge", "käsealternative") + r("hot-dog", "wurst", "würstchen") + r("beans", "bohne", "linse", "soja", "kichererbse", "lupine") +
        r("chestnut", "nuss", "nüsse", "mandel", "kastanie", "marone", "kern", "pistazie", "studentenfutter")

    private val dairy = r("bowl-with-spoon", "joghurt", "quark", "skyr", "dickmilch", "kefir") + r("ice-cream", "speiseeis", "eiscreme", "softeis") + r("cheese-wedge", "käse", "gouda", "emmentaler", "camembert", "brie", "feta", "mozzarella", "parmesan", "tilsiter", "edamer", "romadur", "ricotta", "mascarpone") +
        r("custard", "pudding", "dessert") + r("butter", "butter ") + r("glass-of-milk", "milch", "sahne", "rahm", "molke", "schmand", "drink") + r("cheese-wedge", "i. tr.")

    private val drink = r("hot-beverage", "kaffee", "espresso", "cappuccino", "latte", "kakao", "schokolade") + r("cup-with-straw", "cola", "limonade", "energy", "brause", "eistee") + r("teacup-without-handle", "tee") +
        r("droplet", "wasser") + r("beer-mug", "bier", "malz") + r("clinking-glasses", "sekt") + r("beverage-box", "saft", "nektar", "schorle", "smoothie") + r("cup-with-straw", "getränk", "drink")

    private val alcohol = r("tumbler-glass", "brand", "likör", "wasser") + r("beer-mug", "bier", "pils", "weizen", "radler", "alster", "malz") + r("bottle-with-popping-cork", "sekt", "champagner", "prosecco", "schaumwein") +
        r("cocktail-glass", "cocktail", "wermut", "aperitif", "longdrink") + r("wine-glass", "wein", "sherry", "portwein", "bowle", "riesling") + r("tumbler-glass", "")

    private val fat = r("olive", "oliven") + r("coconut", "kokos", "palm") + r("sunflower", "sonnenblumen") + r("peanuts", "erdnuss") + r("butter", "butter", "margarine", "schmalz", "talg", "fett")

    private val spice = r("custard", "pudding") + r("salt", "salz") + r("honey-pot", "honig") + fruit.filter { it.first !in setOf("apfel", "äpfel") } + r("chocolate-bar", "schoko", "nougat") + r("butter", "buttercreme") + vegetable.filter { it.second != "leafy-green" } +
        r("pot-of-food", "brühe", "bouillon", "suppe", "fond") + r("herb", "gewürz", "oregano", "thymian", "rosmarin", "majoran", "curry", "koriander", "salbei", "lorbeer", "estragon", "kerbel", "liebstöckel", "beifuß", "bohnenkraut")

    private val sweet = r("honey-pot", "honig", "sirup") + r("ice-cream", "eis") + r("chocolate-bar", "schoko", "nougat", "kakao", "praline", "kuvertüre", "riegel") + r("custard", "pudding") + r("popcorn", "popcorn") +
        r("lollipop", "lutscher") + fruit + r("chestnut", "marzipan", "nuss", "krokant") + r("candy", "bonbon", "karamell", "gummi", "lakritz", "drops", "konfekt", "zucker", "süß", "kaugummi", "toffee", "pastille")

    private val fish = r("shrimp", "garnele", "shrimp", "scampi", "krill") + r("crab", "krabbe", "krebs") + r("lobster", "hummer", "languste") + r("squid", "tintenfisch", "kalmar", "calamar") + r("octopus", "krake", "oktopus") +
        r("oyster", "auster", "muschel", "schnecke") + r("sushi", "sushi", "kaviar") + r("fish", "")

    private val meat = r("bacon", "speck", "schinken", "bauch") + r("poultry-leg", "huhn", "hähnchen", "hühn", "pute", "ente", "gans", "geflügel", "truthahn", "poularde", "wachtel", "strauß", "taube", "fasan") +
        r("meat-on-bone", "lamm", "hammel", "schaf", "ziege", "kotelett", "haxe", "rippe", "keule") + r("cut-of-meat", "")

    private val sausage = r("hot-dog", "wurst", "salami", "wiener") + r("bacon", "speck", "schinken", "bacon", "kasseler") + r("cut-of-meat", "aufschnitt", "braten") + r("hot-dog", "")

    private val bread = r("croissant", "croissant") + r("pretzel", "brezel", "laugen") + r("baguette-bread", "baguette", "ciabatta", "weißbrot") + r("flatbread", "fladen", "pita", "tortilla", "knäcke") + r("bagel", "bagel", "brötchen", "semmel") + r("bread", "")

    private val grain = r("popcorn", "popcorn") + r("cooked-rice", "reis") + r("ear-of-corn", "mais") + r("bowl-with-spoon", "müsli", "flocken", "brei", "porridge", "flakes", "cornflakes", "grieß") + r("sheaf-of-rice", "")

    private val cake = r("doughnut", "donut", "berliner", "krapfen", "pfannkuchen") + r("waffle", "waffel") + r("croissant", "croissant", "hörnchen", "plunder", "blätterteig") + r("cupcake", "muffin", "cupcake") + r("pretzel", "brezel", "stange", "cracker", "salzgebäck") +
        r("shortcake", "torte", "biskuit", "roulade", "schnitte") + r("cookie", "keks", "plätzchen", "gebäck", "kekse", "lebkuchen", "makrone", "zwieback", "spritz", "mürb") + r("pie", "obstkuchen", "tarte", "strudel", "apfel", "kirsch", "pflaume", "streusel") + r("birthday-cake", "")

    private val eggPasta = r("spaghetti", "teigware", "nudel", "spaghetti", "ravioli", "tortellini", "spätzle", "lasagne") + r("cooking", "rührei", "spiegelei") + r("egg", "ei")

    private val potato = r("french-fries", "pommes") + r("roasted-sweet-potato", "süßkartoffel", "batate") + r("potato", "kartoffel", "maniok", "topinambur", "stärke") +
        r("mushroom", "pilz", "champignon", "pfifferling", "steinpilz", "seitling", "shiitake", "morchel", "trüffel", "boviste", "röhrling", "reizker", "hallimasch", "ritterling") + r("herb", "alge", "tang", "seetang")

    private val dish = r("pizza", "pizza") + r("sushi", "sushi") + r("hamburger", "burger") + r("stuffed-flatbread", "döner", "gyros") + r("burrito", "burrito", "wrap") + r("taco", "taco") + r("hot-dog", "hot dog") + r("sandwich", "sandwich", "toast", "belegt") +
        r("pancakes", "pfannkuchen", "eierkuchen", "crêpe", "crepe", "kaiserschmarrn") + r("waffle", "waffel") + r("bread", "croutons", "weißbrot") + r("baguette-bread", "grissini") + r("bowl-with-spoon", "milchreis") + r("dumpling", "knödel", "kloß", "klöß", "maultasche", "pelmeni", "dampfnudel") + r("spaghetti", "nudel", "spaghetti", "teigware", "lasagne", "ravioli", "tortellini", "cannelloni", "spätzle", "makkaroni", "gnocchi") +
        r("curry-rice", "curry", "risotto", "paella", "reis") + r("ice-cream", "eis ", "sorbet") + r("bowl-with-spoon", "suppe", "müsli", "brei", "kaltschale", "grütze", "porridge", "brühe", "joghurt", "quark") + r("pot-of-food", "eintopf", "gulasch", "ragout", "chili con", "frikassee", "topf") +
        r("french-fries", "pommes") + r("hot-dog", "wurst", "würstchen") + r("green-salad", "salat", "rohkost") + r("custard", "pudding", "flammeri", "creme", "mousse", "dessert") + r("falafel", "falafel", "bratling", "frikadelle", "bulette", "hackbraten", "klops") +
        r("poultry-leg", "hähnchen", "huhn", "hühn", "pute", "ente", "gans", "geflügel") + r("shrimp", "garnele", "scampi") + r("fried-shrimp", "fischstäbchen") + r("fish", "fisch", "lachs", "forelle", "kabeljau", "seelachs", "hering", "aal", "karpfen", "scholle", "thunfisch", "zander", "dorsch", "matjes", "makrele", "barsch", "hecht") +
        r("bacon", "speck", "schinken") + r("cooking", "rührei", "spiegelei", "omelett") + r("egg", "eier ", "ei ") + r("shallow-pan-of-food", "auflauf", "gratin", "pfanne", "überbacken") + r("cheese-wedge", "käse") +
        r("cut-of-meat", "schnitzel", "steak", "braten", "rind", "schwein", "kalb", "roulade", "filet", "hack", "leber", "wild", "reh", "hirsch", "lamm", "kaninchen", "hase", "fleisch") + vegetable + r("potato", "kartoffel") + fruit +
        r("honey-pot", "sauce", "dressing", "mayonnaise") + r("shallow-pan-of-food", "")

    private val byGroup: Map<Char, List<Pair<String, String>>> = mapOf(
        'B' to bread, 'C' to r("glass-of-milk", "drink") + grain, 'D' to cake, 'E' to eggPasta, 'F' to r("beverage-box", "saft", "nektar", "smoothie") + fruit, 'G' to r("beverage-box", "saft") + vegetable, 'H' to nuts, 'K' to potato,
        'M' to dairy, 'N' to drink, 'P' to alcohol, 'Q' to fat, 'R' to spice, 'S' to sweet, 'T' to fish, 'U' to meat, 'V' to meat, 'W' to sausage, 'X' to dish, 'Y' to dish,
    )

    /** Für Produkte ohne Gruppe, zum Beispiel selbst angelegte: nur eindeutige Wörter, kein Auffangwert. */
    private val anything = (r("chocolate-bar", "riegel", "schoko", "nutella", "nuss-nougat") + r("beverage-box", "saft", "nektar", "schorle") + r("bowl-with-spoon", "müsli", "flakes") + r("cookie", "keks") + r("bread", "brot") + r("peanuts", "erdnuss") + r("beans", "hummus") + r("tomato", "ketchup") + r("potato", "chips") + r("sheaf-of-rice", "mehl") + r("candy", "gummi", "haribo") + dish.filter { it.second != "honey-pot" } + dairy + drink + sweet + cake + bread + grain + nuts + eggPasta + potato + fat + spice).filter { it.first.length > 3 }

    /** Name des Bildchens oder null. Zuerst zählt, was vor "mit", "in" oder der Klammer steht. */
    fun of(name: String, blsCode: String?): String? {
        val text = name.lowercase().replace("gebraten", "").replace("haselnuss", "nuss") + " "
        val rules = blsCode?.firstOrNull()?.let(byGroup::get) ?: anything
        val main = text.split(" mit ", " in ", " aus ", "(", ",").first() + " "
        return rules.firstOrNull { it.first.isNotEmpty() && it.first in main }?.second ?: rules.firstOrNull { it.first in text }?.second
            ?: "mushroom".takeIf { blsCode?.startsWith("K7") == true }
    }

    val names: Set<String> get() = (byGroup.values.flatten() + anything).map { it.second }.toSet()
}
