#!/usr/bin/env python3
"""Macht aus der vollständigen BLS-Liste die Lebensmittelliste der App: nur Zutaten und fertige Produkte.

Aufruf:  python3 tools/bls_aufraeumen.py roh.tsv app/src/main/assets/bls.tsv
         (roh.tsv kommt aus tools/bls_to_tsv.py)

Was passiert:
1. Gerichte (Gruppen X und Y) fallen weg. Übrig bleibt, was man fertig kauft oder unterwegs isst (FERTIG).
2. Tiefgekühltes fällt weg, wenn es dasselbe auch frisch gibt. Die Werte sind fast immer gleich.
3. Zubereitungen werden zu einem Lebensmittel mit Auswahl: roh, gekocht, gebraten ...
4. Reine Industrieware (Fettabschnitte, Grundbrät, Pökelhilfsmittel) und Tortenfüllungen fallen weg.
5. Namen werden alltagstauglich. Der alte Name bleibt in der Suche auffindbar.
Die Nährwerte bleiben unverändert.

Spalten: Code, Name, Zustand, weitere Suchwörter, dann kcal bis Salz wie bisher.
"""
import re
import sys
import unicodedata

FERTIG = {
    # Imbiss und unterwegs
    "Y921162": "Döner mit Geflügel", "Y921062": "Döner mit Kalb oder Rind", "Y9A1040": "Döner vegetarisch, mit Schafskäse",
    "Y9A1070": "Lahmacun (türkische Pizza)", "Y9A1090": "Lahmacun mit Salat und Soße", "Y9A1060": "Falafel im Fladenbrot", "Y9A1050": "Falafel",
    "Y384112": "Gyros (Schwein)", "Y9A1020": "Gyrosburger", "Y911060": "Hamburger", "Y911160": "Cheeseburger", "Y911260": "Cheeseburger, doppelt",
    "Y911360": "Doppeldecker-Burger", "Y9A1000": "Chickenburger", "Y9A1010": "Fischburger", "Y9A1030": "Tofu-Burger, vegan", "Y021512": "Hotdog",
    "Y943032": "Currywurst mit Soße", "Y943062": "Currywurst mit Brötchen", "Y944062": "Currywurst mit Pommes",
    "Y942062": "Bratwurst mit Brötchen und Senf", "Y945062": "Rostbratwurst mit Brötchen und Senf",
    "X654042": "Pommes frites", "Y910030": "Pommes frites mit Ketchup", "Y910060": "Pommes frites mit Mayonnaise",
    "X922143": "Frühlingsrollen mit Gemüse und Schweinefleisch", "X9A3030": "Frühlingsrollen vegetarisch", "Y627112": "Sushi mit Lachs", "X8A1090": "Sushi vegan",
    "X934412": "Flammkuchen Elsässer Art", "X9A5000": "Flammkuchen vegetarisch", "X041910": "Brötchen mit Leberkäse", "Y610712": "Backfisch-Brötchen",
    "X061310": "Laugenbrötchen mit Butter", "X060130": "Baguettebrötchen mit Parmaschinken", "X060160": "Baguettebrötchen mit Tomate und Mozzarella",
    "X060030": "Baguettebrötchen mit Salami", "X060060": "Baguettebrötchen mit Kochschinken und Käse", "X023310": "Baguettebrötchen mit Ei und Remoulade",
    "X987112": "Pizzabaguette mit Schinken und Käse", "X987212": "Pizzabaguette mit Gemüse und Schafskäse", "X987312": "Pizzabaguette mit Tomaten und Käse",
    # Kühlregal, Vorrat und Tiefkühlfach
    "X476512": "Tsatsiki", "X344260": "Aioli", "X389000": "Guacamole (Avocadocreme)", "X372012": "Pesto verde", "X3A7010": "Pesto rosso",
    "X359712": "French Dressing", "X357340": "Joghurt-Dressing", "X354040": "Caesar-Dressing", "X359912": "Italian Dressing", "X3A8020": "Honig-Senf-Dressing", "X357312": "Cocktail-Dressing",
    "X9A6020": "Blätterteig|roh", "X9A6030": "Pizzateig|roh", "Y8A8030": "Mürbeteig|roh", "Y8A8010": "Hefeteig, süß|roh",
    "X411243": "Hühnerbrühe, zubereitet", "X416243": "Gemüsebrühe, zubereitet", "Y183013": "Rinderbrühe, zubereitet",
    "X673612": "Kartoffelklöße aus rohen Kartoffeln|gekocht", "X677042": "Kartoffelklöße halb und halb|gekocht", "X985162": "Germknödel", "X760112": "Maultaschen mit Fleisch|gekocht",
    "X711512": "Spätzle|roh", "X652912": "Kartoffelkroketten", "X655022": "Kartoffelpuffer (Reibekuchen)", "X638012": "Kartoffelpüree aus der Tüte, mit Wasser", "X637012": "Kartoffelpüree aus der Tüte, mit Milch",
    "X434442": "Croutons", "Y780863": "Backcamembert", "Y332832": "Cordon bleu vom Schwein", "Y563212": "Cordon bleu von der Pute", "Y583312": "Putenschnitzel, paniert|gebraten",
    "X810033": "Milchreis, gesüßt",
}
FERTIG_MUSTER = re.compile(r"^Pizza (?!baguette)|^Maultaschen mit Spinatfüllung gegart$")

# Industrieware, Zwischenprodukte und Doppeltes
WEG = re.compile(
    r"für Gebäck/Torten|Grundmasse|Grundbrät|Mosaikumrandung|Mürbeteig für|Kutterhilfsmittel|Nitritpökelsalz|Milchsäure 80|Essigsäure 60|Ascorbinsäure"
    r"|Fettgewebe|Bindegewebe|\bBlut\b|Schwein Maske|Fettbacke|Wamme|wamme|Fettabschnitte|Muskelfleisch|vom Knochen|Rückenspeck, kernig|Ladenbauch|\(Rücken/caudal\)|Dünner Bug|\bBrät\b|käsebrät"
    r"|\(S II\)|\(S II/III\)|\(S III\)|\(S IV\)|\(S V\)|\(R II\)|\(R III\)|\(KA II\)|\(KA III\)|\(KA IV\)|Schwarte roh|Schwein Schwarte|Kochfleisch \(Brust, fett\)"
    r"|Hinterhaxe, mittelfett|Vorderhaxe, mittelfett|Schnitzel \(Keule, mittelfett\)|\((Bug, fett)\)|Schnitzel \(Nuss\)|Bratenfleisch \((Nuss|Hüfte|Bug und Schwarte)|Eierteigwaren mit Weizenkeimen"
    r"|boden/|Tortenboden|Kuchenboden|Biskuitboden|(teig|masse),? (.*, )?roh$|Weizenglutenfertigmischung|eiweißarm, glutenfrei|Apfelpektin|Sojalecithin|\(ohne Laub\)"
    r"|gratiniert|Konserve, gekocht|zur Rouladenherstellung|^[\w-]*[Bb]oden\b|^(Vollkorn)?(hefe|mürbe|blätter|plunder)teig|^(Hefe|Blätter|Plunder|Pizza|Quarkblätter|Mürbe)teig|^Brandmasse|^Polenta \(Maisgrieß mit"
)

