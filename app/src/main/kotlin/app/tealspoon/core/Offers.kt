package app.tealspoon.core

import java.net.URLEncoder

/**
 * Macht aus einem Produkt Suchbegriffe für die Angebotssuche bei marktguru.
 *
 * Dort muss jedes Wort der Suche vorkommen: "Kölln Blütenzarte Haferflocken" findet nichts, "Haferflocken" schon.
 * Einzahl, Mehrzahl und Zusammensetzungen findet die Seite selbst. Gesucht ist also das kurze Wort,
 * unter dem ein Produkt im Prospekt steht. Es kommt aus dem Namen, sonst aus der Bezeichnung oder den
 * Kategorien von Open Food Facts.
 */
object Offers {
    enum class Scope { OWN, EXACT, KIND, BRANDED, WIDER, BRAND }

    data class Term(val text: String, val scope: Scope, val brand: String = "") {
        val hint: String
            get() = when (scope) {
                Scope.OWN -> "dein Begriff"
                Scope.EXACT -> "genau dieses Produkt"
                Scope.KIND -> if (brand.isEmpty()) "alle Angebote" else "alle Marken"
                Scope.BRANDED -> "nur $brand"
                Scope.WIDER -> "weiter gefasst"
                Scope.BRAND -> "alles von $brand"
            }
    }

    const val SITE = "marktguru.de"

    fun url(term: String): String = "https://www.marktguru.de/search/" + URLEncoder.encode(term.trim().replace('/', ' '), "UTF-8").replace("+", "%20")

    /**
     * Höchstens vier Begriffe, der treffsicherste zuerst.
     * hints: Bezeichnung und Kategorien von Open Food Facts, das Genaueste zuerst. own: vom Nutzer gemerkter Begriff.
     */
    fun terms(name: String, brand: String = "", hints: List<String> = emptyList(), own: String? = null): List<Term> {
        val maker = brandOf(brand)
        val inName = find(name)
        val inHints = hints.mapNotNull(::find)
        // Eine Zutat im Namen ("Activia Erdbeere") zählt weniger als das eigentliche Lebensmittel in den Kategorien.
        val word = inName?.takeIf { it.tier > 1 } ?: inHints.firstOrNull { it.tier > 1 } ?: inName ?: inHints.firstOrNull()
        // "Nutella" von "Nutella": Dann ist die Marke selbst der genaue Begriff.
        val title = if (inName == null) properName(name, maker).ifEmpty { maker } else ""

        val list = buildList {
            own?.trim()?.takeIf { it.isNotEmpty() }?.let { add(Term(it, Scope.OWN)) }
            if (title.isNotEmpty()) add(Term(title, if (maker.isEmpty() && word == null) Scope.KIND else Scope.EXACT))
            if (word != null) {
                add(Term(word.text, Scope.KIND, maker))
                // Marke und Sorte zusammen ist oft zu eng: Barilla wirbt mit "Pasta", nicht mit "Spaghetti".
                if (maker.isNotEmpty() && title.isEmpty() && word.wider == null && fold(word.text) !in fold(maker)) add(Term("$maker ${word.text}", Scope.BRANDED, maker))
                word.wider?.let { add(Term(it, Scope.WIDER)) }
            }
            if (maker.isNotEmpty()) add(Term(maker, Scope.BRAND, maker))
        }
        return list.distinctBy { fold(it.text) }.take(4)
    }

    // ---------- Wörter finden ----------

    private class Word(val text: String, val wider: String?, val tier: Int, val keys: List<String>)

    private val cut = Regex("""\s(mit|ohne|in|im|aus|auf|für|nach|à|ca)\s""", RegexOption.IGNORE_CASE)

    private fun find(text: String): Word? {
        val head = cut.split(text.substringBefore('(').substringBefore(','), 2).first()
        return match(head) ?: if (head.length < text.length) match(text) else null
    }

