# Référentiels : listes initiales

Contenu des migrations `V9`, `V10`, `V12` (corrections de la relecture) et `V19` (nombre de places, **à relire** :
il préremplit la fiche véhicule, qui reste modifiable). Les ajouts faits ensuite par l'écran d'administration n'y figurent pas.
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

| Modèle | Slug (calculé) | Catégorie | Places |
| --- | --- | --- | --- |
| A4 | `a4` | Luxe | 5 |
| Q5 | `q5` | Luxe | 5 |
| Q7 | `q7` | Luxe | 7 |

### BMW (4)

| Modèle | Slug (calculé) | Catégorie | Places |
| --- | --- | --- | --- |
| Série 3 | `serie-3` | Luxe | 5 |
| Série 5 | `serie-5` | Luxe | 5 |
| X3 | `x3` | Luxe | 5 |
| X5 | `x5` | Luxe | 5 |

### Chevrolet (1)

| Modèle | Slug (calculé) | Catégorie | Places |
| --- | --- | --- | --- |
| Captiva | `captiva` | SUV | 7 |

### Dacia (3)

| Modèle | Slug (calculé) | Catégorie | Places |
| --- | --- | --- | --- |
| Sandero | `sandero` | Citadine | 5 |
| Logan MCV | `logan-mcv` | Berline | 5 |
| Duster | `duster` | SUV | 5 |

### Ford (7)

| Modèle | Slug (calculé) | Catégorie | Places |
| --- | --- | --- | --- |
| Fiesta | `fiesta` | Citadine | 5 |
| Focus | `focus` | Berline | 5 |
| EcoSport | `ecosport` | SUV | 5 |
| Explorer | `explorer` | SUV | 7 |
| Everest | `everest` | 4x4 | 7 |
| Ranger | `ranger` | Pick-up | 5 |
| Transit | `transit` | Utilitaire | 3 |

### Honda (3)

| Modèle | Slug (calculé) | Catégorie | Places |
| --- | --- | --- | --- |
| Accord | `accord` | Berline | 5 |
| Civic | `civic` | Berline | 5 |
| CR-V | `cr-v` | SUV | 5 |

### Hyundai (10)

| Modèle | Slug (calculé) | Catégorie | Places |
| --- | --- | --- | --- |
| i10 | `i10` | Citadine | 5 |
| i20 | `i20` | Citadine | 5 |
| Accent | `accent` | Berline | 5 |
| Elantra | `elantra` | Berline | 5 |
| Creta | `creta` | SUV | 5 |
| Santa Fe | `santa-fe` | SUV | 7 |
| Tucson | `tucson` | SUV | 5 |
| Porter | `porter` | Utilitaire | 3 |
| County | `county` | Minibus | 29 |
| H-1 | `h-1` | Minibus | 12 |

### Isuzu (1)

| Modèle | Slug (calculé) | Catégorie | Places |
| --- | --- | --- | --- |
| D-Max | `d-max` | Pick-up | 5 |

### Jeep (2)

| Modèle | Slug (calculé) | Catégorie | Places |
| --- | --- | --- | --- |
| Grand Cherokee | `grand-cherokee` | 4x4 | 5 |
| Wrangler | `wrangler` | 4x4 | 5 |

### Kia (7)

| Modèle | Slug (calculé) | Catégorie | Places |
| --- | --- | --- | --- |
| Picanto | `picanto` | Citadine | 5 |
| Rio | `rio` | Citadine | 5 |
| Cerato | `cerato` | Berline | 5 |
| Seltos | `seltos` | SUV | 5 |
| Sorento | `sorento` | SUV | 7 |
| Sportage | `sportage` | SUV | 5 |
| K2700 | `k2700` | Utilitaire | 3 |

### Land Rover (4)

| Modèle | Slug (calculé) | Catégorie | Places |
| --- | --- | --- | --- |
| Defender | `defender` | 4x4 | 5 |
| Discovery | `discovery` | 4x4 | 7 |
| Range Rover | `range-rover` | Luxe | 5 |
| Range Rover Sport | `range-rover-sport` | Luxe | 5 |

### Lexus (3)

| Modèle | Slug (calculé) | Catégorie | Places |
| --- | --- | --- | --- |
| ES | `es` | Luxe | 5 |
| LX | `lx` | Luxe | 7 |
| RX | `rx` | Luxe | 5 |

### Mercedes-Benz (7)