# Ganze Namen, die eine Regel nicht trifft. Verglichen wird der Name ohne Zubereitung.
NAME = {
    # Getreide, Nudeln, Eier
    "Hafer ganzes Korn": "Haferkörner", "Mais": "Maiskörner, getrocknet", "Reis poliert": "Reis, weiß", "Reis unpoliert": "Reis, Vollkorn (Naturreis)", "Reis parboiled, poliert": "Reis, parboiled",
    "Weizen Dunst": "Weizendunst (doppelgriffiges Mehl)", "Weizen Keim": "Weizenkeime", "Gerste Graupen": "Graupen (Gerste)", "Mais Grieß": "Polenta (Maisgrieß)", "Polenta (Maisgrieß mit Wasser, Fett und Salz)": "Polenta, zubereitet",
    "Bulgur (Hartweizen)": "Bulgur", "Couscous (Hartweizen)": "Couscous", "Fleischersatz glutenhaltig (Seitan)": "Seitan", "Tortillachips (Nachos)": "Tortillachips (Nachos)",
    "Teigwaren eifrei": "Nudeln", "Vollkornteigwaren eifrei": "Vollkornnudeln", "Eierteigwaren": "Eiernudeln", "Eier-Frischteigwaren": "Frische Eiernudeln", "Frischteigwaren eifrei": "Frische Nudeln ohne Ei",
    "Teigwaren eifrei, glutenfrei": "Nudeln, glutenfrei", "Eierteigwaren glutenfrei": "Eiernudeln, glutenfrei", "Dinkelteigwaren eifrei": "Dinkelnudeln", "Dinkelvollkornteigwaren eifrei": "Dinkel-Vollkornnudeln",
    "Dinkeleierteigwaren": "Dinkel-Eiernudeln", "Dinkelvollkorneierteigwaren": "Dinkel-Vollkorn-Eiernudeln", "Vollkorneierteigwaren": "Vollkorn-Eiernudeln",
    "Eierteigwaren Tortellini (Fleischfüllung) getrocknet": "Tortellini mit Fleisch, getrocknet", "Eierteigwaren Tortelloni (Ricotta-Spinat-Füllung) getrocknet": "Tortelloni mit Ricotta und Spinat, getrocknet",
    "Eier-Frischteigwaren Ravioli (Gemüsefüllung)": "Ravioli mit Gemüse, frisch", "Eier-Frischteigwaren Ravioli (Fleischfüllung)": "Ravioli mit Fleisch, frisch",
    "Teigwaren eifrei, Ravioli (Gemüsefüllung) in Tomatensoße": "Ravioli mit Gemüse in Tomatensoße", "Teigwaren eifrei, Ravioli (Fleischfüllung) in Tomatensoße": "Ravioli mit Fleisch in Tomatensoße",
    "Hühnerei": "Ei", "Hühnerei Eigelb": "Eigelb", "Hühnerei Eiklar": "Eiklar (Eiweiß)", "Hühnerei Eigelb, Pulver": "Eigelbpulver", "Hühnerei Eiklar, Pulver": "Eiklarpulver", "Hühnerei Pulver": "Eipulver",
    "Hühnerei Eigelb, getrocknet": "", "Hühnerei Eiklar, getrocknet": "", "Schupfnudeln schwäbisch": "Schupfnudeln", "Kartoffel-Schupfnudeln": "Schupfnudeln aus Kartoffeln", "Grießklößchen getrocknet": "Grießklößchen, Trockenprodukt",
    "Semmelknödel getrocknet": "Semmelknödel, Trockenprodukt",
    # Hülsenfrüchte, Nüsse, Samen
    "Linse": "Linsen", "Linse rot": "Rote Linsen", "Gartenbohne": "Weiße Bohnen", "Kidneybohne": "Kidneybohnen", "Kichererbse": "Kichererbsen", "Augenbohne": "Augenbohnen", "Mungbohne": "Mungbohnen", "Dicke Bohne": "Dicke Bohnen (Ackerbohnen)",
    "Limabohne (Butterbohne, Mondbohne)": "Limabohnen", "Limabohne (Butterbohne Mondbohne)": "Limabohnen", "Sojabohne": "Sojabohnen", "Bohnen weiß, in Tomatensoße": "Baked Beans (weiße Bohnen in Tomatensoße)",
    "Haselnuss": "Haselnüsse", "Haselnuss gemahlen": "Haselnüsse, gemahlen", "Walnuss": "Walnüsse", "Walnuss gemahlen": "Walnüsse, gemahlen", "Mandel süß": "Mandeln", "Mandel süß, gemahlen": "Mandeln, gemahlen", "Mandel süß, blanchiert": "Mandeln ohne Haut", "Mandel bitter": "Bittermandeln",
    "Mandel süß, geröstet mit Fett, gesalzen": "Mandeln, geröstet und gesalzen", "Cashewkern": "Cashewkerne", "Cashewkern geröstet mit Fett": "Cashewkerne, in Fett geröstet", "Cashewkern geröstet mit Fett, gesalzen": "Cashewkerne, geröstet und gesalzen",
    "Erdnuss geröstet": "Erdnüsse, geröstet", "Erdnuss geröstet, gesalzen": "Erdnüsse, geröstet und gesalzen", "Erdnuss geröstet, im Teigmantel": "Erdnüsse im Teigmantel", "Paranuss": "Paranüsse", "Pekannuss": "Pekannüsse", "Macadamianuss": "Macadamianüsse",
    "Macadamianuss geröstet ohne Fett, gesalzen": "Macadamianüsse, geröstet und gesalzen", "Pistazie": "Pistazien", "Pistazie geröstet ohne Fett, gesalzen": "Pistazien, geröstet und gesalzen", "Pinienkern": "Pinienkerne", "Kürbiskern": "Kürbiskerne", "Sonnenblumenkern": "Sonnenblumenkerne",
    "Edelkastanie/Marone": "Maronen (Esskastanien)", "Kokos Fruchtfleisch": "Kokosnuss", "Kokos Fruchtfleisch, geraspelt, getrocknet": "Kokosraspel", "Kokoswasser (Fruchtwasser)": "Kokoswasser", "Kokosmilch/Kokosnussmilch": "Kokosmilch",
    "Chia-Samen": "Chiasamen", "Hummus/Kichererbsenmus": "Hummus", "Erdnussbutter/Erdnusscreme": "Erdnussbutter", "Sojaschnetzel/Sojagranulat, texturiert, trocken": "Sojaschnetzel (Sojagranulat), trocken", "Sojaschnetzel/Sojagranulat, texturiert, eingeweicht": "Sojaschnetzel, eingeweicht",
    "Sojabohne unreif (Edamame)": "Edamame (grüne Sojabohnen)", "Glasnudeln aus Mungbohnenstärke": "Glasnudeln", "Oliven grün, gesäuert": "Oliven, grün", "Oliven geschwärzt, in Salzlake": "Oliven, schwarz (geschwärzt)", "Oliven grün, gefüllt mit Mandeln, gesäuert": "Oliven, grün, mit Mandeln",
    "Oliven grün, gefüllt mit Paprikapaste, gesäuert": "Oliven, grün, mit Paprika", "Sojabohne reif, geröstet ohne Fett (Sojakerne)": "Sojakerne, geröstet", "Miso/Sojabohnenpaste": "Miso", "Dessert/Puddingalternative, pflanzlich": "Pflanzlicher Pudding",
    "Soja-Joghurtalternative ungesüßt": "Sojajoghurt, ungesüßt", "Soja-Joghurtalternative gesüßt, aromatisiert": "Sojajoghurt, gesüßt", "Alfalfasprossen/Alfalfakeimlinge": "Alfalfasprossen", "Linsensprossen/Linsenkeimlinge": "Linsensprossen",
    "Mungbohnensprossen/Mungbohnenkeimlinge": "Mungbohnensprossen", "Sojabohnensprossen/Sojabohnenkeimlinge": "Sojasprossen", "Frischecreme/Streichcreme, Basis Mandeln, vegan": "Mandel-Frischecreme, vegan", "Sonnenblumenkernaufstrich, Brotaufstrich pflanzlich": "Sonnenblumenkern-Aufstrich",
    # Kartoffeln und Pilze
    "Kartoffel geschält": "Kartoffeln", "Kartoffel ungeschält": "Kartoffeln mit Schale", "Batate/Süßkartoffel": "Süßkartoffel", "Kartoffelchips/Stapelchips, diverse Sorten": "Kartoffelchips", "Maniok/Cassava": "Maniok (Cassava)", "Topinambur/Erdartischocke": "Topinambur",
    "Hefe Flocken/Nährhefe": "Hefeflocken (Nährhefe)", "Tapioka/Tapiokastärke": "Tapioka", "Pfeilwurzelmehl/Marantastärke": "Pfeilwurzelmehl", "Kartoffelstärke (Kartoffelmehl)": "Kartoffelstärke", "Kartoffelpüree Instantpulver": "Kartoffelpüree, Pulver",
    "Kartoffelkloß (aus rohen Kartoffeln) Trockenprodukt": "Kloßpulver aus rohen Kartoffeln", "Kartoffelkloß (aus gekochten Kartoffeln) Trockenprodukt": "Kloßpulver aus gekochten Kartoffeln",
    "Kartoffel geschält, gekocht": "Kartoffeln", "Champignon gegrillt, in Öl": "Champignons, gegrillt, in Öl",
    "Vegetarische Pastete, Brotaufstrich hefebasiert": "Vegetarische Pastete (Hefeaufstrich)", "Batate/Süßkartoffel, frittiert, gesalzen": "Süßkartoffel-Pommes",
    # Gemüse
    "Karotte/Möhre": "Karotte (Möhre)", "Porree/Lauch": "Lauch (Porree)", "Broccoli": "Brokkoli", "Speisezwiebel": "Zwiebel", "Speisezwiebel getrocknet": "Zwiebel, getrocknet", "Speisezwiebel Pulver": "Zwiebelpulver", "Petersilienblatt": "Petersilie", "Petersilienblatt getrocknet": "Petersilie, getrocknet",
    "Gemüsepaprika rot": "Paprika, rot", "Gemüsepaprika grün": "Paprika, grün", "Gemüsepaprika gelb": "Paprika, gelb", "Pfefferschote rot": "Chilischote, rot", "Pfefferschote grün": "Chilischote, grün", "Feldsalat/Rapunzel": "Feldsalat", "Römischer Salat/Romanasalat": "Romanasalat",
    "Rote Rübe/Rote Bete": "Rote Bete", "Kohlrübe/Steckrübe": "Steckrübe (Kohlrübe)", "Weiße Rübe/Wasserrübe/Herbstrübe": "Weiße Rübe", "Stielmus/Rübstiel": "Stielmus (Rübstiel)", "Kürbis Pumpkin (C. pepo)": "Kürbis", "Kürbis Hokkaido (C. maxima)": "Hokkaido-Kürbis",
    "Bohne grün": "Grüne Bohnen", "Erbse grün": "Erbsen", "Erbse": "Trockenerbsen", "Zuckererbse": "Zuckerschoten", "Dicke Bohne unreif": "Dicke Bohnen, frisch", "Wachsbohne": "Wachsbohnen", "Endivie/Escariol": "Endivie", "Schnittsalat/Pflücksalat": "Pflücksalat",
    "Frühlingszwiebel/Lauchzwiebel": "Frühlingszwiebel (Lauchzwiebel)", "Wurzelpetersilie": "Petersilienwurzel", "Wurzelpetersilie getrocknet": "Petersilienwurzel, getrocknet", "Gemüsefenchel": "Fenchel", "Fenchelblatt/Bologneser Fenchel": "Fenchelgrün", "Suppengrün/Suppenkraut": "Suppengrün",
    "Suppengrün/Suppenkraut, getrocknet": "Suppengrün, getrocknet", "Gurke gesäuert (Gewürzgurke)": "Gewürzgurke", "Salzgurke/Salzdillgurke, milchsauer fermentiert": "Salzgurke (Salzdillgurke)", "Zuckermais": "Mais (Zuckermais)", "Gemüseartischocke/Kardone": "Kardone", "Nori-Blatt geröstet": "Nori-Blatt",
    "Gemüsesaft aus Karotte/Möhre": "Karottensaft", "Gemüsesaft aus Karotte/Möhre, mit Honig": "Karottensaft mit Honig", "Gemüsesaft aus Tomate, mit Salz": "Tomatensaft", "Gemüsesaft aus Gemüsemischung": "Gemüsesaft", "Gemüsesaft aus Rote Rübe/Rote Bete": "Rote-Bete-Saft", "Gemüsesaft aus Sauerkraut": "Sauerkrautsaft",
    "Gemüsesaft aus Speisezwiebel": "Zwiebelsaft", "Gemüsesaft aus Gurke": "Gurkensaft", "Gemüsesaft aus Spinat": "Spinatsaft", "Gemüsesaft aus Knollensellerie": "Selleriesaft", "Rotkohlgemüse (küchenfertig)": "Rotkohl, küchenfertig", "Röstzwiebeln (Fertigprodukt)": "Röstzwiebeln",
    "Gemüsemischung gesäuert (Puszta Salat)": "Puszta-Salat, eingelegt", "Gemüseaufstrich, Brotaufstrich pflanzlich": "Gemüseaufstrich", "Knollensellerie": "Sellerie (Knolle)", "Bleichsellerie": "Staudensellerie", "Tafel-Meerrettich": "Meerrettich aus dem Glas", "Gemüse-Meerrettich (ohne Salz)": "Meerrettich aus dem Glas, ohne Salz",
    "Tomate getrocknet, in Öl": "Tomate, getrocknet, in Öl", "Tomate getrocknet, mariniert": "Tomate, getrocknet, mariniert", "Sahne-Meerrettich": "Sahnemeerrettich", "Tomate geschält": "Tomaten, geschält",
    # Obst
    "Maracuja/Passionsfrucht": "Maracuja (Passionsfrucht)", "Süßkirsche": "Kirsche (Süßkirsche)", "Rosine/Sultanine (Weinbeere getrocknet)": "Rosinen (Sultaninen)", "Korinthe (Weinbeere getrocknet)": "Korinthen", "Karambole/Sternfrucht": "Sternfrucht (Karambole)", "Kapstachelbeere/Physalis": "Physalis",
    "Netzmelone/Cantaloupmelone": "Cantaloupe-Melone", "Pampelmuse/Pomelo": "Pomelo (Pampelmuse)", "Japanische Wollmispel/Loquat": "Wollmispel (Loquat)", "Apfelkompott/Apfelmus, gezuckert": "Apfelmus, gezuckert", "Apfelkompott/Apfelmus, mit Süßungsmitteln": "Apfelmus mit Süßstoff",
    "Apfelkompott/Apfelmark, ungesüßt": "Apfelmark, ungesüßt", "Fruchtmischung getrocknet (Trockenfrucht-Mix)": "Trockenfrüchte, gemischt", "Feijoa/Ananas-Guave": "Feijoa (Ananas-Guave)", "Lulo/Naranjilla": "Lulo (Naranjilla)", "Weintraube": "Weintrauben", "Weintraube rot": "Weintrauben, rot", "Weintraube weiß": "Weintrauben, weiß",
    "Mehrfruchtsaft angereichert mit Vitaminen (Multivitaminsaft)": "Multivitaminsaft", "Mehrfruchtnektar, angereichert mit Vitaminen (Multivitaminnektar)": "Multivitaminnektar", "Roter Mehrfruchtsaft angereichert mit Vitaminen (Roter Multivitaminsaft)": "Roter Multivitaminsaft", "Fruchtschnitte/Fruchtriegel": "Fruchtriegel (Fruchtschnitte)",
    # Milch und Käse
    "Milch fettarm, frisch, 1,5 % Fett, pasteurisiert": "Milch 1,5 % Fett", "Vollmilch frisch, 3,5 % Fett, pasteurisiert": "Milch 3,5 % Fett (Vollmilch)", "Milch entrahmt, frisch, höchstens 0,1 % Fett, pasteurisiert": "Milch 0,1 % Fett (Magermilch)", "Rohmilch/Vorzugsmilch, mind. 3,5 % Fett": "Rohmilch 3,5 % Fett",
    "H-Milch fettarm, 1,5 % Fett, ultrahocherhitzt": "H-Milch 1,5 % Fett", "H-Vollmilch 3,5 % Fett, ultrahocherhitzt": "H-Milch 3,5 % Fett", "H-Milch entrahmt, höchstens 0,5 % Fett, ultrahocherhitzt": "H-Milch 0,5 % Fett", "Milch fettarm, 1,5 % Fett, laktosefrei, pasteurisiert": "Milch 1,5 % Fett, laktosefrei",
    "Vollmilch 3,5 % Fett, laktosefrei, pasteurisiert": "Milch 3,5 % Fett, laktosefrei", "Milch entrahmt, höchstens 0,1 % Fett, laktosefrei, pasteurisiert": "Milch 0,1 % Fett, laktosefrei", "H-Milch fettarm, 1,5 % Fett, laktosefrei, ultrahocherhitzt": "H-Milch 1,5 % Fett, laktosefrei",
    "H-Vollmilch 3,5 % Fett, laktosefrei, ultrahocherhitzt": "H-Milch 3,5 % Fett, laktosefrei", "H-Milch entrahmt, höchstens 0,5 % Fett, laktosefrei, ultrahocherhitzt": "H-Milch 0,5 % Fett, laktosefrei",
    "Speisequark Magerstufe, Magerquark < 10 % Fett i. Tr.": "Magerquark", "Speisequark Viertelfettstufe, 10 % Fett i. Tr.": "Quark 10 % Fett i. Tr.", "Speisequark Halbfettstufe, 20 % Fett i. Tr.": "Quark 20 % Fett i. Tr.", "Speisequark Fettstufe, 40 % Fett i. Tr.": "Quark 40 % Fett i. Tr.", "Speisequark Rahmstufe, 50 % Fett i. Tr.": "Quark 50 % Fett i. Tr.",
    "Joghurt mild, mind. 3,5 % Fett": "Joghurt 3,5 % Fett", "Joghurt fettarm, mind. 1,5 % bis max. 1,8 % Fett": "Joghurt 1,5 % Fett", "Joghurt aus entrahmter Milch, max. 0,5 % Fett": "Joghurt 0,5 % Fett (Magermilch)", "Sahnejoghurt mind. 10 % Fett": "Sahnejoghurt 10 % Fett", "Skyr, Frischkäse < 10 % Fett i. Tr.": "Skyr",
    "Joghurt mild, max. 3,8 % Fett, mit Fruchtzubereitung, gesüßt": "Fruchtjoghurt 3,5 % Fett", "Joghurt fettarm, mind. 1,5 % bis max. 1,8 % Fett, mit Fruchtzubereitung, gesüßt": "Fruchtjoghurt 1,5 % Fett", "Joghurt mild, aus entrahmter Milch, max. 1 % Fett, mit Fruchtzubereitung, gesüßt": "Fruchtjoghurt 0,5 % Fett",
    "Sauerrahm/Saure Sahne, mind. 10 % Fett": "Saure Sahne 10 % Fett", "Sauerrahm/Schmand, mind. 20 % Fett": "Schmand 20 % Fett", "Sauerrahm/Creme fraiche, 30 % Fett": "Crème fraîche 30 % Fett", "Sauerrahm/Creme fraiche, 40 % Fett": "Crème fraîche 40 % Fett", "Schlagsahne mind. 30 % Fett": "Sahne 30 % Fett (Schlagsahne)", "Schlagsahne mind. 36 % Fett": "Sahne 36 % Fett (Schlagsahne)",
    "Salzlakenkäse aus Kuhmilch, Hirtenkäse, mind. 45 % Fett i. Tr.": "Hirtenkäse 45 % Fett i. Tr. (Kuhmilch)", "Ricotta, Molkeneiweißkäse, mind. 45 % Fett i. Tr.": "Ricotta 45 % Fett i. Tr.", "Obatzter/Obazda, Käsezubereitung 60 % Fett i. Tr.": "Obazda 60 % Fett i. Tr.", "Ayran, Joghurtgetränk, gesalzen": "Ayran", "Sauermilchkäse < 10 % Fett i. Tr.": "Harzer Käse (Sauermilchkäse)",
    "Körniger Frischkäse mind. 20 % Fett i. Tr.": "Körniger Frischkäse 20 % Fett i. Tr. (Hüttenkäse)", "Körniger Frischkäse < 10 % Fett i. Tr.": "Körniger Frischkäse, mager (Hüttenkäse)", "Kaffeesahne mind. 10 % Fett": "Kaffeesahne 10 % Fett", "Halloumi Grillkäse": "Halloumi (Grillkäse)",
    "Milchpulver mit hohem Fettgehalt (Sahnepulver, Rahmpulver)": "Sahnepulver", "Frischkäsezubereitung Natur, mind. 60 % Fett i. Tr.": "Frischkäse 60 % Fett i. Tr. (Doppelrahm)", "Sprühsahne/Schlagsahne, gesüßt, mind. 30 % Fett": "Sprühsahne, gesüßt", "Mousse au chocolat, Milchbasis, gesüßt": "Mousse au Chocolat",
    # Getränke
    "Natürliches Mineralwasser": "Mineralwasser", "Natürliches Mineralwasser still": "Mineralwasser, still", "Natürliches Mineralwasser mit Kohlensäure": "Mineralwasser mit Kohlensäure", "Natürliches Mineralwasser mit geringem Mineraliengehalt": "", "Colagetränk koffeinhaltig": "Cola", "Colagetränk koffeinfrei": "Cola, koffeinfrei",
    "Colagetränk koffeinhaltig, mit Süßungsmitteln": "Cola, zuckerfrei", "Colagetränk koffeinfrei, mit Süßungsmitteln": "Cola, zuckerfrei und koffeinfrei", "Trinkwasser": "Leitungswasser", "Limonade mit Süßungsmitteln": "Limonade, zuckerfrei", "Fruchtsaftschorle Apfel": "Apfelschorle", "Fruchtsaftschorle Orange": "Orangensaftschorle", "Fruchtsaftschorle Weintraube": "Traubensaftschorle",
    "Limonade chininhaltig": "Tonic Water", "Cola-Misch-Getränk Orange": "Cola-Orangen-Mix (Spezi)", "Roibusch-/Rooibos-/Rotbusch-Tee (Getränk)": "Rooibostee", "Mate-Tee (Getränk)": "Matetee", "Türkischer Mokka (Getränk)": "Mokka", "Kaffee (Getränk) halb und halb, mit Milch 3,5 % Fett": "Milchkaffee (halb Milch, 3,5 % Fett)",
    "Mehrfruchtsaftschorle angereichert mit Vitaminen (Multivitaminsaftschorle)": "Multivitaminschorle", "Pfirsich-Maracuja Fruchtnektar": "Pfirsich-Maracuja-Nektar",
    # Würzmittel
    "Speisesalz/Siedesalz/Tafelsalz": "Salz", "Speisesalz jodiert/Jodsalz": "Jodsalz", "Speisesalz jodiert/Jodsalz, mit Fluorid": "Jodsalz mit Fluorid", "Speisesalz jodiert/Jodsalz, mit Fluorid und Folsäure": "Jodsalz mit Fluorid und Folsäure", "Tomatenketchup": "Ketchup", "Sojasauce/Sojasoße": "Sojasoße",
    "Feinkostsauce/Grillsauce, Mayonnaise-Basis": "Grillsoße auf Mayonnaise-Basis", "Feinkostsauce/Grillsauce, Tomaten-Basis": "Grillsoße auf Tomaten-Basis", "Glutamat/Mononatriumglutamat/Natriumglutamat": "Glutamat", "Pfeffer schwarz": "Pfeffer, schwarz", "Pfeffer schwarz, getrocknet": "Pfeffer, schwarz",
    "Backhefe getrocknet (Trockenbackhefe)": "Trockenhefe", "Backhefe frisch (Frischbackhefe)": "Hefe, frisch", "Gelatine/Speisegelatine": "Gelatine", "Fleisch Bouillon/Brühe/Suppe (Brühwürfel, Pulver)": "Fleischbrühe, Pulver oder Würfel", "Gemüse Bouillon/Brühe/Suppe (Brühwürfel, Pulver)": "Gemüsebrühe, Pulver oder Würfel",
    "Hühner Bouillon/Brühe/Suppe (Brühwürfel, Pulver)": "Hühnerbrühe, Pulver oder Würfel", "Bouillon/Brühe/Suppe (Brühwürfel, Pulver)": "Klare Brühe, Pulver oder Würfel", "Tomaten passiert/Tomatenpüree": "Passierte Tomaten", "Ingwer/Ingwerwurzel": "Ingwer", "Zitronat/Sukkade": "Zitronat", "Citronensäure/Zitronensäure (E 330)": "Zitronensäure",
    "Pottasche (99 % Kaliumcarbonat, E 501)": "Pottasche", "Hirschhornsalz (Ammoniumhydrogencarbonat, E 503)": "Hirschhornsalz", "Balsamicoessig": "Balsamico-Essig", "Gewürzsalz/Kräutersalz": "Kräutersalz", "Schokoladenpudding, Flammeri, zubereitet aus Pulver und Milch 3,5 % Fett, gesüßt": "Schokoladenpudding", "Vanillepudding, Flammeri, zubereitet aus Pulver und Milch 3,5 % Fett, gesüßt": "Vanillepudding",
    "Sushi Ingwer (Gari)": "Eingelegter Ingwer (Gari)", "Sambal Oelek, Würzpaste": "Sambal Oelek", "Frucht-Chutney, Würzsoße": "Chutney",
    # Süßes
    "Zucker weiß (Raffinadezucker/Weißzucker)": "Zucker, weiß", "Zucker braun (Kandisfarin/Rohzucker)": "Zucker, braun", "Traubenzucker (Dextrose/Glukose)": "Traubenzucker", "Hartkaramelle (Bonbon)": "Bonbon (Hartkaramelle)", "Fruchtgummi (Gummibonbon)": "Fruchtgummi (Gummibärchen)", "Marshmallow (Schaumzuckerware)": "Marshmallow",
    # Öle und Fette
    "Rapsöl/Rüböl": "Rapsöl", "Distelöl/Safloröl": "Distelöl", "Butter mild gesäuert": "Butter", "Süßrahmbutter": "Süßrahmbutter", "Rinderfett/Rindertalg": "Rindertalg", "Schweinefett/Schweineschmalz": "Schweineschmalz", "Gänsefett/Gänseschmalz": "Gänseschmalz", "Knoblauchbutter/Kräuterbutter": "Kräuterbutter", "Mayonnaise (Fertigprodukt)": "Mayonnaise",
    "Salatmayonnaise (Fertigprodukt)": "Salatmayonnaise", "Salatcreme (Fertigprodukt)": "Salatcreme", "Remoulade (Fertigprodukt)": "Remoulade", "Tahin (Sesammus)": "Tahin (Sesammus)", "Pflanzenmargarine Vollfett, angereichert mit Vitaminen": "Margarine", "Pflanzenmargarine Halbfett, angereichert mit Vitaminen": "Halbfettmargarine", "Bratöl/Frittieröl, pflanzlich": "Bratöl, pflanzlich",
    # Brot
    "Brötchen (Blätterteig)": "Blätterteigbrötchen",
    "Weizenbrot/Weißbrot": "Weißbrot", "Weizentoastbrot/Buttertoastbrot": "Toastbrot (Buttertoast)", "Weizenbrötchen": "Brötchen (Weizen)", "Weizentortilla": "Wrap (Weizentortilla)", "Paniermehl/Semmelbrösel/Semmelmehl": "Paniermehl (Semmelbrösel)", "Eiweißbrot/Proteinbrot": "Eiweißbrot", "Eiweißbrötchen/Proteinbrötchen": "Eiweißbrötchen", "Laugengebäck (Hagelsalz entfernt)": "Laugengebäck ohne Salz",
    "Laugengebäck mit Hagelsalz": "Laugengebäck (Brezel)", "Weizenbaguette": "Baguette",
    # Fisch
    "Köhler/Seelachs": "Seelachs", "Dorsch/Kabeljau": "Kabeljau (Dorsch)", "Alaska-Pollack/Alaska-Seelachs": "Alaska-Seelachs", "Garnele/Granat/Krabbe": "Garnelen (Krabben)", "Goldbutt/Scholle": "Scholle", "Katfisch/Steinbeißer": "Steinbeißer (Katfisch)", "Blei/Brachsen/Brasse": "Brasse (Brachse)", "Barsch/Flussbarsch": "Flussbarsch",
    "Rotbarsch/Goldbarsch": "Rotbarsch", "Edelkrebs/Flusskrebs": "Flusskrebs", "Pilgermuschel/Jakobsmuschel": "Jakobsmuschel", "Pangasius/Schlankwels": "Pangasius", "Heilbutt/Weißer Heilbutt": "Heilbutt", "Felchen/Maräne/Renke/Schnäpel": "Felchen (Renke, Maräne)", "Merlan/Wittling": "Wittling (Merlan)", "Lachs geräuchert (Räucherlachs)": "Räucherlachs",
    "Aal geräuchert (Räucheraal)": "Räucheraal", "Bückling (Hering) heiß geräuchert": "Bückling (geräucherter Hering)", "Surimi (Krebsfleischimitat aus Fischmuskeleiweiß geformt)": "Surimi", "Forelle/Regenbogenforellen-Filet mit Haut": "Forellenfilet mit Haut", "Matjesfilet (Heringsfilet) nordische Art": "Matjesfilet", "Heringsfilet in Tomatencreme/Tomatensauce": "Heringsfilet in Tomatensoße",
    "Kaviar echt (Stör)": "Kaviar", "Kaviarersatz (Seehase)": "Deutscher Kaviar (Seehase)", "Schillerlocken (Dornhai, Bauchlappen, heiß geräuchert)": "Schillerlocken",
    # Fleisch
    "Rind Fleisch, fett- und sehnenfrei (R I)": "Rindfleisch, mager", "Schwein Fleisch, fett- und sehnenfrei (S I)": "Schweinefleisch, mager", "Kalb Fleisch, fett- und sehnenfrei (KA I)": "Kalbfleisch, mager", "Schwein/Rind, Hackfleisch gemischt": "Hackfleisch, gemischt", "Rind/Schwein, Hackfleisch gemischt": "Hackfleisch, gemischt",
    "Schwein Restbug (Teile)": "Schweineschulter", "Schwein Dicker Bug (mit Fett und Schwarte)": "Schweineschulter mit Schwarte", "Schwein Bratenfleisch (Bug mit Fett und Schwarte)": "Schweinebraten mit Schwarte", "Rind Tatar/Schabefleisch": "Tatar (Rind)", "Rind Roastbeef (Rücken)": "Roastbeef (Rind)", "Rind Ochsenschwanz": "Ochsenschwanz",
    "Schwein Schwartenbraten (Krustenbraten)": "Krustenbraten (Schwein)", "Schweinebraten (Pulled Pork)": "Pulled Pork", "Geflügel Dönerfleisch": "Dönerfleisch (Geflügel)", "Hähnchen ganz, entbeint, mit Haut": "Hähnchen, ganz, mit Haut", "Rind Hinterhesse": "Rinderbeinscheibe, hinten", "Rind Vorderhesse": "Rinderbeinscheibe, vorn",
    "Rind Fleisch (Keule) getrocknet": "Trockenfleisch (Rind)", "Schwein Speck, ohne Schwartenzug (S VII)": "Schweinespeck, frisch", "Rind/Schwein, Frikadelle": "Frikadelle, gemischt", "Rind/Schwein, Hacksteak": "Hacksteak, gemischt", "Schwein Kochschinken, Kochpökelware": "Kochschinken", "Schwein Kochschinken, Kochpökelware, geräuchert": "Kochschinken, geräuchert",
    "Schwein Speck/Rückenspeck (grüner Speck)": "Rückenspeck, frisch (grüner Speck)", "Fleischkäse einfach, fein/Original Bayerischer Leberkäse fein": "Leberkäse (Fleischkäse)", "Kaninchen Fleisch": "Kaninchen", "Rebhuhn Fleisch": "Rebhuhn", "Schwein Frühstücksspeck, Rohpökelware, geräuchert": "Bacon (Frühstücksspeck)",
    "Schwein Kochschinken, Kochpökelware, Konserve (Dosenschinken)": "Dosenschinken", "Klippfisch 1/1 trocken (gesalzen, getrocknet)": "Klippfisch (gesalzen, getrocknet)", "Pfefferschote": "Chilischote (Peperoni)", "Tomate Pulver": "Tomatenpulver", "Knoblauch Pulver": "Knoblauchpulver",
    "Teewurst fein/grob/Rügenwalder Art": "Teewurst",
}

