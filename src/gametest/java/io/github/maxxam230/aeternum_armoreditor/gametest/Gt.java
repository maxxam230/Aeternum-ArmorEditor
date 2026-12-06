package io.github.maxxam230.aeternum_armoreditor.gametest;

import io.github.maxxam230.aeternum_armoreditor.client.ClientConfig;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;

/** Small helpers shared by the game test. */
final class Gt {
	static void style(ClientGameTestContext c, ClientConfig.EditorStyle style) {
		c.runOnClient(mc -> {
			ClientConfig cfg = ClientConfig.get();
			cfg.editorStyle = style;
			cfg.animations = false; // deterministic screenshots
			cfg.seenTour = true;
			cfg.showHint = false;
		});
	}

	static void guiScale(ClientGameTestContext c, int scale) {
		c.runOnClient(mc -> {
			mc.options.guiScale().set(scale);
			mc.resizeGui();
		});
		c.waitTicks(3);
	}

	/** Resizes the window so the wanted GUI scale is possible (a scale needs 320x240 GUI units), then sets it. */
	static void setScale(ClientGameTestContext c, int scale) {
		int w = scale <= 2 ? 854 : scale == 3 ? 1000 : 1280;
		int h = scale <= 2 ? 480 : scale == 3 ? 750 : 960;
		boolean small = c.computeOnClient(mc -> mc.getWindow().getWidth() < 400);
		if (!small) {
			c.getInput().resizeWindow(w, h);
			c.waitTicks(6);
		}
		guiScale(c, scale);
		c.waitTicks(3);
		String info = c.computeOnClient(mc -> "actual=" + (int) mc.getWindow().getGuiScale() + " window=" + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight());
		System.out.println("[GT] SCALE requested=" + scale + " " + info);
	}

	static void scrollMid(ClientGameTestContext c, double amount) {
		double[] mid = c.computeOnClient(mc -> new double[]{mc.gui.screen().width / 2.0, mc.gui.screen().height / 2.0});
		hover(c, mid[0], mid[1]);
		c.getInput().scroll(amount);
		c.waitTicks(3);
	}

	static Screen screen(ClientGameTestContext c) {
		return c.computeOnClient(mc -> mc.gui.screen());
	}

	static String screenName(ClientGameTestContext c) {
		return c.computeOnClient(mc -> mc.gui.screen() == null ? "null" : mc.gui.screen().getClass().getSimpleName());
	}

	static int scale(ClientGameTestContext c) {
		return c.computeOnClient(mc -> (int) mc.getWindow().getGuiScale());
	}

	/** Click a point given in GUI units. */
	static void clickGui(ClientGameTestContext c, double gx, double gy, int button) {
		int s = scale(c);
		c.getInput().setCursorPos(gx * s, gy * s);
		c.waitTick();
		c.getInput().pressMouse(button);
		c.waitTicks(2);
	}

	static void left(ClientGameTestContext c, double gx, double gy) {
		clickGui(c, gx, gy, InputConstants.MOUSE_BUTTON_LEFT);
	}

	static void right(ClientGameTestContext c, double gx, double gy) {
		clickGui(c, gx, gy, InputConstants.MOUSE_BUTTON_RIGHT);
	}

	static void hover(ClientGameTestContext c, double gx, double gy) {
		int s = scale(c);
		c.getInput().setCursorPos(gx * s, gy * s);
		c.waitTicks(3);
	}

	static List<AbstractWidget> widgets(Screen s) {
		List<AbstractWidget> out = new ArrayList<>();
		collect(s.children(), out);
		return out;
	}

	private static void collect(List<? extends GuiEventListener> list, List<AbstractWidget> out) {
		for (GuiEventListener l : list) {
			if (l instanceof AbstractWidget w) out.add(w);
			if (l instanceof ContainerEventHandler h) collect(h.children(), out);
		}
	}

	static String dump(ClientGameTestContext c) {
		return c.computeOnClient(mc -> {
			StringBuilder sb = new StringBuilder("SCREEN " + mc.gui.screen().getClass().getSimpleName() + " " + mc.gui.screen().width + "x" + mc.gui.screen().height + "\n");
			for (AbstractWidget w : widgets(mc.gui.screen())) {
				sb.append("  ").append(w.getClass().getSimpleName()).append(" '").append(w.getMessage().getString()).append("' ")
						.append(w.getX()).append(',').append(w.getY()).append(' ').append(w.getWidth()).append('x').append(w.getHeight())
						.append(w.visible ? "" : " HIDDEN").append(w.active ? "" : " INACTIVE").append('\n');
			}
			return sb.toString();
		});
	}

	/** Click the first active visible widget whose label equals/contains the text. */
	static boolean clickLabel(ClientGameTestContext c, String text) {
		double[] pos = c.computeOnClient(mc -> {
			for (AbstractWidget w : widgets(mc.gui.screen())) {
				if (w.visible && w.getMessage().getString().equals(text)) {
					return new double[]{w.getX() + w.getWidth() / 2.0, w.getY() + w.getHeight() / 2.0};
				}
			}
			return null;
		});
		if (pos == null) return false;
		left(c, pos[0], pos[1]);
		return true;
	}

	static List<AbstractWidget> cardsNow(net.minecraft.client.Minecraft mc) {
		List<AbstractWidget> out = new ArrayList<>();
		for (AbstractWidget w : widgets(mc.gui.screen())) {
			if (w.getClass().getSimpleName().equals("PresetCard") && w.visible) out.add(w);
		}
		return out;
	}

	static List<AbstractWidget> cardsOf(ClientGameTestContext c) {
		return c.computeOnClient(Gt::cardsNow);
	}

	private Gt() {
	}
}
