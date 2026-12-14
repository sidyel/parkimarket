# Référentiels : listes initiales à relire

Contenu des migrations `V9` et `V10`. Les ajouts faits ensuite par l'écran d'administration n'y figurent pas.
Les corrections se font par une nouvelle migration (les migrations commitées ne sont pas modifiées).

Seuls les catégories, villes et quartiers ont un slug enregistré (utilisé dans les adresses). Pour les marques,
modèles et équipements, le slug indiqué est calculé à partir du nom : il n'est pas en base.

Total : 51 villes, 53 quartiers, 15 marques, 98 modèles, 6 catégories, 16 équipements.

## Catégories (6)

| Nom | Slug |
| --- | --- |
| Citadine | `citadine` |
| SUV | `suv` |
| 4x4 | `4x4` |
| Utilitaire | `utilitaire` |
| Minibus | `minibus` |
| Luxe | `luxe` |

## Villes (51)

| Région | Ville | Slug | Quartiers |
| --- | --- | --- | --- |
| Dakar | Dakar | `dakar` | 22 |
| Dakar | Guédiawaye | `guediawaye` | 3 |
| Dakar | Keur Massar | `keur-massar` | 0 |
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

### Dakar (22)

| Quartier | Slug |
| --- | --- |
| Almadies | `almadies` |
| Fann | `fann` |
| Grand Dakar | `grand-dakar` |
| Grand Yoff | `grand-yoff` |
| Hann Bel-Air | `hann-bel-air` |
| HLM | `hlm` |
| Liberté 6 | `liberte-6` |
| Mamelles | `mamelles` |
| Médina | `medina` |
| Mermoz | `mermoz` |
| Ngor | `ngor` |
| Nord Foire | `nord-foire` |
| Ouakam | `ouakam` |
| Parcelles Assainies | `parcelles-assainies` |
| Patte d'Oie | `patte-d-oie` |
| Plateau | `plateau` |
| Point E | `point-e` |
| Sacré-Cœur | `sacre-coeur` |
| Sicap Baobab | `sicap-baobab` |
| Sud Foire | `sud-foire` |
| VDN | `vdn` |
| Yoff | `yoff` |

### Guédiawaye (3)

| Quartier | Slug |
| --- | --- |
| Golf Sud | `golf-sud` |
| Sam Notaire | `sam-notaire` |
| Wakhinane | `wakhinane` |

### Pikine (4)

| Quartier | Slug |
| --- | --- |
| Guinaw Rails | `guinaw-rails` |
| Mbao | `mbao` |
| Thiaroye | `thiaroye` |
| Yeumbeul | `yeumbeul` |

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

Villes sans quartier : Keur Massar, Bambey, Diourbel, Mbacké, Fatick, Foundiougne, Gossas, Birkelane, Kaffrine, Koungheul, Malem Hodar, Guinguinéo, Nioro du Rip, Kédougou, Salémata, Saraya, Kolda, Médina Yoro Foulah, Vélingara, Kébémer, Linguère, Louga, Kanel, Matam, Ranérou, Dagana, Podor, Richard-Toll, Bounkiling, Goudomp, Sédhiou, Bakel, Goudiry, Koumpentoum, Tambacounda, Saly, Somone, Tivaouane, Bignona, Cap Skirring, Oussouye.

## Marques (15)

| Marque | Slug (calculé) | Modèles |
| --- | --- | --- |
| BMW | `bmw` | 4 |
| Dacia | `dacia` | 3 |
| Ford | `ford` | 7 |
| Hyundai | `hyundai` | 10 |
| Kia | `kia` | 7 |
| Land Rover | `land-rover` | 4 |
| Lexus | `lexus` | 3 |
| Mercedes-Benz | `mercedes-benz` | 7 |
| Mitsubishi | `mitsubishi` | 5 |
| Nissan | `nissan` | 7 |
| Peugeot | `peugeot` | 9 |
| Renault | `renault` | 8 |
| Suzuki | `suzuki` | 5 |
| Toyota | `toyota` | 14 |
| Volkswagen | `volkswagen` | 5 |