# Gibt es ohnehin nur im Glas oder in der Dose
OHNE_ZUSATZ = {"Ajvar", "Sahnemeerrettich", "Meerrettich aus dem Glas", "Meerrettich aus dem Glas, ohne Salz", "Fleischfond", "Sauce Hollandaise", "Bratensoße dunkel", "Meerrettichsoße", "Rollmops", "Bismarckhering", "Brathering", "Bratmakrele", "Apfelmus, gezuckert", "Apfelmus mit Süßstoff",
               "Apfelmark, ungesüßt", "Rote Grütze, gezuckert", "Fruchtsoße, gezuckert", "Wasabi-Paste", "Eingelegter Ingwer (Gari)", "Rotkohl, küchenfertig", "Corned Pork", "Pulled Pork", "Baked Beans (weiße Bohnen in Tomatensoße)"}

# "Köhler/Seelachs, geräuchert": erst der Name aus NAME, dann der Zusatz.
ZUSATZ = re.compile(r"^(.*?),? (gesäuert|geräuchert|gesalzen|getrocknet|milchsauer fermentiert|mariniert|paniert|im Backteig|in Öl|gegrillt, in Öl|getrocknet, in Öl|ungesüßt|gezuckert|in Fruchtsaft|mit Süßungsmitteln|gesäuert, gefüllt)$")

