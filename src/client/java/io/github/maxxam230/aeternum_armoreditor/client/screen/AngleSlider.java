package io.github.maxxam230.aeternum_armoreditor.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;

/**
 * A vanilla slider over an angle range that snaps to whole degrees (or 15° while holding Shift).
 * Double-click it, or press Enter while it is focused, to type an exact value instead.
 */
public class AngleSlider extends AbstractSliderButton {
	private final Component label;
	private final double min;
	private final double max;
	private final DoubleSupplier getter;
	private final DoubleConsumer setter;
	private final Runnable onBeginEdit;
	/** Called with true when typing was requested by a double-click (the first click already changed the value). */
	private final Consumer<Boolean> onTypeRequest;

	public AngleSlider(int x, int y, int width, Component label, double min, double max,
					   DoubleSupplier getter, DoubleConsumer setter, Runnable onBeginEdit, Consumer<Boolean> onTypeRequest) {
		super(x, y, width, 20, Component.empty(), 0.0);
		this.label = label;
		this.min = min;
		this.max = max;
		this.getter = getter;
		this.setter = setter;
		this.onBeginEdit = onBeginEdit;
		this.onTypeRequest = onTypeRequest;
		this.refresh();
	}

	public double min() {
		return this.min;
	}

	public double max() {
		return this.max;
	}

	public Component label() {
		return this.label;
	}

	/** Pulls the current value from the model, e.g. after a preset or undo. */
	public void refresh() {
		this.value = Mth.clamp((this.displayAngle() - this.min) / (this.max - this.min), 0.0, 1.0);
		this.updateMessage();
	}

	/** The model's angle mapped into this slider's range (stand yaw is [-180, 180) but shown as [0, 360)). */
	public double displayAngle() {
		double angle = this.getter.getAsDouble();
		while (angle < this.min) angle += 360.0;
		while (angle > this.max) angle -= 360.0;
		return angle;
	}

	private double angle() {
		return this.min + this.value * (this.max - this.min);
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		if (doubleClick) {
			this.onTypeRequest.accept(true);
			return;
		}
		this.onBeginEdit.run();
		super.onClick(event, doubleClick);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isConfirmation()) {
			this.onTypeRequest.accept(false);
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	protected void updateMessage() {
		this.setMessage(Component.translatable("gui.aeternum-armoreditor.angle", this.label, Math.round(this.angle())));
	}

	@Override
	protected void applyValue() {
		double step = Minecraft.getInstance().hasShiftDown() ? 15.0 : 1.0;
		double snapped = Mth.clamp(Math.round(this.angle() / step) * step, this.min, this.max);
		this.value = (snapped - this.min) / (this.max - this.min);
		this.setter.accept(snapped);
	}
}
