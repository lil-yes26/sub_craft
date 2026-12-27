# Mur de son

## Niveau par modèle

Niveau d'un seul caisson à un bloc, réglable dans `niveau_db`.

| Modèle | Voie | dB | Taille (blocs) |
|---|---|---|---|
| `mhb_4818` | basse | 107 | 2,50 |
| `mth46` | basse | 106 | 2,37 |
| `hd215` | kick | 106 | 1,65 |
| `hd15` | kick | 104 | 0,81 |
| `mt130` | tête | 105 | 0,89 |
| `t3v` | tête | 103 | 0,76 |

Dix caissons identiques donnent +15 dB. La taille sert à l'équilibre : la cible est 50 % de basse, 25 % de kick, 25 % de tête.

## Paliers

| Palier | À partir de |
|---|---|
| Petite enceinte | |
| Apéro | 108 dB |
| Free party | 115 dB, poussière devant les subs |
| Gros son | 122 dB, la caméra tremble |
| Teknival | 130 dB |

## Réglages du serveur : `config/subcraft.json`, partie `mur`

Relancer le monde après un changement.

| Réglage | Défaut | Rôle |
|---|---|---|
| `tolerance_contact_pixels` | 4 | écart maximal entre deux caissons d'un mur (16 au plus) |
| `caissons_max_par_mur` | 256 | au-delà, les caissons forment un autre mur |
| `niveau_db` | tableau ci-dessus | niveau par modèle |
| `cible_basse`, `cible_kick`, `cible_tete` | 50, 25, 25 | équilibre idéal |
| `bonus_equilibre_db` | 3 | bonus d'un mur parfait |
| `palier_apero`, `palier_free_party`, `palier_gros_son`, `palier_teknival` | 108, 115, 122, 130 | paliers |
| `reference_db`, `volume_de_base` | 105, 0,6 | niveau d'une voie qui donne ce volume et la portée de base |
| `db_pour_doubler_portee` | 12 | dB à ajouter pour porter deux fois plus loin |
| `db_pour_volume_max` | 18 | dB à ajouter pour arriver au volume maximal |
| `portee_max`, `volume_max` | 160, 1 | plafonds stricts |

## Réglages du joueur : `config/subcraft-client.json`

| Réglage | Défaut | Rôle |
|---|---|---|
| `tremblement_camera` | 1 | de 0 (désactivé) à 1 ; « Effets de distorsion » du jeu compte aussi |
| `vibration_caissons`, `poussiere` | true | |
| `distance_effets` | 24 | en blocs |
| `caissons_animes_max` | 48 | les plus proches d'abord |

## Essais en jeu

1. Poser deux subs côte à côte, puis d'autres en quinconce et en éventail : clic droit au sonomètre, tous doivent être entourés.
2. Lancer un vinyle, s'éloigner : le son et les dB baissent, un gros mur porte plus loin sans faire mal aux oreilles.
3. Casser un caisson au milieu d'un mur en ligne : deux murs.
4. Regarder les caissons de près sur les kicks, puis la poussière à partir de Free party et la caméra à partir de Gros son.
5. Quitter le monde et y revenir : mêmes murs, aucun palier refêté.
6. À deux joueurs : mêmes dB et mêmes contours des deux côtés.