TIER = {"Schwein": "Schweine", "Rind": "Rinder", "Kalb": "Kalbs", "Lamm": "Lamm", "Schaf": "Schaf", "Hammel": "Hammel", "Hähnchen": "Hähnchen", "Pute": "Puten", "Ente": "Enten", "Gans": "Gänse", "Reh": "Reh", "Hirsch": "Hirsch", "Wildschwein": "Wildschwein",
        "Ziege": "Ziegen", "Hase": "Hasen", "Pferd": "Pferde", "Wildkaninchen": "Wildkaninchen", "Rentier": "Rentier", "Suppenhuhn": "Suppenhuhn", "Wildente": "Wildenten", "Geflügel": "Geflügel"}
GANZ = {"Poularde", "Perlhuhn", "Taube", "Wachtel", "Fasan", "Baby-Pute"}
STUECK = [("Bug/Schulter", "Schulter"), ("Hals/Kamm/Nacken", "Nacken"), ("Hals/Nacken/Kamm", "Nacken"), ("Kammsteak", "Nackensteak"), ("Kammbraten", "Nackenbraten"), ("Kamm", "Nacken (Kamm)"), ("Filet/Lende", "Filet (Lende)"), ("Kotelett (Rücken/cranial)", "Kotelett"), ("Kotelett (Rücken)", "Kotelett"),
          ("Unterschale/Schwanzstück", "Unterschale"), ("Unterschale (mit Rolle)", "Unterschale"), ("Oberschale (ohne Deckel)", "Oberschale"), ("Kugel/Nuss", "Nuss"), ("Steak (Rücken)", "Steak"), ("Roastbeef (Rücken)", "Roastbeef"), ("Brustkern/Mittelbrust", "Brust"), ("Gulasch (Bug)", "Gulasch"), ("Gulasch (Restbug)", "Gulasch"), ("Gulasch (Bug, mager)", "Gulasch"),
          ("Gulasch (Hals/Kamm/Nacken)", "Gulasch aus dem Nacken"), ("Bratenfleisch (Bug, mager)", "Braten"), ("Bratenfleisch (Bug)", "Braten"), ("Kochfleisch (Bug)", "Kochfleisch (Schulter)"), ("Schnitzel (Oberschale)", "Schnitzel"), ("Schnitzel (Keule, mager)", "Schnitzel"), ("Schnitzel (Keule)", "Schnitzel"), ("Roulade (Oberschale)", "Roulade"), ("Roulade (Keule)", "Roulade"),
          ("Bauch (wie gewachsen)", "Bauch"), ("Hüfte/Schinkenspeck", "Hüfte"), ("Vordereisbein/Vorderhaxe", "Haxe, vorn (Eisbein)"), ("Hintereisbein/Hinterhaxe", "Haxe, hinten (Eisbein)"), ("Magen/Kutteln", "Kutteln (Magen)"), ("Magen/Gekröse", "Kutteln (Magen)"), ("Flügel, mit Haut", "Flügel mit Haut"), ("Lachsbraten", "Lachsbraten")]