## Modèles, par marque

### BMW (4)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| Série 3 | `serie-3` | Luxe |
| Série 5 | `serie-5` | Luxe |
| X3 | `x3` | Luxe |
| X5 | `x5` | Luxe |

### Dacia (3)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| Logan MCV | `logan-mcv` | Citadine |
| Sandero | `sandero` | Citadine |
| Duster Stepway | `duster-stepway` | SUV |

### Ford (7)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| Fiesta | `fiesta` | Citadine |
| Focus | `focus` | Citadine |
| EcoSport | `ecosport` | SUV |
| Explorer | `explorer` | SUV |
| Everest | `everest` | 4x4 |
| Ranger | `ranger` | 4x4 |
| Transit | `transit` | Utilitaire |

### Hyundai (10)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| Accent | `accent` | Citadine |
| Elantra | `elantra` | Citadine |
| i10 | `i10` | Citadine |
| i20 | `i20` | Citadine |
| Creta | `creta` | SUV |
| Santa Fe | `santa-fe` | SUV |
| Tucson | `tucson` | SUV |
| Porter | `porter` | Utilitaire |
| County | `county` | Minibus |
| H-1 | `h-1` | Minibus |

### Kia (7)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| Cerato | `cerato` | Citadine |
| Picanto | `picanto` | Citadine |
| Rio | `rio` | Citadine |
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
| L200 | `l200` | 4x4 |
| Pajero | `pajero` | 4x4 |
| Canter | `canter` | Utilitaire |

### Nissan (7)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| Micra | `micra` | Citadine |
| Sunny | `sunny` | Citadine |
| Qashqai | `qashqai` | SUV |
| X-Trail | `x-trail` | SUV |
| Navara | `navara` | 4x4 |
| Patrol | `patrol` | 4x4 |
| Urvan | `urvan` | Minibus |

### Peugeot (9)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| 208 | `208` | Citadine |
| 301 | `301` | Citadine |
| 308 | `308` | Citadine |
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
| Logan | `logan` | Citadine |
| Symbol | `symbol` | Citadine |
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

### Toyota (14)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| Avensis | `avensis` | Citadine |
| Camry | `camry` | Citadine |
| Corolla | `corolla` | Citadine |
| Starlet | `starlet` | Citadine |
| Yaris | `yaris` | Citadine |
| Fortuner | `fortuner` | SUV |
| RAV4 | `rav4` | SUV |
| Rush | `rush` | SUV |
| Urban Cruiser | `urban-cruiser` | SUV |
| Hilux | `hilux` | 4x4 |
| Land Cruiser | `land-cruiser` | 4x4 |
| Land Cruiser Prado | `land-cruiser-prado` | 4x4 |
| Coaster | `coaster` | Minibus |
| Hiace | `hiace` | Minibus |

### Volkswagen (5)

| Modèle | Slug (calculé) | Catégorie |
| --- | --- | --- |
| Golf | `golf` | Citadine |
| Passat | `passat` | Citadine |
| Polo | `polo` | Citadine |
| Tiguan | `tiguan` | SUV |
| Touareg | `touareg` | SUV |

## Équipements (16)

| Équipement | Slug (calculé) |
| --- | --- |
| ABS | `abs` |
| Airbags | `airbags` |
| Attelage | `attelage` |
| Bluetooth | `bluetooth` |
| Caméra de recul | `camera-de-recul` |
| Climatisation | `climatisation` |
| GPS intégré | `gps-integre` |
| Porte-bagages | `porte-bagages` |
| Prise USB | `prise-usb` |
| Radar de stationnement | `radar-de-stationnement` |
| Régulateur de vitesse | `regulateur-de-vitesse` |
| Siège enfant | `siege-enfant` |
| Sièges en cuir | `sieges-en-cuir` |
| Toit ouvrant | `toit-ouvrant` |
| Vitres électriques | `vitres-electriques` |
| Wi-Fi à bord | `wi-fi-a-bord` |
