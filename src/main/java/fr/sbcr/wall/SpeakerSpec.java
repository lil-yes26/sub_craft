package fr.sbcr.wall;

import fr.sbcr.music.Voice;

/**
 * Rôle d'un modèle de caisson, voir {@link SpeakerSpecs}. Son niveau de référence est dans {@link WallConfig}.
 *
 * @param size volume en blocs, qui pondère l'équilibre du mur
 */
public record SpeakerSpec(String model, Voice voice, double size) {
}