# Zubereitungen vom Genauen zum Allgemeinen. Links das Ende des BLS-Namens, rechts der Zustand in der App. None: Eintrag entfällt.
ENDE = [
    (r"(getrocknet, )?gekocht, (gebraten ohne Fett \(Pfanne\)|gebacken|gegrillt)|eingeweicht, gebraten ohne Fett \(Pfanne\)", None),
    (r"gebraten,? ohne Fett \(Pfanne\)", "gebraten"), (r"gebraten,? ohne Fett \(Ofen\)", "aus dem Ofen"), (r"geschmort ohne Fett", "geschmort"),
    (r"gedünstet|gedämpft|druckgedämpft|gargezogen|gegart", "gedünstet"), (r"pochiert", "pochiert"), (r"gekocht", "gekocht"), (r"gegrillt", "gegrillt"), (r"gebacken( \(Ofen\))?", "aus dem Ofen"), (r"frittiert", "frittiert"),
    (r"geröstet ohne Fett", "geröstet"), (r"getoastet", "getoastet"), (r"(Konserve|Präserve)(, abgetropft)?", "Konserve"), (r"roh", "roh"), (r"gebraten", "gebraten"),
]
ENDE = [(re.compile(r"^(.*?)(?:, ?| )(?:" + p + r")$"), z) for p, z in ENDE]
REIHE = ["roh", "trocken", "wie gekauft", "gekocht", "gedünstet", "pochiert", "gebraten", "geschmort", "aus dem Ofen", "gegrillt", "frittiert", "geröstet", "getoastet", "Konserve"]


