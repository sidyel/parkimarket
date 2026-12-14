# Référentiels : listes initiales

Contenu des migrations `V9`, `V10` et `V12` (corrections de la relecture). Les ajouts faits ensuite par l'écran d'administration n'y figurent pas.
Les corrections se font par une nouvelle migration (les migrations commitées ne sont pas modifiées).

Seuls les catégories, villes et quartiers ont un slug enregistré (utilisé dans les adresses). Pour les marques,
modèles et équipements, le slug indiqué est calculé à partir du nom : il n'est pas en base.

Total : 54 villes, 69 quartiers, 20 marques, 109 modèles, 8 catégories, 14 équipements.

## Catégories (8)

| Nom | Slug |
| --- | --- |
| Citadine | `citadine` |
| Berline | `berline` |
| SUV | `suv` |
| 4x4 | `4x4` |
| Pick-up | `pick-up` |
| Utilitaire | `utilitaire` |
| Minibus | `minibus` |
| Luxe | `luxe` |

## Villes (54)

| Région | Ville | Slug | Quartiers |
| --- | --- | --- | --- |
| Dakar | Dakar | `dakar` | 35 |
| Dakar | Guédiawaye | `guediawaye` | 3 |
| Dakar | Keur Massar | `keur-massar` | 2 |
| Dakar | Pikine | `pikine` | 4 |
| Dakar | Rufisque | `rufisque` | 3 |
| Diourbel | Bambey | `bambey` | 0 |
| Diourbel | Diourbel | `diourbel` | 0 |
| Diourbel | Mbacké | `mbacke` | 0 |
| Diourbel | Touba | `touba` | 3 |
| Fatick | Fatick | `fatick` | 0 |
| Fatick | Foundiougne | `foundiougne` | 0 |
| Fatick | Gossas | `gossas` | 0 |
| Kaffrine | Birkelane | `birkelane` | 0 |
| Kaffrine | Kaffrine | `kaffrine` | 0 |
| Kaffrine | Koungheul | `koungheul` | 0 |
| Kaffrine | Malem Hodar | `malem-hodar` | 0 |
| Kaolack | Guinguinéo | `guinguineo` | 0 |
| Kaolack | Kaolack | `kaolack` | 3 |
| Kaolack | Nioro du Rip | `nioro-du-rip` | 0 |
| Kédougou | Kédougou | `kedougou` | 0 |
| Kédougou | Salémata | `salemata` | 0 |
| Kédougou | Saraya | `saraya` | 0 |
| Kolda | Kolda | `kolda` | 0 |
| Kolda | Médina Yoro Foulah | `medina-yoro-foulah` | 0 |
| Kolda | Vélingara | `velingara` | 0 |
| Louga | Kébémer | `kebemer` | 0 |
| Louga | Linguère | `linguere` | 0 |
| Louga | Louga | `louga` | 0 |
| Matam | Kanel | `kanel` | 0 |
| Matam | Matam | `matam` | 0 |
| Matam | Ourossogui | `ourossogui` | 0 |
| Matam | Ranérou | `ranerou` | 0 |
| Saint-Louis | Dagana | `dagana` | 0 |
| Saint-Louis | Podor | `podor` | 0 |
| Saint-Louis | Richard-Toll | `richard-toll` | 0 |
| Saint-Louis | Saint-Louis | `saint-louis` | 5 |
| Sédhiou | Bounkiling | `bounkiling` | 0 |
| Sédhiou | Goudomp | `goudomp` | 0 |
| Sédhiou | Sédhiou | `sedhiou` | 0 |
| Tambacounda | Bakel | `bakel` | 0 |
| Tambacounda | Goudiry | `goudiry` | 0 |
| Tambacounda | Koumpentoum | `koumpentoum` | 0 |
| Tambacounda | Tambacounda | `tambacounda` | 0 |
| Thiès | Diass | `diass` | 1 |
| Thiès | Joal-Fadiouth | `joal-fadiouth` | 0 |
| Thiès | Mbour | `mbour` | 3 |
| Thiès | Saly | `saly` | 0 |
| Thiès | Somone | `somone` | 0 |
| Thiès | Thiès | `thies` | 4 |
| Thiès | Tivaouane | `tivaouane` | 0 |
| Ziguinchor | Bignona | `bignona` | 0 |
| Ziguinchor | Cap Skirring | `cap-skirring` | 0 |
| Ziguinchor | Oussouye | `oussouye` | 0 |
| Ziguinchor | Ziguinchor | `ziguinchor` | 3 |

