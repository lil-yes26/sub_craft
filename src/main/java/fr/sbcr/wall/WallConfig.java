package fr.sbcr.wall;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.util.Mth;

import fr.sbcr.music.Voice;

/** Réglages des murs, partie « mur » de config/subcraft.json. Seul le serveur s'en sert. */
public class WallConfig {
	/** Écart maximal entre deux caissons d'un même mur, en pixels (16 = un bloc). */
	public double tolerance_contact_pixels = 4;
	public int caissons_max_par_mur = 256;

	/** Niveau d'un caisson seul à un bloc, en dB. */
	public Map<String, Double> niveau_db = defaults();

	/** Répartition idéale, en volume de caissons. */
	public double cible_basse = 50;
	public double cible_kick = 25;
	public double cible_tete = 25;
	/** Bonus d'un mur parfaitement équilibré, en dB. */
	public double bonus_equilibre_db = 3;

	/** Niveaux des paliers, en dB. */
	public double palier_apero = 108;
	public double palier_free_party = 115;
	public double palier_gros_son = 122;
	public double palier_teknival = 130;

	/** Niveau d'une voie qui donne la portée de base et le volume de base. */
	public double reference_db = 105;
	public double volume_de_base = 0.6;
	/** dB à ajouter pour doubler la portée. */
	public double db_pour_doubler_portee = 12;
	/** dB à ajouter pour passer du volume de base au volume maximal. */
	public double db_pour_volume_max = 18;
	/** Plafonds stricts. */
	public double portee_max = 160;
	public double volume_max = 1;

	private static Map<String, Double> defaults() {
		Map<String, Double> levels = new LinkedHashMap<>();
		levels.put("mhb_4818", 107.0);
		levels.put("mth46", 106.0);
		levels.put("hd15", 104.0);
		levels.put("hd215", 106.0);
		levels.put("mt130", 105.0);
		levels.put("t3v", 103.0);
		return levels;
	}

	/** Remet chaque valeur dans des bornes sûres et complète les niveaux manquants. */
	public void clamp() {
		tolerance_contact_pixels = Mth.clamp(tolerance_contact_pixels, 0, 16);
		caissons_max_par_mur = Mth.clamp(caissons_max_par_mur, 1, 1024);
		Map<String, Double> levels = defaults();

		if (niveau_db != null) {
			niveau_db.forEach((model, level) -> {
				if (level != null) {
					levels.put(model, Mth.clamp(level, 60, 140));
				}
			});
		}

		niveau_db = levels;
		cible_basse = Math.max(0, cible_basse);
		cible_kick = Math.max(0, cible_kick);
		cible_tete = Math.max(0, cible_tete);

		if (cible_basse + cible_kick + cible_tete <= 0) {
			cible_basse = 50;
			cible_kick = cible_tete = 25;
		}

		bonus_equilibre_db = Mth.clamp(bonus_equilibre_db, 0, 20);
		palier_free_party = Math.max(palier_apero, palier_free_party);
		palier_gros_son = Math.max(palier_free_party, palier_gros_son);
		palier_teknival = Math.max(palier_gros_son, palier_teknival);
		volume_de_base = Mth.clamp(volume_de_base, 0, 1);
		db_pour_doubler_portee = Math.max(1, db_pour_doubler_portee);
		db_pour_volume_max = Math.max(1, db_pour_volume_max);
		portee_max = Mth.clamp(portee_max, 1, 256);
		volume_max = Mth.clamp(volume_max, 0, 1);
	}

	public double level(String model) {
		return niveau_db.getOrDefault(model, reference_db);
	}

	/** Part idéale d'une voie, de 0 à 1. */
	public double target(Voice voice) {
		double part = switch (voice) {
			case BASS -> cible_basse;
			case KICK -> cible_kick;
			case HEAD -> cible_tete;
		};
		return part / (cible_basse + cible_kick + cible_tete);
	}

	double threshold(Tier tier) {
		return switch (tier) {
			case SMALL -> Double.NEGATIVE_INFINITY;
			case APERO -> palier_apero;
			case FREE_PARTY -> palier_free_party;
			case BIG_SOUND -> palier_gros_son;
			case TEKNIVAL -> palier_teknival;
		};
	}
}