    /** Fertiges schlägt Grundzutat, das genauere Wort das kürzere, bei Gleichstand gewinnt das hintere: "Vollmilch Schokolade". */
    private fun match(text: String): Word? {
        val parts = fold(text).split(' ').filter { it.isNotEmpty() }
        var best: Word? = null
        var bestKey = 0
        for (i in parts.indices) for (n in 1..3) {
            if (i + n > parts.size) break
            val raw = parts.subList(i, i + n).joinToString("")
            val joined = stem(raw)
            for (w in words) for (k in w.keys) {
                // Im Deutschen steht das Entscheidende hinten: Erdbeerjoghurt ist Joghurt. Kurze Wörter nur im Ganzen.
                val inside = n == 1 && (k.length >= 4 && k !in whole && (joined.endsWith(k) || raw.endsWith(k)) || k == "eis" && raw.endsWith(k) && !raw.endsWith("reis"))
                if (joined != k && raw != k && !inside) continue
                val b = best
                if (b == null || w.tier > b.tier || w.tier == b.tier && k.length >= bestKey) { best = w; bestKey = k.length }
            }
        }
        return best
    }

    private fun fold(s: String): String = s.lowercase()
        .replace('ä', 'a').replace('ö', 'o').replace('ü', 'u').replace("ß", "ss").replace('é', 'e').replace('è', 'e').replace('ê', 'e').replace('î', 'i').replace('ç', 'c')
        .replace(Regex("[^a-z0-9]+"), " ").trim()

    /** Mehrzahl grob abschneiden, damit "Tomate" und "Tomaten" gleich sind. */
    private fun stem(s: String): String {
        val cut = when {
            s.endsWith("en") -> 2
            s.endsWith("n") || s.endsWith("e") -> 1
            s.endsWith("s") && s.length >= 7 -> 1
            else -> 0
        }
        return if (s.length - cut >= 4) s.dropLast(cut) else s
    }

    // ---------- Marke und Eigenname ----------

    private fun brandOf(brand: String): String = brand.substringBefore(',').substringBefore('(').substringBefore('/')
        .replace(Regex("""\s+(GmbH|AG|KG|SE|SA|S\.A\.|N\.?V\.?|B\.?V\.?|SpA|S\.p\.A\.|Ltd|Inc|Co\.?|&\s*Co|Deutschland|Belux)(\s.*|$)""", RegexOption.IGNORE_CASE), "").trim().take(30)

    private val noise = setOf("bio", "das", "der", "die", "original", "classic", "natur", "neu", "und", "the", "roh", "vegan", "vegane", "veganer", "gegart", "gekocht", "gebraten", "getrocknet", "geräuchert", "reif", "vol").map(::fold).toSet()
    private val colour = Regex("(weiss|rot|grun|schwarz|gelb|braun|fein|zart|klein|gross|jung|frisch|echt)(e|er|es)")
    private val size = Regex("""\d+([.,]\d+)?\s*(x\s*\d+\s*)?(g|kg|ml|l|cl|%|er|stück|stk)?\b""", RegexOption.IGNORE_CASE)

    /** Steht kein Lebensmittel im Namen, ist er oft selbst der beste Begriff: "Nutella". Höchstens zwei Wörter. */
    private fun properName(name: String, maker: String): String {
        val makerParts = fold(maker).split(' ').toSet()
        val head = cut.split(name.substringBefore(',').substringBefore('('), 2).first().replace(size, " ")
        val parts = head.split(Regex("""[\s/]+""")).filter { p -> fold(p).let { it.length > 1 && it !in noise } }
        val rest = parts.filter { fold(it) !in makerParts }
        // Nach dem ersten Wort folgt meist Sorte oder Werbung. Kurze Wörter allein sagen zu wenig.
        return when {
            rest.isEmpty() -> ""
            rest.size > 1 && (fold(rest[0]).length < 4 || colour.matches(fold(rest[0]))) -> rest.take(2).joinToString(" ")
            else -> rest[0]
        }.trim('-', '!', '.', ',')
    }