## Quartiers, par ville

### Dakar (35)

| Quartier | Slug |
| --- | --- |
| Almadies | `almadies` |
| Biscuiterie | `biscuiterie` |
| Cambérène | `camberene` |
| Castors | `castors` |
| Cité Keur Gorgui | `cite-keur-gorgui` |
| Colobane | `colobane` |
| Dieuppeul | `dieuppeul` |
| Fann | `fann` |
| Fass | `fass` |
| Grand Dakar | `grand-dakar` |
| Grand Yoff | `grand-yoff` |
| Gueule Tapée | `gueule-tapee` |
| Hann Bel-Air | `hann-bel-air` |
| HLM | `hlm` |
| Liberté 6 | `liberte-6` |
| Mamelles | `mamelles` |
| Maristes | `maristes` |
| Médina | `medina` |
| Mermoz | `mermoz` |
| Ngor | `ngor` |
| Nord Foire | `nord-foire` |
| Ouakam | `ouakam` |
| Ouest Foire | `ouest-foire` |
| Parcelles Assainies | `parcelles-assainies` |
| Patte d'Oie | `patte-d-oie` |
| Plateau | `plateau` |
| Point E | `point-e` |
| Sacré-Cœur | `sacre-coeur` |
| Sicap Amitié | `sicap-amitie` |
| Sicap Baobab | `sicap-baobab` |
| Sicap Liberté | `sicap-liberte` |
| Sud Foire | `sud-foire` |
| VDN | `vdn` |
| Yoff | `yoff` |
| Zone de Captage | `zone-de-captage` |

### Guédiawaye (3)

| Quartier | Slug |
| --- | --- |
| Golf Sud | `golf-sud` |
| Sam Notaire | `sam-notaire` |
| Wakhinane | `wakhinane` |

### Keur Massar (2)

| Quartier | Slug |
| --- | --- |
| Malika | `malika` |
| Yeumbeul | `yeumbeul` |

### Pikine (4)

| Quartier | Slug |
| --- | --- |
| Dalifort | `dalifort` |
| Guinaw Rails | `guinaw-rails` |
| Mbao | `mbao` |
| Thiaroye | `thiaroye` |

### Rufisque (3)

| Quartier | Slug |
| --- | --- |
| Bargny | `bargny` |
| Diamniadio | `diamniadio` |
| Sébikotane | `sebikotane` |

### Touba (3)

| Quartier | Slug |
| --- | --- |
| Darou Khoudoss | `darou-khoudoss` |
| Darou Miname | `darou-miname` |
| Ndamatou | `ndamatou` |

### Kaolack (3)

| Quartier | Slug |
| --- | --- |
| Kasnack | `kasnack` |
| Léona | `leona` |
| Médina Baye | `medina-baye` |

### Saint-Louis (5)

| Quartier | Slug |
| --- | --- |
| Guet Ndar | `guet-ndar` |
| Hydrobase | `hydrobase` |
| Île Nord | `ile-nord` |
| Île Sud | `ile-sud` |
| Sor | `sor` |

### Diass (1)

| Quartier | Slug |
| --- | --- |
| Aéroport AIBD | `aeroport-aibd` |

### Mbour (3)

| Quartier | Slug |
| --- | --- |
| Escale | `escale` |
| Grand Mbour | `grand-mbour` |
| Médine | `medine` |

### Thiès (4)

| Quartier | Slug |
| --- | --- |
| Escale | `escale` |
| Grand Standing | `grand-standing` |
| Mbour 1 | `mbour-1` |
| Randoulène | `randoulene` |

