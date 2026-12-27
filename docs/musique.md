# Musique de Subcraft

## Ajouter un morceau en 5 étapes

1. **Dépose ton fichier** MP3, WAV, FLAC ou OGG dans le dossier `music/` du projet. Il ne sera jamais modifié.
   Avec un nom comme `Artiste - Titre.mp3`, l'artiste et le titre se remplissent tout seuls.
2. **Lance la commande** dans PowerShell, depuis le dossier du projet :

   ```powershell
   $env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot'
   .\gradlew.bat buildMusic
   ```

3. **Ouvre `music/bank.json`** : ton morceau y a été ajouté avec des valeurs par défaut. Change ce que tu veux (tableau plus bas).
4. **Relance `buildMusic`**. Seuls les morceaux modifiés sont refaits. S'il y a une erreur, rien n'est abîmé et le message dit quoi corriger.
5. **Lance le jeu** (`.\gradlew.bat runClient`) et prends ton vinyle dans l'onglet Subcraft, ou avec `/subcraft vinyl <id>`.

`.\gradlew.bat checkMusic` mesure le résultat : mono, durées, saturation, raccord de boucle, filtrage.

Il faut ffmpeg. S'il manque : `winget install Gyan.FFmpeg`, puis rouvrir le terminal.

## Exemple complet de bank.json

Ici, un morceau simple, puis un long mix découpé en deux vinyles.

```json
{
  "reglages": {
    "coupure_basse_kick": 90,
    "coupure_kick_tete": 300,
    "volume_lufs": -14,
    "fondu": 0.25
  },
  "vinyles": [
    {
      "id": "nuit_au_hangar",
      "fichier": "Mon Nom - Nuit au hangar.mp3",
      "titre": "Nuit au hangar",
      "artiste": "Mon Nom",
      "style": "Hardtek",
      "bpm": 175,
      "debut": "0:32",
      "fin": "2:45.5",
      "couleur": "#e8433a",
      "motif": "eclair",
      "rarete": "commun",
      "lieux": ["village", "mine"],
      "actif": true
    },
    {
      "id": "mix_foret_1",
      "fichier": "mixes/foret.flac",
      "titre": "Forêt, partie 1",
      "artiste": "Mon Nom",
      "style": "Tribe",
      "debut": "0:00",
      "fin": "3:00",
      "couleur": "#58c04a",
      "motif": "spirale",
      "rarete": "rare",
      "lieux": ["donjon", "epave", "temple"],
      "actif": true
    },
    {
      "id": "mix_foret_2",
      "fichier": "mixes/foret.flac",
      "titre": "Forêt, partie 2",
      "artiste": "Mon Nom",
      "style": "Tribe",
      "debut": "1:02:10",
      "fin": "1:05:00",
      "couleur": "#4a63e0",
      "motif": "smiley",
      "rarete": "legendaire",
      "lieux": ["cite_antique", "cite_end"],
      "actif": true
    }
  ]
}
```

| Réglage | Valeurs |
|---|---|
| `id` | minuscules, chiffres et `_`. **Ne plus le changer** une fois le vinyle présent dans un monde |
| `debut`, `fin` | `95`, `1:35`, `1:35.5` ou `1:02:03` ; `fin` peut valoir `"fin"` |
| `bpm` | facultatif |
| `fondu` | facultatif, fondu de boucle propre à ce vinyle, en secondes |
| `motif` | `uni`, `spirale`, `eclair`, `smiley` |
| `rarete` | `commun`, `rare`, `legendaire` (reflet enchanté) |
| `lieux` | `village`, `mine`, `donjon`, `epave`, `temple`, `cite_antique`, `cite_end` ; prévus : `hangar`, `avant_poste`, `prison_dj`, `temple_frequences` |
| `actif` | `false` retire le vinyle du mod sans effacer ses réglages |

- Pour une boucle sans accroc, coupe sur un nombre entier de mesures : `mesures * 240 / BPM` secondes.
- Au-delà de 3 minutes par vinyle, un avertissement s'affiche : environ 7,6 Mo de mémoire par minute pendant la lecture.
- Un vinyle retiré de la banque devient « Vinyle rayé » dans les mondes existants. Il revient si tu remets le même `id`.
- Les 4 exemples (`tribe`, `hardtek`, `dub`, `acid`) se désactivent avec `"actif": false`.
- `music/` n'est ni dans git ni dans le jar, sauf `bank.json` dans git. Le jar contient en revanche les morceaux convertis :
  avant de le partager, vérifie que tu en as le droit.
- Après un `git clone`, lance `buildMusic` avant `build` : les sons générés ne sont pas dans git.

## Régler le son en jeu

`config/subcraft.json` est créé au premier lancement (`run/config/` en développement). Redémarre le jeu après un changement.
En multijoueur, c'est celui du serveur qui compte.

| Réglage | Départ | Rôle |
|---|---|---|
| `rayon_liaison` | 16 | distance maximale entre un caisson et sa platine |
| `portee_basse`, `portee_kick`, `portee_tete` | 64, 48, 32 | distances d'écoute d'une voie à 105 dB, en blocs ; elles suivent ensuite les dB du mur (voir `mur-de-son.md`) |
| `portee_casque` | 4 | distance d'écoute sans aucun caisson |
| `volume_basse`, `volume_kick`, `volume_tete`, `volume_casque` | 1, 1, 1, 0.25 | de 0 à 1 |

Les chances dans les coffres sont dans `ModLoot`, les fréquences de coupure dans `bank.json`.

## Tester à deux sur la même machine

Les deux joueurs de développement n'ont pas de compte Minecraft : il faut un serveur local qui ne vérifie pas les comptes.

1. `.\gradlew.bat runServer` une première fois. Il s'arrête et crée `run-server/eula.txt` : lis le contrat de Mojang, puis mets
   `eula=true` si tu l'acceptes.
2. Dans `run-server/server.properties`, mets `online-mode=false` et `server-ip=127.0.0.1`, pour que ce serveur sans vérification
   ne soit joignable que depuis ton PC.
3. Dans trois terminaux : `.\gradlew.bat runServer`, `.\gradlew.bat runClient`, `.\gradlew.bat runClient2` (pseudo `Teufeur2`).
4. Dans chaque jeu : Multijoueur, Connexion directe, `localhost`. Dans la console du serveur, `op` suivi du pseudo donne les commandes.

Il faut environ 5 Go de mémoire libre. Coupe le son d'un des deux jeux pour juger l'autre.
