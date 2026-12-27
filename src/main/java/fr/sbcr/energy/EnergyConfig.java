package fr.sbcr.energy;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.util.Mth;

/** Réglages de l'énergie, partie « energie » de config/subcraft.json. Seul le serveur s'en sert. Unité : E, celle de Team Reborn. */
public class EnergyConfig {
	/** Faux : les murs jouent sans ampli ni courant. */
	public boolean requireEnergy = true;

	public long production_groupe = 40;
	public long reserve_groupe = 2000;
	public double bruit_groupe_db = 65;
	/** Durée d'un bidon, en ticks. */
	public int duree_bidon = 8000;
	public List<String> combustibles_refuses = List.of("minecraft:lava_bucket");

	public long capacite_batterie = 100_000;
	public long debit_batterie = 200;
	/** Débit maximal d'un réseau de câbles, par tick. */
	public long debit_reseau = 400;

	public double distance_ampli = 8;
	/** Puissance qu'un ampli peut fournir, par tick. */
	public long capacite_ampli = 100;
	/** Consommation d'un caisson à fond, par tick. */
	public Map<String, Double> consommation = defaults();

	public double secondes_avant_disjonction = 10;
	/** Attente avant de rendre une voie coupée ; elle double à chaque nouvelle coupure, jusqu'au maximum. */
	public double secondes_retour = 2;
	public double secondes_retour_max = 60;

	private static Map<String, Double> defaults() {
		Map<String, Double> table = new LinkedHashMap<>();
		table.put("mhb_4818", 8.0);
		table.put("mth46", 7.6);
		table.put("hd15", 4.0);
		table.put("hd215", 6.0);
		table.put("mt130", 2.0);
		table.put("t3v", 1.8);
		return table;
	}

	/** Remet chaque valeur dans des bornes sûres et complète les consommations manquantes. */
	public void clamp() {
		production_groupe = Mth.clamp(production_groupe, 1, 10_000);
		reserve_groupe = Mth.clamp(reserve_groupe, production_groupe, 1_000_000);
		bruit_groupe_db = Mth.clamp(bruit_groupe_db, 0, 120);
		duree_bidon = Mth.clamp(duree_bidon, 1, 32_000);
		combustibles_refuses = combustibles_refuses == null ? List.of() : combustibles_refuses;
		capacite_batterie = Mth.clamp(capacite_batterie, 1, 1_000_000_000);
		debit_batterie = Mth.clamp(debit_batterie, 1, 1_000_000);
		debit_reseau = Mth.clamp(debit_reseau, 1, 1_000_000);
		distance_ampli = Mth.clamp(distance_ampli, 1, 64);
		capacite_ampli = Mth.clamp(capacite_ampli, 1, 3000);
		Map<String, Double> table = defaults();

		if (consommation != null) {
			consommation.forEach((model, value) -> {
				if (value != null) {
					table.put(model, Mth.clamp(value, 0, 1000));
				}
			});
		}

		consommation = table;
		secondes_avant_disjonction = Mth.clamp(secondes_avant_disjonction, 0.05, 3600);
		secondes_retour = Mth.clamp(secondes_retour, 0.05, 600);
		secondes_retour_max = Mth.clamp(secondes_retour_max, secondes_retour, 3600);
	}

	public double consumption(String model) {
		return consommation.getOrDefault(model, 5.0);
	}
}
