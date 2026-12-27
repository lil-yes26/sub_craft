package fr.sbcr.client;

import java.util.function.IntConsumer;
import java.util.function.IntFunction;

import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;

/** Curseur à crans dont la vraie valeur est au serveur. */
final class StepSlider extends AbstractSliderButton {
	private final int steps;
	private final IntFunction<Component> label;
	private final IntConsumer send;
	private int sent = -1;
	private boolean held;

	/** @param label texte pour un pourcentage */
	StepSlider(int x, int y, int width, int height, int steps, IntFunction<Component> label, IntConsumer send) {
		super(x, y, width, height, Component.empty(), 0);
		this.steps = steps;
		this.label = label;
		this.send = send;
	}

	/** Suit le serveur, sauf pendant que le joueur tient le curseur. */
	void follow(float value) {
		if (!held) {
			this.value = value;
			this.sent = step();
			updateMessage();
		}
	}

	/** À appeler quand le bouton de la souris est relâché, même hors du curseur. */
	void letGo() {
		held = false;
	}

	private int step() {
		return (int) Math.round(value * steps);
	}

	@Override
	public void onClick(double mouseX, double mouseY) {
		held = true;
		super.onClick(mouseX, mouseY);
	}

	@Override
	protected void updateMessage() {
		setMessage(label.apply(step() * 100 / steps));
	}

	@Override
	protected void applyValue() {
		if (step() != sent) {
			sent = step();
			send.accept(sent);
		}
	}
}