| Modèle | Slug (calculé) | Catégorie | Places |
| --- | --- | --- | --- |
| Classe V | `classe-v` | Minibus | 7 |
| Sprinter | `sprinter` | Minibus | 19 |
| Classe C | `classe-c` | Luxe | 5 |
| Classe E | `classe-e` | Luxe | 5 |
| Classe G | `classe-g` | Luxe | 5 |
| Classe S | `classe-s` | Luxe | 5 |
| GLE | `gle` | Luxe | 5 |

### Mitsubishi (5)

| Modèle | Slug (calculé) | Catégorie | Places |
| --- | --- | --- | --- |
| ASX | `asx` | SUV | 5 |
| Outlander | `outlander` | SUV | 7 |
| Pajero | `pajero` | 4x4 | 7 |
| L200 | `l200` | Pick-up | 5 |
| Canter | `canter` | Utilitaire | 3 |

### Nissan (7)

| Modèle | Slug (calculé) | Catégorie | Places |
| --- | --- | --- | --- |
| Micra | `micra` | Citadine | 5 |
| Sunny | `sunny` | Berline | 5 |
| Qashqai | `qashqai` | SUV | 5 |
| X-Trail | `x-trail` | SUV | 5 |
| Patrol | `patrol` | 4x4 | 7 |
| Navara | `navara` | Pick-up | 5 |
| Urvan | `urvan` | Minibus | 15 |

### Peugeot (9)

| Modèle | Slug (calculé) | Catégorie | Places |
| --- | --- | --- | --- |
| 208 | `208` | Citadine | 5 |
| 301 | `301` | Berline | 5 |
| 308 | `308` | Berline | 5 |
| 2008 | `2008` | SUV | 5 |
| 3008 | `3008` | SUV | 5 |
| 5008 | `5008` | SUV | 7 |
| Boxer | `boxer` | Utilitaire | 3 |
| Expert | `expert` | Utilitaire | 3 |
| Partner | `partner` | Utilitaire | 2 |

### Renault (8)

| Modèle | Slug (calculé) | Catégorie | Places |
| --- | --- | --- | --- |
| Clio | `clio` | Citadine | 5 |
| Logan | `logan` | Berline | 5 |
| Symbol | `symbol` | Berline | 5 |
| Duster | `duster` | SUV | 5 |
| Kadjar | `kadjar` | SUV | 5 |
| Kangoo | `kangoo` | Utilitaire | 5 |
| Master | `master` | Utilitaire | 3 |
| Trafic | `trafic` | Utilitaire | 3 |

### Suzuki (5)

| Modèle | Slug (calculé) | Catégorie | Places |
| --- | --- | --- | --- |
| Celerio | `celerio` | Citadine | 5 |
| Dzire | `dzire` | Citadine | 5 |
| Swift | `swift` | Citadine | 5 |
| Jimny | `jimny` | SUV | 4 |
| Vitara | `vitara` | SUV | 5 |

### Toyota (15)

| Modèle | Slug (calculé) | Catégorie | Places |
| --- | --- | --- | --- |
| Starlet | `starlet` | Citadine | 5 |
| Yaris | `yaris` | Citadine | 5 |
| Avensis | `avensis` | Berline | 5 |
| Camry | `camry` | Berline | 5 |
| Corolla | `corolla` | Berline | 5 |
| Fortuner | `fortuner` | SUV | 7 |
| RAV4 | `rav4` | SUV | 5 |
| Rush | `rush` | SUV | 7 |
| Urban Cruiser | `urban-cruiser` | SUV | 5 |
| Land Cruiser | `land-cruiser` | 4x4 | 7 |
| Land Cruiser Prado | `land-cruiser-prado` | 4x4 | 7 |
| Hilux | `hilux` | Pick-up | 5 |
| Land Cruiser Pick-up | `land-cruiser-pick-up` | Pick-up | 3 |
| Coaster | `coaster` | Minibus | 30 |
| Hiace | `hiace` | Minibus | 15 |

### Volkswagen (5)

| Modèle | Slug (calculé) | Catégorie | Places |
| --- | --- | --- | --- |
| Golf | `golf` | Citadine | 5 |
| Polo | `polo` | Citadine | 5 |
| Passat | `passat` | Berline | 5 |
| Tiguan | `tiguan` | SUV | 5 |
| Touareg | `touareg` | SUV | 5 |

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