def suche(s):
    s = unicodedata.normalize("NFD", s.lower().replace("ß", "ss"))
    return re.sub(r"[^a-z0-9]", "", s)


def fleisch(n):
    """Schwein Hackfleisch -> Schweinehackfleisch, Pute Brust, ohne Haut -> Putenbrust, ohne Haut."""
    m = re.match(r"^([A-ZÄÖÜ][\wäöüß-]+) (.+)$", n)
    if not m:
        return n
    tier, rest = m.groups()
    if tier in GANZ:
        return ("Babypute" if tier == "Baby-Pute" else tier) + re.sub(r"^Fleisch", "", rest)
    if tier not in TIER:
        return n
    for a, b in STUECK:
        if rest.startswith(a) and (len(rest) == len(a) or not rest[len(a)].isalpha()):
            rest = b + rest[len(a):]
            break
    if rest.startswith("Fleisch"):
        vorn = {"Rind": "Rind", "Kalb": "Kalb"}.get(tier, TIER[tier])
        return vorn + rest[0].lower() + rest[1:]
    if not rest[0].isupper():
        return n
    return TIER[tier] + rest[0].lower() + rest[1:]


KORN = {"Hafer": "Hafer", "Weizen": "Weizen", "Hartweizen": "Hartweizen", "Weichweizen": "Weichweizen", "Dinkel": "Dinkel", "Roggen": "Roggen", "Gerste": "Gersten", "Mais": "Mais", "Reis": "Reis", "Hirse": "Hirse", "Braunhirse": "Braunhirse", "Buchweizen": "Buchweizen", "Emmer": "Emmer", "Einkorn": "Einkorn", "Grünkern": "Grünkern"}


