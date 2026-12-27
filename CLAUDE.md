# Subcraft

Mod Minecraft 1.21.1 (Fabric) : des sound systems de free party dans un monde où l'Archonte du Silence et sa milice
interdisent la musique. Style visuel : matos usé, rouillé, bricolé, avec une touche de fantastique (cristaux de résonance).

La feuille de route est dans [PROGRESS.md](PROGRESS.md). Ne commencer une étape que si on le demande.

## Commandes

Gradle exige **Java 25** (Loom 1.20) ; le code est compilé pour **Java 21** (`options.release = 21` dans `build.gradle`,
à ne pas changer).

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot'
.\gradlew.bat build       # jar dans build/libs/
.\gradlew.bat runClient   # lance le jeu, dossier run/
.\gradlew.bat buildMusic  # music/bank.json + morceaux -> src/generated/resources (demande ffmpeg)
.\gradlew.bat checkMusic  # mesure le résultat
.\gradlew.bat checkWall   # formules de dB et groupes de caissons ; fait aussi partie de build
.\gradlew.bat checkPower  # énergie, réseaux de câbles, coupures ; fait aussi partie de build
.\gradlew.bat buildSounds # bruits des machines, dans src/main/resources (demande ffmpeg)
```

« Dependency requires at least JVM runtime version 25 » veut dire que `JAVA_HOME` pointe sur un Java plus ancien.
Ne jamais compiler dans ce dossier pendant que le jeu du joueur tourne (`runClient`) : ses classes changent sous ses pieds et il plante.
Compiler et essayer alors dans une copie du projet.
`run/saves/` contient les mondes du joueur : ne jamais y toucher. Pour un essai automatique, utiliser un autre dossier avec
`--args="--gameDir <dossier>"`.

## Architecture

Sources séparées : `src/main` (commun, serveur compris) et `src/client` (rendu, touches). Mappings officiels Mojang.

| Fichier | Rôle |
|---|---|
| `Subcraft` | point d'entrée, `Subcraft.id(chemin)` |
| `block/ModBlocks` | caissons, minerais, type de block entity, onglet créatif |
| `block/SpeakerBlock` | caisson d'une case, états `facing` et `roll` |
| `block/DoubleSpeakerBlock`, `TallSpeakerBlock`, `WideSpeakerBlock` | caissons de deux cases (`half` ou `part`) |
| `block/SpeakerGeometry` | boîte, cases et matrice d'un caisson, partagées par les collisions et le rendu |
| `block/SpeakerPlacement` | visée, aimantation, recherche de cases, pose, déplacement |
| `block/SpeakerBlockEntity` | décalage fin et angle, sur chaque partie |
| `block/SpeakerItem` | pose par le joueur ; `block/SpeakerPayload` : touches envoyées au serveur |
| `item/ModItems` | matériaux et composants |
| `world/ModWorldGen` | ajoute le minerai aux biomes, réglages dans `data/subcraft/worldgen` |
| `world/ModLoot` | cristaux de résonance dans les coffres du jeu |
| `music/ModMusic` | platine, menu, lancement de tout le paquet `music` |
| `music/Track`, `Tracks`, `VinylItem` | registre de données `subcraft:track`, recherche d'un morceau, objet vinyle |
| `music/TurntableBlock`, `TurntableBlockEntity`, `TurntableMenu` | platine ; tout l'état vient du serveur |
| `wall/SoundSystem` | **API interne** : niveau à une position, mur d'un caisson, événements |
| `wall/WallManager` | murs et platines d'un monde, traités à la fin du tick où quelque chose a changé |
| `wall/SpeakerGraph`, `SpeakerVolume` | contacts et groupes ; volume réel d'un caisson (sans dépendance au monde) |
| `wall/Decibels`, `WallPower`, `Tier` | formules, puissance d'un mur, paliers |
| `wall/SpeakerSpecs`, `WallConfig` | voie de chaque modèle ; réglages, dont le niveau par modèle |
| `wall/WallSound` | ce que le client reçoit d'un mur, avec la platine |
| `wall/SoundMeterItem`, `WallSheetPayload`, `LevelPayload` | sonomètre côté serveur |
| `wall/WallMilestones` | paliers fêtés, succès, message de mur complet |
| `music/MusicClock`, `SyncPayload`, `SoundConfig` | horloge réelle, rappel du temps écoulé, réglages |
| `music/RandomVinylFunction` | fonction de butin `subcraft:random_vinyl` (champ `place`) |
| `client/TurntableAudio`, `TurntableDeck`, `TurntableSound` | sources OpenAL, calage des 3 voies, mémoire |
| `client/TurntableRenderer`, `TurntableScreen`, `VinylClient` | vinyle et bras, interface, couleur des étiquettes |
| `energy/ModEnergy` | groupe, batterie, câble, ampli : blocs, menus, sons, accès `EnergyStorage.SIDED` |
| `energy/PowerManager` | réseaux et alimentation des murs d'un monde ; relie les amplis, pose les états et les événements |
| `energy/CableGraph`, `PowerNetwork`, `EnergyShare` | câbles reliés, échange d'un tick, partage équitable (sans dépendance au monde) |
| `energy/WallFeed` | ordre des coupures, retour, surcharge, disjonction (sans dépendance au monde) |
| `energy/WallSupply`, `PowerStatus` | alimentation d'un mur et sa cause |
| `energy/MachineStorage`, `AmpStorage` | réserves, limitées par tick, compatibles avec les transactions |
| `energy/CableBlock`, `CableGeometry` | connexions et tracé d'un câble, partagé par la visée et le rendu |
| `energy/EnergyConfig` | réglages, partie `energie` de `config/subcraft.json`, dont la consommation par modèle |
| `client/EnergyClient`, `MachineScreen`, `AmpRenderer`, `CableModel`, `MachineSounds` | interfaces, vumètre, câbles, moteur et grésillement |
| `tools/` | `buildMusic` et ses exemples, `buildSounds`, hors du jar |
| `client/SoundMeterClient` | jauge, fiche, contours et libellés |
| `client/WallEffects`, `SpeakerRenderer`, `Envelope` | vibrations, poussière, caméra, d'après l'enveloppe du morceau |
| `client/ClientConfig` | effets, dans `config/subcraft-client.json` |
| `client/SpeakerModel` | dessine le modèle depuis la partie principale, tourné et décalé |
| `client/SpeakerPicking`, `SpeakerPreview`, `SpeakerControls` | visée hors de la case, fantôme, touches |
| `client/mixin/BlockElementDeserializerMixin` | autorise n'importe quel angle dans les modèles JSON |

## Fonctionnement de la pose

1. `SpeakerPlacement.aim` calcule des positions voulues (`Pose`, en pixels dans le repère du mur) : grille, bords, joints.
2. `find` refuse les chevauchements puis cherche des cases libres ; le reste devient un `Offset` en pixels.
3. `put` pose les deux parties et leur donne le même `Offset`.

Le fantôme, le client et le serveur font exactement le même calcul. `half=lower` / `part=main` est la partie principale :
elle porte le modèle et c'est la seule qui donne l'objet.

## Murs et API du son

Un mur = caissons reliés par contact, à 4 pixels près, sur leur volume réel. Une platine alimente tout mur dont un caisson est à portée ;
un mur obéit à la platine la plus proche, la première par position en cas d'égalité.

Les autres parties du mod passent par `fr.sbcr.wall.SoundSystem`, côté serveur et sur son fil :

| Appel | Résultat |
|---|---|
| `levelAt(level, Vec3)` | niveau total en dB, `Decibels.SILENCE` (moins l'infini) sans musique |
| `wallAt(level, BlockPos)` | `Optional<Wall>` du caisson, n'importe laquelle de ses cases |
| `walls(level)`, `walls(level, platine)` | murs chargés, murs d'une platine |
| `currentLevel(level, wall)` | niveau du mur à un bloc en ce moment |
| `WALL_CHANGED`, `WALL_REMOVED` | mur créé, modifié ou relié ; mur disparu ou absorbé |
| `MUSIC_STARTED`, `MUSIC_STOPPED` | platine lancée (ou chargée en lecture) ; arrêtée, cassée ou déchargée |
| `supply(level, wall)` | `WallSupply` : `powered()` dit si le mur a du courant, `status()` pourquoi il joue ou non, voies actives, gains, demande |
| `cutWall(level, wall, ticks)` | coupe un mur, même sans ampli ; suit ses caissons, oublié au redémarrage |
| `cutAmp(level, pos, ticks)` | met un ampli hors service, gardé au redémarrage ; faux s'il n'y en a pas |
| `turntable(level, wall)` | platine chargée du mur |
| `setNoise(level, pos, dB)` | bruit d'une machine, compté par `levelAt` mais dans aucun mur ; 0 pour l'enlever |
| `BREAKER_TRIPPED` | disjonction, suivie de `POWER_LOST` |
| `POWER_LOST`, `POWER_RESTORED` | courant perdu, avec la cause ; courant revenu |

`Wall` est figé : `speakers()`, `power()` (niveaux, nombres et tailles par voie, équilibre), `tier()`, `turntable()`, `full()`, `distanceTo`.
Ne pas garder un `Wall` d'un tick à l'autre, le redemander ; son `id` change après un redémarrage.

- Voie : `15 log10(somme des 10^(référence / 15))`, soit référence + 15 log10(n) pour n caissons identiques.
- Voies et murs entre eux : addition en énergie. Équilibre : jusqu'à +3 dB. Distance : -6 dB par doublement.
- Un nouveau caisson demande une ligne dans `SpeakerSpecs`, une dans `WallConfig.defaults()` et une dans `EnergyConfig`.

## Énergie

Dans l'ordre, à chaque tick : les murs disent ce qu'ils veulent à leurs amplis, les réseaux livrent, `WallFeed` décide. Les groupes passent
avant les batteries, le surplus recharge les batteries, jamais de batterie à batterie. Les câbles ne stockent rien.

- Tout transfert passe par une transaction (`EnergyStorageUtil.move`) ; `setAmount` ne sert qu'à charger une sauvegarde ou à produire.
- `sustained` est ce que le réseau peut tenir dans la durée : une voie ne revient que si ce nombre suffit, sinon elle clignoterait.
- Le plus ancien ampli d'un mur donne ses gains aux autres. Disjonction et réarmement valent pour tous les amplis du mur.
- `Wall.power()` et `tier()` restent à fond ; `currentLevel` et `levelAt` tiennent compte du courant et des gains.

## Conventions

- Tabulations, commentaires en français, un `register(...)` par classe `Mod*`, puis un `init()` qui charge la classe.
- Imports : java, bibliothèques, Fabric, Minecraft, puis `fr.sbcr`.
- Assets et data en JSON écrits à la main (pas de datagen), tabulations. Tout texte existe dans `fr_fr.json` et `en_us.json`.
- Un `<id>.bbmodel` à la racine par modèle 3D.
- Textures d'objet : 16x16, `item/generated`, 4 à 9 couleurs, transparence 0 ou 100 %, lumière en haut à gauche, contour sombre
  teinté. Les sources sont dans `materials.bbmodel` ; `docs/textures-preview.png` est la planche de contrôle (hors du jar).
- Un nouvel objet demande : `ModItems`, l'onglet dans `ModBlocks`, modèle, texture, deux noms, recette et avancement de déblocage
  dans `advancement/recipes`.
- Recettes : tags `c:` pour les matières (fer, cuivre, cuir), `minecraft:planks` pour le bois. Nombre de haut-parleurs d'un caisson
  = celui du vrai modèle ; un médium ou un grave de tête compte comme un haut-parleur de kick.
- Ne jamais renommer un identifiant existant (`mth46` et `mt130` n'ont pas de tiret bas, c'est voulu).

## Pièges

- 1.21.1 : dossiers de data au singulier (`recipe`, `loot_table`, `advancement`, `tags/item`) ; pas de `assets/*/items/`.
- Un tag `c:` d'objet créé par le mod doit avoir son nom `tag.item.c.*`, sinon Fabric avertit au démarrage.
- Les textures de minerai partent de la pierre et de l'ardoise du jeu : les refaire si on change de fond.
- Les blockstates des caissons n'ont qu'une variante `""` : la rotation est faite par `SpeakerModel`, pas par le JSON.
- `models/item/mhb_4818.json` contient le modèle complet du MHB ; les autres modèles d'objet pointent sur `models/block`.
- La forme d'un caisson dépend de son block entity : garder `dynamicShape()` et ne pas la demander pour la lumière.
- Un caisson ne dépasse jamais de plus d'un bloc de ses cases, sinon le jeu ne verrait plus la collision.
- L'angle en éventail est seulement visuel. Un caisson décalé se laisse traverser à de rares coins.
- `ExampleMixin` et `ExampleClientMixin` viennent du modèle Fabric et ne font rien.
- `src/generated/resources` est écrit par `buildMusic` et absent de git : ne rien y modifier à la main, le régénérer après un clone.
- Le jeu supprime une source quand son volume de catégorie passe à 0 et ne libère jamais un son chargé en mémoire : `TurntableDeck` et `TurntableAudio` s'en occupent.
- Les 3 voies ont des fréquences différentes (11025 et 44100 Hz) : toujours se placer en secondes, jamais en échantillons.
- Un caisson qui vibre est retiré du maillage du chunk (`WallEffects.isHidden`) et dessiné par `SpeakerRenderer` : un nouveau rendu de caisson doit passer par les deux.
- Un caisson dont le chunk est déchargé reste dans son mur tant qu'un autre est chargé : ne pas supposer que son block entity existe.
- `SpeakerSpec` et les formules ne doivent pas toucher aux registres du jeu, sinon `checkWall` ne démarre plus.
- `sounds.json` est écrit par `buildMusic` : les bruits des machines viennent de `tools/machine_sounds.json`. Le relancer après un changement.
- `BlockApiCache.find` charge le chunk : toujours vérifier `isLoaded` avant.
- Un mur sans courant garde ses portées et ses voies calées, seuls les gains passent à 0 : ne pas le retirer de la liste envoyée au client.
- Écran, voyants et pot d'échappement : mêmes valeurs dans `AmpRenderer`, `GeneratorBlock` et les `.bbmodel`.
- Axe du plateau et pivot du bras : mêmes valeurs dans `TurntableRenderer` et `turntable.bbmodel`. Le bras est un modèle à part.
