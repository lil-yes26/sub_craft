# L'énergie

Unité : E (Team Reborn Energy, incluse dans le jar). Un mur joue s'il est relié à une platine **et** à un ampli alimenté.

## Brancher un mur

1. Pose une platine et un rack d'amplis à 8 blocs ou moins du mur. L'ampli choisit le mur le plus proche.
2. Pose un groupe, mets-lui du charbon ou un bidon, relie-le à l'ampli avec du câble.
3. Clic droit sur le groupe, « Démarrer », puis lance la platine.

| Machine | Valeurs |
|---|---|
| Groupe électrogène | 40 E/tick, réserve 2000 E, 65 dB à un bloc ; s'arrête quand tout est plein |
| Bidon | 8000 ticks (5 charbons) |
| Batterie de camion | 100 000 E, 200 E/tick ; garde sa charge quand on la casse |
| Câble | 400 E/tick par réseau, sans pertes |
| Rack d'amplis | 100 E/tick, additionnés sur le mur ; petite réserve de 200 E |

## Consommation

Par caisson, à fond, en E/tick. Elle suit le carré du volume : volume de la platine × gain de la voie. À 50 %, un quart.

| Modèle | Voie | E/tick |
|---|---|---|
| MHB-4818 | sub | 8 |
| MTH-46 | sub | 7,6 |
| HD215 | kick | 6 |
| HD15 | kick | 4 |
| MT-130 | tête | 2 |
| T3V | tête | 1,8 |

- 2 subs + 1 kick + 1 tête : 24 E/tick au plus. 1 groupe et 1 ampli suffisent.
- 25 subs + 12 kicks + 13 têtes : 298 E/tick au plus. 8 groupes (320) et 3 amplis (300) suffisent, de justesse avec 12 HD215.
- Au-delà de 400 E/tick, il faut plusieurs réseaux séparés, chacun avec ses amplis.

## Quand ça ne joue pas

| Message | Cause |
|---|---|
| Pas d'ampli à portée | aucun rack à 8 blocs ou moins |
| Pas de platine à portée | aucune platine reliée au mur |
| Pas de courant, ou pas assez | rien n'arrive, ou même pas de quoi jouer une voie |
| Courant faible | la basse lâche, puis le kick, puis la tête ; elles reviennent une à une, la tête d'abord |
| Surcharge ! | le mur demande plus que ses amplis : ça grésille 10 secondes, puis ça disjoncte |
| Disjoncté | baisse un gain ou ajoute un ampli, puis « Réarmer » |

Quand une voie revient puis retombe, l'attente avant le retour suivant double, jusqu'à une minute : rien ne clignote.
La platine s'entend toujours au casque, et garde le morceau calé.

## Réglages

Tout est dans la partie `energie` de `config/subcraft.json`. `requireEnergy: false` rend le comportement d'avant l'énergie.

## Essais à faire en jeu

1. Écouter : moteur du groupe, grésillement en surcharge, claquement de la disjonction, retour du courant.
2. Ouvrir un ancien monde : les murs sont intacts et le sonomètre indique « Pas d'ampli à portée ».
3. Faire passer un câble du sol au mur puis au plafond, dans un coin rentrant et un coin sortant.
4. Casser une batterie chargée en survie, la reposer, vérifier la charge.
5. Jouer à deux : même son, mêmes voyants, réarmement par l'autre joueur.
6. Serveur dédié avec un vrai monde.