def korn(n):
    m = re.match(r"^([A-ZÄÖÜ][\wäöüß]+) (ganzes Korn|[A-ZÄÖÜ][\wäöüß]+)(.*)$", n)
    if not m or m.group(1) not in KORN:
        return n
    a, b, rest = m.groups()
    b = "körner" if b == "ganzes Korn" else b[0].lower() + b[1:]
    return KORN[a] + b + rest


def allgemein(n, g):
    n = re.sub(r",? angereichert mit [^()]*$", "", n)
    n = n.replace("mit Süßungsmitteln", "mit Süßstoff").replace("Süßungsmitteln", "Süßstoff").replace("mit einer Zuckerart und Süßstoff", "mit Zucker und Süßstoff")
    n = n.replace(" (Getränk)", "").replace("mind. 1,5 % bis max. 1,8 % Fett", "1,5 % Fett").replace("< 10 % Fett i. Tr.", "mager")
    n = re.sub(r"\b(mind\.|max\.|höchstens) (?=\d)", "", n)
    n = n.replace("Frischkäsezubereitung Natur", "Frischkäse").replace("Frischkäsezubereitung", "Frischkäse").replace("Speisequarkzubereitung", "Quark").replace("Schmelzkäsezubereitung", "Schmelzkäse").replace("Milchmischgetränk", "Milchgetränk").replace("Gemüse/Kräutern", "Kräutern")
    n = n.replace("Fruchtzubereitung", "Frucht").replace("Vanillezubereitung", "Vanille").replace("Schokoladenzubereitung", "Schokolade").replace("Knuspermüslizubereitung", "Knuspermüsli").replace("Nusszubereitung", "Nuss").replace("Kaffeezubereitung", "Kaffee").replace("getreidezubereitung", "getreide").replace("-Getreidezubereitung", " und Getreide")
    n = n.replace("Dickmilch/Sauermilch", "Dickmilch").replace("Kakao/Schokolade", "Kakao").replace("Kakao/Schoko", "Kakao").replace("aus entrahmter Milch, ", "").replace("Zartbitter-/Halbbitterschokolade", "Zartbitterschokolade")
    n = n.replace("Knuspermüslimischung", "Knuspermüsli").replace("Müslimischung", "Müsli")
    n = n.replace("Nugat/Nougat/Noisette", "Nougat").replace("Milch-/Joghurtcreme", "Milch- oder Joghurtcreme").replace("Tomatensauce", "Tomatensoße").replace(" gesäuert", ", eingelegt").replace(", ,", ",").replace(",,", ",")
    n = re.sub(r" (getrocknet|gezuckert|ungesüßt|gesüßt|geräuchert|gesalzen|ungesalzen|schokoliert|paniert|gehärtet|alkoholfrei|entkoffeiniert|glutenfrei|mariniert|laktosefrei|fettreduziert)\b", r", \1", n)
    n = re.sub(r",\s*,", ",", n)
    n = re.sub(r",? Kochpökelware, geräuchert", ", gepökelt und geräuchert", n)
    n = re.sub(r",? Rohpökelware, geräuchert", ", roh geräuchert", n)
    n = re.sub(r",? Kochpökelware", ", gepökelt", n)
    n = re.sub(r",? Rohpökelware", ", roh gepökelt", n)
    n = re.sub(r",? ,", ",", n.replace(" fettarm, ", " ").replace("fettarm, ", "").replace("mit Schokoladen und Getreide", "mit Schokolade und Getreide").replace("Nearwater/Aqua Plus Getränk", "Wasser mit Geschmack").replace("Rosewein", "Roséwein").replace("Qualitätsschaumwein, Sekt", "Sekt"))
    n = re.sub(r"^Cocktail, (.+)$", r"\1 (Cocktail)", n)
    if g == "M":
        n = re.sub(r"^([\wäöüß-]+), (\d)", r"\1 \2", n)
    if g == "D":
        n = re.sub(r"^([^\s/]+)/(\S+)", lambda m: f"{m.group(1)} ({m.group(2).rstrip(',').replace('/', ', ')})" + ("," if m.group(2).endswith(",") else ""), n).replace(" frittiert", "")
    # Doppelnamen: "Whisky/Whiskey" wird "Whisky (Whiskey)"
    if "/" in n and "(" not in n and not re.search(r"\d/|-/|/-", n):
        m = re.match(r"^([^,/]+)/([^,]+)(.*)$", n)
        if m and m.group(2)[0].isupper():
            n = f"{m.group(1).strip()} ({m.group(2).replace('/', ', ')}){m.group(3)}"
    return re.sub(r"\s+", " ", n).strip(" ,")