### Ziguinchor (3)

| Quartier | Slug |
| --- | --- |
| Boucotte | `boucotte` |
| Escale | `escale` |
| Kandé | `kande` |

Villes sans quartier : Bambey, Diourbel, Mbacké, Fatick, Foundiougne, Gossas, Birkelane, Kaffrine, Koungheul, Malem Hodar, Guinguinéo, Nioro du Rip, Kédougou, Salémata, Saraya, Kolda, Médina Yoro Foulah, Vélingara, Kébémer, Linguère, Louga, Kanel, Matam, Ourossogui, Ranérou, Dagana, Podor, Richard-Toll, Bounkiling, Goudomp, Sédhiou, Bakel, Goudiry, Koumpentoum, Tambacounda, Joal-Fadiouth, Saly, Somone, Tivaouane, Bignona, Cap Skirring, Oussouye.

## Marques (20)

| Marque | Slug (calculé) | Modèles |
| --- | --- | --- |
| Audi | `audi` | 3 |
| BMW | `bmw` | 4 |
| Chevrolet | `chevrolet` | 1 |
| Dacia | `dacia` | 3 |
| Ford | `ford` | 7 |
| Honda | `honda` | 3 |
| Hyundai | `hyundai` | 10 |
| Isuzu | `isuzu` | 1 |
| Jeep | `jeep` | 2 |
| Kia | `kia` | 7 |
| Land Rover | `land-rover` | 4 |
| Lexus | `lexus` | 3 |
| Mercedes-Benz | `mercedes-benz` | 7 |
| Mitsubishi | `mitsubishi` | 5 |
| Nissan | `nissan` | 7 |
| Peugeot | `peugeot` | 9 |
| Renault | `renault` | 8 |
| Suzuki | `suzuki` | 5 |
| Toyota | `toyota` | 15 |
| Volkswagen | `volkswagen` | 5 |

## Modèles, par marque

### Audi (3)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| A4 | `a4` | Luxe |
| Q5 | `q5` | Luxe |
| Q7 | `q7` | Luxe |

### BMW (4)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| Série 3 | `serie-3` | Luxe |
| Série 5 | `serie-5` | Luxe |
| X3 | `x3` | Luxe |
| X5 | `x5` | Luxe |

### Chevrolet (1)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| Captiva | `captiva` | SUV |

### Dacia (3)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| Sandero | `sandero` | Citadine |
| Logan MCV | `logan-mcv` | Berline |
| Duster | `duster` | SUV |

### Ford (7)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| Fiesta | `fiesta` | Citadine |
| Focus | `focus` | Berline |
| EcoSport | `ecosport` | SUV |
| Explorer | `explorer` | SUV |
| Everest | `everest` | 4x4 |
| Ranger | `ranger` | Pick-up |
| Transit | `transit` | Utilitaire |

### Honda (3)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| Accord | `accord` | Berline |
| Civic | `civic` | Berline |
| CR-V | `cr-v` | SUV |

### Hyundai (10)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| i10 | `i10` | Citadine |
| i20 | `i20` | Citadine |
| Accent | `accent` | Berline |
| Elantra | `elantra` | Berline |
| Creta | `creta` | SUV |
| Santa Fe | `santa-fe` | SUV |
| Tucson | `tucson` | SUV |
| Porter | `porter` | Utilitaire |
| County | `county` | Minibus |
| H-1 | `h-1` | Minibus |

### Isuzu (1)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| D-Max | `d-max` | Pick-up |

### Jeep (2)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| Grand Cherokee | `grand-cherokee` | 4x4 |
| Wrangler | `wrangler` | 4x4 |

### Kia (7)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| Picanto | `picanto` | Citadine |
| Rio | `rio` | Citadine |
| Cerato | `cerato` | Berline |
| Seltos | `seltos` | SUV |
| Sorento | `sorento` | SUV |
| Sportage | `sportage` | SUV |
| K2700 | `k2700` | Utilitaire |

