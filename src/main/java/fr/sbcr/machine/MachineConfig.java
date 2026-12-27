package fr.sbcr.machine;

import net.minecraft.util.Mth;

/** Réglages des machines, partie « machines » de config/subcraft.json. Durées et énergies de base sont dans les recettes JSON. */
public class MachineConfig {
	/** 2 : deux fois plus vite, pour la même énergie par tick. */
	public double vitesse = 1;
	/** Multiplie l'énergie de chaque recette. */
	public double consommation = 1;
	public long reserve = 1200;
	/** Énergie reçue au plus par tick. */
	public long debit = 60;
	public double bruit_db = 60;
	/** Copies pirates par matrice. */
	public int usages_matrice = 16;
	/** Cristaux de résonance pour une matrice. */
	public int cristaux_rare = 1;
	public int cristaux_legendaire = 4;
	/** Attente entre deux sorties automatiques, en ticks. */
	public int ticks_sortie_auto = 8;

	public void clamp() {
		vitesse = Mth.clamp(vitesse, 0.01, 100);
		consommation = Mth.clamp(consommation, 0, 100);
		reserve = Mth.clamp(reserve, 100, 1_000_000);
		debit = Mth.clamp(debit, 1, reserve);
		bruit_db = Mth.clamp(bruit_db, 0, 120);
		usages_matrice = Mth.clamp(usages_matrice, 1, 10_000);
		cristaux_rare = Mth.clamp(cristaux_rare, 0, 64);
		cristaux_legendaire = Mth.clamp(cristaux_legendaire, 0, 64);
		ticks_sortie_auto = Mth.clamp(ticks_sortie_auto, 1, 1200);
	}
}
