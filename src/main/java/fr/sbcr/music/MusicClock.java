package fr.sbcr.music;

/**
 * Horloge réelle de la musique, en secondes. Elle ne dépend pas des ticks, donc le lag ne décale rien. Elle s'arrête seulement
 * quand un joueur seul met le jeu en pause : le serveur intégré et le client partagent alors la même horloge.
 */
public final class MusicClock {
	private static long pausedAt;
	private static long pausedTotal;
	private static boolean paused;

	private MusicClock() {
	}

	public static synchronized double now() {
		return ((paused ? pausedAt : System.nanoTime()) - pausedTotal) / 1.0E9;
	}

	/** Appelé par le client à chaque tick. */
	public static synchronized void setPaused(boolean pause) {
		if (pause == paused) {
			return;
		}

		if (pause) {
			pausedAt = System.nanoTime();
		} else {
			pausedTotal += System.nanoTime() - pausedAt;
		}

		paused = pause;
	}
}