### Land Rover (4)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| Defender | `defender` | 4x4 |
| Discovery | `discovery` | 4x4 |
| Range Rover | `range-rover` | Luxe |
| Range Rover Sport | `range-rover-sport` | Luxe |

### Lexus (3)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| ES | `es` | Luxe |
| LX | `lx` | Luxe |
| RX | `rx` | Luxe |

### Mercedes-Benz (7)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| Classe V | `classe-v` | Minibus |
| Sprinter | `sprinter` | Minibus |
| Classe C | `classe-c` | Luxe |
| Classe E | `classe-e` | Luxe |
| Classe G | `classe-g` | Luxe |
| Classe S | `classe-s` | Luxe |
| GLE | `gle` | Luxe |

### Mitsubishi (5)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| ASX | `asx` | SUV |
| Outlander | `outlander` | SUV |
| Pajero | `pajero` | 4x4 |
| L200 | `l200` | Pick-up |
| Canter | `canter` | Utilitaire |

### Nissan (7)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| Micra | `micra` | Citadine |
| Sunny | `sunny` | Berline |
| Qashqai | `qashqai` | SUV |
| X-Trail | `x-trail` | SUV |
| Patrol | `patrol` | 4x4 |
| Navara | `navara` | Pick-up |
| Urvan | `urvan` | Minibus |

### Peugeot (9)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| 208 | `208` | Citadine |
| 301 | `301` | Berline |
| 308 | `308` | Berline |
| 2008 | `2008` | SUV |
| 3008 | `3008` | SUV |
| 5008 | `5008` | SUV |
| Boxer | `boxer` | Utilitaire |
| Expert | `expert` | Utilitaire |
| Partner | `partner` | Utilitaire |

### Renault (8)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| Clio | `clio` | Citadine |
| Logan | `logan` | Berline |
| Symbol | `symbol` | Berline |
| Duster | `duster` | SUV |
| Kadjar | `kadjar` | SUV |
| Kangoo | `kangoo` | Utilitaire |
| Master | `master` | Utilitaire |
| Trafic | `trafic` | Utilitaire |

### Suzuki (5)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| Celerio | `celerio` | Citadine |
| Dzire | `dzire` | Citadine |
| Swift | `swift` | Citadine |
| Jimny | `jimny` | SUV |
| Vitara | `vitara` | SUV |

### Toyota (15)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| Starlet | `starlet` | Citadine |
| Yaris | `yaris` | Citadine |
| Avensis | `avensis` | Berline |
| Camry | `camry` | Berline |
| Corolla | `corolla` | Berline |
| Fortuner | `fortuner` | SUV |
| RAV4 | `rav4` | SUV |
| Rush | `rush` | SUV |
| Urban Cruiser | `urban-cruiser` | SUV |
| Land Cruiser | `land-cruiser` | 4x4 |
| Land Cruiser Prado | `land-cruiser-prado` | 4x4 |
| Hilux | `hilux` | Pick-up |
| Land Cruiser Pick-up | `land-cruiser-pick-up` | Pick-up |
| Coaster | `coaster` | Minibus |
| Hiace | `hiace` | Minibus |

### Volkswagen (5)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| Golf | `golf` | Citadine |
| Polo | `polo` | Citadine |
| Passat | `passat` | Berline |
| Tiguan | `tiguan` | SUV |
| Touareg | `touareg` | SUV |

## Équipements (14)

| Équipement | Slug (calculé) |
| --- | --- |
| ABS | `abs` |
| Airbags | `airbags` |
| Attelage | `attelage` |
| Bluetooth | `bluetooth` |
| Caméra de recul | `camera-de-recul` |
| GPS intégré | `gps-integre` |
| Porte-bagages | `porte-bagages` |
| Prise USB | `prise-usb` |
| Radar de stationnement | `radar-de-stationnement` |
| Régulateur de vitesse | `regulateur-de-vitesse` |
| Sièges en cuir | `sieges-en-cuir` |
| Toit ouvrant | `toit-ouvrant` |
| Vitres électriques | `vitres-electriques` |
| Wi-Fi à bord | `wi-fi-a-bord` |