TEIGART = re.compile(r" \((?:[\w-]*(?:teig|masse|Teig|Masse)[\w ,-]*|Biskuit|Wiener Boden[\w ]*)\)")


def lesen(pfad):
    for z in open(pfad, encoding="utf-8"):
        f = z.rstrip("\n").split("\t")
        yield f[0], f[1], f[2:]


def main(quelle, ziel):
    alle = list(lesen(quelle))
    namen = {n for _, n, _ in alle}
    zahl = {"Gerichte": 0, "Tiefkühl": 0, "Industrie": 0, "Zubereitung": 0, "Doppelt": 0}
    offen = []
    for code, name, werte in alle:
        g = code[0]
        if g in "XY":
            if code in FERTIG:
                n, _, z = FERTIG[code].partition("|")
                offen.append([code, n, z, name, werte])
            elif FERTIG_MUSTER.search(name) and not re.search("teig", name):
                offen.append([code, re.sub(r" (gegart|gebacken)$", "", name).replace("mit Tomatensauce, ", "mit "), "", name, werte])
            else:
                zahl["Gerichte"] += 1
            continue
        if WEG.search(name):
            zahl["Industrie"] += 1
            continue
        kalt = "tiefgefroren" in name
        rest = name
        if kalt:
            ohne = re.sub(r",? tiefgefroren", "", name)
            if any(x in namen for x in (ohne, ohne + " roh", ohne + ", roh", ohne.replace(", ", " ", 1))) or any(n.startswith(re.split(r",? (roh|geko|gebr|gegr|gesch|gedü|geba|gedä|poch|frit)", ohne)[0]) and "tiefgefroren" not in n for n in namen):
                zahl["Tiefkühl"] += 1
                continue
            rest = ohne
        zustand = ""
        for muster, z in ENDE:
            m = muster.match(rest)
            if m:
                rest, zustand = m.group(1).strip(" ,"), z
                break
        if zustand is None:
            zahl["Zubereitung"] += 1
            continue
        if rest.endswith(" abgetropft"):
            rest = rest[:-11].strip(" ,")
        # Hülsenfrüchte: "reif" heißt getrocknet, wie im Beutel gekauft.
        if re.search(r",? reif$", rest) and g in "GH":
            rest = re.sub(r",? reif$", "", rest)
            zustand = zustand or "trocken"
        satt = re.sub(r",? angereichert mit [^()]*$", "", rest)  # Zugesetzte Vitamine zeigt die App nicht, die Zeilen wären doppelt
        if rest in NAME or satt in NAME:
            n = NAME[rest] if rest in NAME else NAME[satt]
            if not n:
                zahl["Doppelt"] += 1
                continue
        elif name in NAME:
            n, zustand = NAME[name], ""
        elif (z := ZUSATZ.match(satt)) and NAME.get(z.group(1)):
            n = NAME[z.group(1)] + ", " + z.group(2).replace("gesäuert", "eingelegt").replace("mit Süßungsmitteln", "mit Süßstoff")
        else:
            n = rest
            if g in "UVW":
                n = fleisch(n)
            if g == "C":
                n = korn(n)
            if g == "D":
                n = TEIGART.sub("", n)
            n = allgemein(n, g)
        if zustand == "Konserve" and g in "FTUVWR":  # Obst und Fisch in der Dose sind eigene Produkte, keine Zubereitung
            n, zustand = n + ("" if n in OHNE_ZUSATZ else " (Konserve)"), ""
        if kalt and "tiefgekühlt" not in n:
            n += ", tiefgekühlt"
        offen.append([code, n, zustand, name, werte])

    # D: Teigart nur weglassen, wenn der Name eindeutig bleibt
    zaehl = {}
    for e in offen:
        zaehl.setdefault((e[1], e[2]), []).append(e)
    for (n, z), l in zaehl.items():
        if len(l) > 1 and l[0][0][0] == "D":
            for e in l:
                e[1] = allgemein(e[3], "D")

    gruppen = {}
    for e in offen:
        gruppen.setdefault(("X" if e[0][0] in "XY" else "G" if e[0][0] in "GH" else e[0][0], e[1]), []).append(e)
    fertig = []
    for (g, n), l in gruppen.items():
        nach = {}
        for e in l:
            if e[2] in nach:
                zahl["Doppelt"] += 1
            else:
                nach[e[2]] = e
        # Höchstens das, was man in der Küche unterscheidet
        if "gekocht" in nach:
            for z in ("gedünstet", "pochiert") + (("geschmort",) if g not in "UV" else ()):
                zahl["Zubereitung"] += nach.pop(z, None) is not None
        elif "gedünstet" in nach:
            for z in ("pochiert",) + (("geschmort",) if g not in "UV" else ()):
                zahl["Zubereitung"] += nach.pop(z, None) is not None
        if "gebraten" in nach and g in "UVTWEH":
            zahl["Zubereitung"] += nach.pop("aus dem Ofen", None) is not None
        if len(nach) == 1 and "roh" not in nach and "trocken" not in nach:
            z, e = next(iter(nach.items()))
            if z and not (z == "aus dem Ofen" and g in "VWUD"):  # nur eine zubereitete Form: gehört in den Namen
                e[1], e[2] = n if n in OHNE_ZUSATZ or g == "D" else f"{n} (Konserve)" if z == "Konserve" else f"{n}, {z}", ""
            elif z:
                e[2] = ""
        elif "" in nach and len(nach) > 1:
            nach[""][2] = "roh" if "roh" not in nach and g in "UVTGFK" and "geräuchert" not in n and "gepökelt" not in n else "wie gekauft"
        fertig += nach.values()

    kopf = {}
    for i, e in enumerate(fertig):
        kopf.setdefault(e[1], i)
    fertig.sort(key=lambda e: (kopf[e[1]], REIHE.index(e[2]) if e[2] in REIHE else -1))
    with open(ziel, "w", encoding="utf-8", newline="\n") as aus:
        for code, n, z, alt, werte in fertig:
            schon = suche(n)
            auch = [w for w in re.split(r"[ ,/()]+", alt) if len(w) > 2 and suche(w) and suche(w) not in schon and not re.fullmatch(r"\d.*|ohne|Fett|Pfanne|Ofen|abgetropft|mind\.|max\.|mit|und|Tr\.|gebraten|gekocht|gedünstet|gegrillt|geschmort|gebacken|roh|Konserve", w)]
            aus.write("\t".join([code, n, z, " ".join(dict.fromkeys(auch))] + werte) + "\n")
    print(len(alle), "Einträge gelesen,", zahl)
    print(len(fertig), "Einträge,", len({e[1] for e in fertig}), "Lebensmittel")


main(sys.argv[1], sys.argv[2])