    // ---------- Wortliste ----------

    /** Diese Wörter stecken am Ende ganz anderer: Schwein, Insekt, Heilbutt, Limburger. Sie gelten nur einzeln oder ausgeschrieben in der Liste. */
    private val whole = setOf("wein", "sekt", "butt", "rind", "burger", "wasser", "beer")

    /** Aufbau: Begriff>weiter gefasst=Schreibweisen. Ohne Schreibweisen zählt der Begriff selbst. */
    private fun list(tier: Int, text: String): List<Word> = text.trimIndent().replace("\n", " ").split(';').map { it.trim() }.filter { it.isNotEmpty() }.map { e ->
        val term = e.substringBefore('=').trim()
        val word = term.substringBefore('>')
        val keys = (if ('=' in e) e.substringAfter('=').split(',') else emptyList()) + word
        Word(word, term.substringAfter('>', "").ifEmpty { null }, tier, keys.map { stem(fold(it).replace(" ", "")) }.distinct())
    }

    private val words: List<Word> by lazy {
        list(3, """
            Pizza; Flammkuchen; Lasagne; Müsliriegel=cerealienriegel,getreideriegel,haferriegel,fruchtriegel,nussriegel; Proteinriegel=eiweißriegel,protein bar,proteinbars;
            Schokoriegel=schokoladenriegel,milchschokoladenriegel,vollmilchschokoladenriegel; Müsli=granola,früchtemüsli,knuspermüsli; Cornflakes=cornflake,corn flakes; Cerealien=frühstückscerealien,frühstücksflocken,zerealien;
            Porridge=haferbrei,oatmeal; Haferflocken=hafer flocken,haferfleks,hafervollkornflocken; Dinkelflocken>Haferflocken; Haferkleie;
            Chips=kartoffelchips,chip; Tortilla Chips>Chips=tortillachip,nachos,maischips; Erdnussflips=flips; Salzstangen; Salzbrezeln=minibrezeln; Cracker=kräcker; Popcorn; Reiswaffeln; Maiswaffeln;
            Wraps=wrap,weizentortillas,tortillas,tortilla fladen; Kekse=keks,plätzchen,cookies,cookie,feingebäck,teegebäck,biskuits,mürbeteiggebäck; Waffeln; Lebkuchen; Stollen=christstollen; Kuchen=torte;
            Muffins=muffin; Donuts=donut; Croissants=croissant; Brötchen=semmeln,laugenstangen; Toastbrot=toast,sandwich toast,buttertoast; Knäckebrot=knäcke; Zwieback; Baguette=ciabatta; Brezeln=laugenbrezel;
            Brot=brote,vollkornbrot,roggenbrot; Eis=eiscreme,speiseeis,vanilleeis,erdbeereis,schokoladeneis,schokoeis,stieleis,eis am stiel,eiskrem,magnum; Pudding=puddings; Grießpudding=grießbrei; Milchreis; Götterspeise=wackelpudding;
            Joghurt=joghurtalternative,jogurt,yoghurt,yogurt,joghurts,jogurts; Trinkjoghurt=joghurtdrink,joghurtgetränk; Skyr; Quark=magerquark,speisequark,topfen; Kefir; Ayran; Buttermilch; Molke=molkedrink;
            Frischkäse=doppelrahmfrischkäse,frischkäsezubereitung; Körniger Frischkäse=hüttenkäse,cottage cheese,körnige frischkäse; Kräuterquark; Tzatziki=zaziki;
            Ketchup=tomatenketchup; Mayonnaise=mayo,salatmayonnaise; Remoulade; Senf; Meerrettich; Soße=sauce,saucen,soßen; Tomatensoße=tomatensauce,pastasauce,nudelsoße,passata sauce; Sojasoße=sojasauce; Grillsoße=grillsauce,barbecuesauce,bbqsauce;
            Pesto; Dressing=salatdressing,salatsoße,salatsauce; Brühe=bouillon,gemüsebrühe; Suppe; Eintopf; Fertiggericht=fertiggerichte;
            Fischstäbchen; Schlemmerfilet; Pommes=pommes frites,backofenfrites; Kroketten; Rösti; Kartoffelpuffer=reibekuchen; Knödel=klöße; Gnocchi; Kartoffelpüree=kartoffelbrei; Kartoffelsalat; Nudelsalat; Krautsalat=coleslaw; Fleischsalat;
            Ravioli; Tortellini=tortelloni; Maultaschen; Spätzle; Frikadellen=bulette; Schnitzel; Cordon bleu; Chicken Nuggets=nuggets; Burger=hamburger,cheeseburger,veggieburger,burgerpatties,patties; Döner; Falafel; Hummus; Tofu=räuchertofu; Kimchi;
            Orangensaft; Apfelsaft; Multivitaminsaft; Saft=fruchtsaft,direktsaft,nektar,fruchtnektar,säfte; Smoothie=smoothies; Eistee; Cola=colas; Limonade=limo,fruchtlimonade,limonaden; Energy Drink=energydrinks,energygetränk; Apfelschorle=schorle; Sirup;
            Mineralwasser=wasser,tafelwasser,quellwasser,trinkwasser,sprudel; Bier=pils,pilsner,weißbier,weizenbier,hefeweizen,biere; Radler; Wein=rotwein,weißwein,weine,roséwein,rosewein,glühwein,dessertwein; Sekt=prosecco,schaumwein;
            Kaffee=espresso,röstkaffee,filterkaffee,cappuccino,kaffeebohnen; Kaffeedrink>Kaffee=caffe latte,eiskaffee,latte macchiato; Tee=kräutertee,früchtetee,grüntee,schwarztee,pfefferminztee,kamillentee; Kakao=trinkschokolade,kakaopulver,kakaogetränk;
            Haferdrink=hafermilch,hafergetränk,oat drink,haferdrinks; Sojadrink=sojamilch,sojagetränk; Mandeldrink=mandelmilch; Kokosmilch=kokosnussmilch; Pflanzendrink=pflanzenmilch,milchersatz,reisdrink;
            Nuss-Nougat-Creme=nuss nugat creme,nussnougat,nussnugat,nuss nougat aufstrich,haselnusscreme,haselnussaufstrich,schokoaufstrich,schokocreme; Erdnussbutter=erdnussmus,erdnusscreme,peanut butter; Mandelmus;
            Marmelade>Fruchtaufstrich=konfitüre,konfitüren,gelee,fruchtaufstrich; Brotaufstrich=aufstrich,streichcreme; Apfelmus=apfelmark;
            Pralinen=praline; Fruchtgummi=gummibärchen,weingummi,fruchtgummis; Bonbons=bonbon; Kaugummi; Lakritz=lakritze; Marshmallows=marshmallow; Schokoküsse=schokokuss;
            Proteinpulver=eiweißpulver,whey,whey protein; Proteindrink=protein drink,proteinshake,protein shake,eiweißshake; Backmischung; Schokostreusel=streusel;
            Rotkohl=rotkraut,blaukraut; Sauerkraut; Gewürzgurken=essiggurke,cornichons,gurkensticks,delikatessgurken; Oliven=olive; Mais=zuckermais,gemüsemais,maiskölbchen; Kidneybohnen=kidneybohne; Baked Beans=bakedbeans,weiße bohnen in tomatensoße; Kichererbsen; Buttergemüse=kaisergemüse,gemüsemischung,tiefkühlgemüse; Rahmspinat>Spinat;
            Passierte Tomaten>Tomaten=passata,tomaten passiert; Gehackte Tomaten>Tomaten=stückige tomaten,tomatenstücke,tomaten gehackt; Geschälte Tomaten>Tomaten=schältomaten,dosentomaten; Tomatenmark
        """) + list(2, """
            Spaghetti>Nudeln=vollkornspaghetti; Penne>Nudeln; Fusilli>Nudeln; Tagliatelle>Nudeln=bandnudeln; Lasagneplatten>Nudeln; Nudeln>Pasta=teigwaren,pasta,farfalle,makkaroni,rigatoni,vollkornnudeln; Instantnudeln>Nudeln=ramen;
            Basmatireis>Reis; Reis=langkornreis,parboiled reis,risottoreis,naturreis,jasminreis; Mehl=weizenmehl,dinkelmehl,roggenmehl; Vanillezucker=vanillinzucker; Zucker=rohrzucker,puderzucker; Süßstoff=süßungsmittel,erythrit,stevia; Salz=speisesalz,meersalz; Grieß=weichweizengrieß,hartweizengrieß;
            Couscous; Bulgur; Quinoa; Hirse; Polenta=maisgrieß; Leinsamen=leinsaat; Chiasamen=chia; Paniermehl=semmelbrösel; Hefe=trockenhefe; Backpulver; Speisestärke; Müslimischung>Müsli;
            Kondensmilch=kondensmagermilch,kaffeesahne; Ziegenmilch; Milch=vollmilch,frischmilch,h milch,weidemilch,heumilch,magermilch,alpenmilch; Butter=süßrahmbutter,butterschmalz,weidebutter; Kräuterbutter; Margarine=pflanzenmargarine; Sahne=schlagsahne,kochsahne,rahm; Schmand; Crème fraîche=creme fraiche; Saure Sahne=sauerrahm;
            Käse=schnittkäse,käsescheiben,hartkäse,weichkäse,bergkäse; Gouda>Käse=goudas; Edamer>Käse; Emmentaler>Käse; Butterkäse>Käse; Tilsiter>Käse; Maasdamer>Käse=leerdammer; Cheddar>Käse; Mozzarella; Feta>Hirtenkäse=hirtenkäse,salzlakenkäse,schafskäse,fetakäse; Camembert>Käse=brie; Parmesan>Käse=grana padano,parmigiano; Reibekäse>Käse=streukäse,geriebener käse; Halloumi>Grillkäse=grillkäse; Mascarpone; Ricotta; Harzer Käse>Käse=harzer,sauermilchkäse; Schmelzkäse>Käse=schmelzkäsezubereitung;
            Schokolade=tafelschokolade,vollmilchschokolade,milchschokolade,zartbitterschokolade,bitterschokolade,schokoladen,schokoladentafel; Eier=ei,hühnerei,hühnereier,freilandeier,bioeier,bodenhaltungseier;
            Olivenöl=olivenöle,natives olivenöl; Rapsöl; Sonnenblumenöl; Kokosöl=kokosfett; Öl=speiseöl,pflanzenöl; Essig=balsamico,aceto balsamico,apfelessig; Honig=blütenhonig,waldhonig; Ahornsirup;
            Hackfleisch=hack,rinderhack,rinderhackfleisch,faschiertes,gehacktes; Hähnchenbrust>Hähnchen=hähnchenbrustfilet,hähnchenfilet,hähnchen filet,hähnchenbrustfilets,hühnerbrust,hähnchen innenfilet; Hähnchen=hühnchen,huhn,brathähnchen,hähnchenschenkel,hähnchenflügel,hähnchen schenkel,chicken wings;
            Pute=puten,truthahn,putenbrust,putenbrustfilet,putenfleisch; Steak>Rindfleisch=steaks,rindersteak,rumpsteak,hüftsteak; Rindfleisch=rind,rinderbraten,rindergulasch,rinderfilet; Schweinefleisch=schwein,schweinefilet,schweinebraten,schweinelachs,schweinekotelett; Gulasch; Kassler=kasseler; Lammfleisch=lamm,schaf,hammel,lammkeule,lammfilet; Kalbfleisch=kalb,kalbsschnitzel; Ente=entenbrust,entenkeule; Gans=gänsekeule,gänsebrust;
            Lachs=räucherlachs,lachsfilet,wildlachs; Thunfisch=tunfisch; Hering=heringsfilet,matjes; Makrele=makrelenfilet; Forelle=forellenfilet; Garnelen=garnele,shrimps,krabben; Kabeljau; Seelachs=alaska seelachs,seelachsfilet; Fischfilet=fischfilets;
            Salami=salamis; Schinken=kochschinken,rohschinken,lachsschinken,serrano,schinkenwürfel; Leberwurst; Bratwurst=rostbratwurst; Wiener Würstchen=wiener,würstchen,bockwurst,wienerle; Fleischwurst=lyoner; Mortadella; Speck=bacon,frühstücksspeck; Mett=mettwurst,zwiebelmett; Teewurst; Geflügelwurst>Wurst=hähnchenbrustaufschnitt,putenbrustaufschnitt; Wurst=aufschnitt,wurstwaren;
            Vegane Wurst=vegetarische wurst,vegetarischer aufschnitt,veganer aufschnitt; Veganes Hack=vegetarisches hack; Linsen=linse,rote linsen,berglinsen,tellerlinsen; Bohnen=bohne,brechbohne; Eisbergsalat>Salat; Kopfsalat>Salat; Feldsalat>Salat; Rucola>Salat=rauke; Salat=salatmischung,salatmix,blattsalat; Studentenfutter>Nüsse=nussmischung,nussmix
        """) + list(1, """
            Äpfel=apfel; Birnen=birne; Bananen=banane; Orangen=orange,apfelsine; Mandarinen>Clementinen=mandarine; Clementinen; Zitronen=zitrone; Limetten=limette; Grapefruit=pampelmuse; Trauben=traube,weintraube,tafeltraube; Erdbeeren=erdbeere,erdbeer; Himbeeren=himbeere,himbeer; Heidelbeeren=heidelbeere,blaubeere,kulturheidelbeere;
            Brombeeren=brombeere; Johannisbeeren=johannisbeere; Beerenmischung=beeren,beerenmix; Kirschen=kirsche,sauerkirsche,schattenmorelle; Pflaumen=pflaume,zwetschge; Pfirsiche=pfirsich; Nektarinen=nektarine; Aprikosen=aprikose; Mango; Ananas; Kiwi=kiwis; Melone=wassermelone,honigmelone; Avocado=avocados; Granatapfel; Feigen=feige; Datteln=dattel; Rosinen=rosine,sultanine; Cranberries=cranberry;
            Tomaten=tomate; Gurke=salatgurke,gurken; Paprika=gemüsepaprika,paprikaschote; Zucchini; Auberginen=aubergine; Möhren>Karotten=möhre,karotte; Kartoffeln=kartoffel,speisekartoffel; Süßkartoffeln=süßkartoffel,batate; Zwiebeln=zwiebel; Lauchzwiebeln=frühlingszwiebel; Knoblauch; Porree=lauch; Brokkoli=broccoli; Blumenkohl; Kohlrabi; Weißkohl; Spitzkohl; Wirsing; Rosenkohl; Grünkohl; Chinakohl; Spinat=blattspinat;
            Champignons=champignon; Pilze=pilz,pfifferling; Schnittlauch; Spargel; Radieschen; Sellerie=staudensellerie,knollensellerie; Rote Bete=rote beete,rote rübe; Kürbis=hokkaido; Fenchel; Ingwer; Erbsen=erbse; Chili=peperoni;
            Mandeln=mandel; Walnüsse=walnuss,walnusskern; Haselnüsse=haselnuss,haselnusskern; Cashewkerne=cashew,cashews,cashewnuss; Erdnüsse=erdnuss; Pistazien=pistazie; Paranüsse=paranuss; Nüsse=nuss; Kürbiskerne=kürbiskern; Sonnenblumenkerne=sonnenblumenkern; Marzipan; Petersilie; Basilikum; Pfeffer; Zimt; Kokos=kokosraspel,kokosnuss
        """)
    }
}
