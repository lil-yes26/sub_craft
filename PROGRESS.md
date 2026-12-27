# Avancement de Subcraft

Une étape ne commence que si on la demande.

## Avant la feuille de route

- [x] 6 caissons : MHB-4818, MTH-46, HD15, HD215, MT-130, T3V
- [x] Pose avancée : coucher, pivoter, coller, quinconce, décalage au pixel, éventail, fantôme

## Feuille de route

1. [x] Audit, matériaux, textures, recettes
2. [x] Son : platine, vinyles, caissons audibles, synchro multijoueur
3. [x] Mur de son : détection des caissons reliés, équilibre basse/kick/tête, dB
4. [x] Énergie : groupe électrogène, câbles, ampli
5. [ ] Bobineuse, presse à vinyle, assembleuse
6. [ ] Entonnoirs et compatibilité avec d'autres mods
7. [ ] Marteau-basse, foreuse à infrabasses, tronçonneuse Larsen
8. [ ] Diapason, grappin-jack, bottes à rebond
9. [ ] Table d'accordage : améliorations via cristaux de résonance
10. [ ] Bruit et Alerte par zone
11. [ ] Milice : Agent et Matraqueur
12. [ ] Milice : Brouilleur, Drone sonomètre, Commandant
13. [ ] Descentes de la milice par vagues
14. [ ] Canon à basses et Lance-vinyles
15. [ ] Larsen, Mégaphone, Grenade à drop
16. [ ] Casque et armure
17. [ ] Moteur de dialogues et de quêtes
18. [ ] PNJ : Mamie Tweeter, Bobine, le Passeur, Sergent Sourdine, Écho ; camp
19. [ ] Ravers, foule, Vibe
20. [ ] Muets et créatures sonores
21. [ ] Hangars, avant-postes, prisons de DJ
22. [ ] Quatre temples des Fréquences à énigmes sonores
23. [ ] Quatre gardiens : Sub, Kick, Médium, Aiguë
24. [ ] Dimension Zone Muette
25. [ ] Chapitres 1 à 4 et carnet du teufeur
26. [ ] Archonte du Silence : modèle, IA, phase 1
27. [ ] Citadelle, phases 2 et 3
28. [ ] Choix final et deux fins
29. [ ] Équilibrage et configuration
30. [ ] Serveur dédié, bugs, jar final

## Détail de l'étape 1

- [x] Audit, CLAUDE.md, PROGRESS.md, fabric.mod.json
- [x] Matériaux et génération : néodyme à environ 65 % de la quantité d'or, mesuré sur 169 chunks
- [x] Textures : 10 objets et 2 minerais, planche dans `docs/textures-preview.png`
- [x] Recettes : 13 à l'établi, 2 cuissons, déblocage dans le livre
- [x] Vérification en jeu (partie solo ; serveur dédié non essayé)

## Détail de l'étape 2

- [x] `buildMusic` et `checkMusic` : banque `music/bank.json`, crossover, OGG, 4 exemples composés (`tools/`)
- [x] Vinyle unique (`subcraft:track`), 4 motifs, raretés, coffres, recettes des exemples, `/subcraft vinyl`, « Vinyle rayé »
- [x] Platine : modèle, vinyle et bras animés, interface, recette, butin
- [x] Caissons reliés à la platine la plus proche, une source par voie, réglages dans `config/subcraft.json`
- [x] Synchronisation sur horloge réelle, pause de la musique du jeu, mémoire libérée 20 s après la lecture
- [x] Essais automatiques à un joueur : pause, lag, volume à 0, F3+T, dimension, chunk déchargé, casse, deux platines
- [ ] À faire par le joueur : écoute, essai à deux joueurs, serveur dédié avec un monde (voir `docs/musique.md`)

## Détail de l'étape 3

- [x] Murs par contact sur le volume réel : quinconce, éventail, fusion, coupure, limite de 256, chunks déchargés, redémarrage
- [x] dB, équilibre, paliers, volume et portée plafonnés ; API `SoundSystem`
- [x] Sonomètre : jauge, fiche, contours et libellés ; dB dans l'interface de la platine
- [x] Vibrations, poussière et caméra d'après la vraie musique ; paliers fêtés, 3 succès
- [x] `checkWall` (dans `build`) et essais automatiques en jeu à un joueur
- [ ] À faire par le joueur : écoute et ressenti, deux joueurs, serveur dédié avec un monde (voir `docs/mur-de-son.md`)

## Détail de l'étape 4

- [x] Groupe, bidon, batterie, groupe infini du créatif ; Team Reborn Energy 4.1.0 incluse dans le jar
- [x] Câbles : tracé sur sols, murs et plafonds, réseaux en cache, 400 E/tick partagés
- [x] Rack d'amplis : gains, vumètre, voyants, surcharge, disjonction, coupure voie par voie, `requireEnergy`
- [x] API : alimentation d'un mur, coupures temporaires, événements ; sonomètre sur les machines ; 3 succès
- [x] `checkPower` (dans `build`) et essais automatiques en jeu à un joueur, rechargement du monde compris
- [ ] À faire par le joueur : écoute, deux joueurs, serveur dédié avec un monde (voir `docs/energie.md`)

## Notes pour la suite

- `resonance_crystal` ne sert qu'au sonomètre pour l'instant : étape 9.
- Le nom d'auteur dans `fabric.mod.json` est provisoire (« sbcr »).
