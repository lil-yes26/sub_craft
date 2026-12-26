# Avancement de Subcraft

Une étape ne commence que si on la demande.

## Avant la feuille de route

- [x] 6 caissons : MHB-4818, MTH-46, HD15, HD215, MT-130, T3V
- [x] Pose avancée : coucher, pivoter, coller, quinconce, décalage au pixel, éventail, fantôme

## Feuille de route

1. [x] Audit, matériaux, textures, recettes
2. [ ] Son : platine, vinyles, caissons audibles, synchro multijoueur
3. [ ] Mur de son : détection des caissons reliés, équilibre basse/kick/tête, dB
4. [ ] Énergie : groupe électrogène, câbles, ampli
5. [ ] Bobineuse, presse à vinyle, assembleuse
6. [ ] Entonnoirs et compatibilité avec d'autres mods
7. [ ] Marteau-basse, foreuse à infrabasses, tronçonneuse Larsen
8. [ ] Diapason, grappin-jack, bottes à rebond
9. [ ] Table d'accordage : améliorations via cristaux de résonance
10. [ ] Bruit et Alerte par zone
11. [x] Milice : Agent et Matraqueur
12. [ ] Milice : Brouilleur, Drone sonomètre, Commandant
13. [ ] Descentes de la milice par vagues
14. [ ] Canon à basses et Lance-vinyles
15. [ ] Larsen, Mégaphone, Grenade à drop
16. [ ] Casque et armure
17. [ ] Moteur de dialogues et de quêtes
18. [ ] PNJ : Mamie Tweeter, Bobine, le Passeur, Sergent Sourdine, Écho ; camp
19. [ ] Ravers, foule, Vibe
20. [ ] Muets et créatures sonores
21. [x] Hangars, avant-postes, prisons de DJ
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

## Détail de l'étape 2 (en cours)

- [x] `buildMusic` et `checkMusic` : banque `music/bank.json`, crossover, OGG, 4 exemples composés (`tools/`)
- [x] Lancements « Second client » (`run2/`) et serveur (`run-server/`) déclarés dans `build.gradle`, pas encore essayés
- [ ] Activer `src/generated/resources` dans `build.gradle` (ligne en commentaire) avec le registre `subcraft:track`
- [ ] Vinyle unique avec composant `subcraft:track`, 4 motifs, infobulle, « Vinyle rayé », coffres, `/subcraft vinyl`
- [ ] Platine : modèle Blockbench, vinyle qui tourne, interface, recette, loot
- [ ] Caissons audibles : registre par monde, 16 blocs, une source par voie
- [ ] Synchronisation sur horloge réelle, pause de la musique du jeu, libération de la mémoire
- [ ] Vérifier que le décodeur OGG du jeu donne le même nombre d'échantillons que `build/music/<id>/info.json`
- [ ] Tests client et serveur dédié, `docs/musique.md`

Repéré dans le moteur de son 1.21.1 : une source est supprimée quand sa catégorie passe à 0 (il faut la relancer), et les
sons chargés en mémoire ne sont jamais libérés par le jeu.

## Notes pour la suite

- `resonance_crystal` et `blank_vinyl` n'ont pas encore d'usage : étapes 9 et 2.
- Le nom d'auteur dans `fabric.mod.json` est provisoire (« sbcr »).
