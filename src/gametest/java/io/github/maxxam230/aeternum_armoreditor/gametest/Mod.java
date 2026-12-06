package io.github.maxxam230.aeternum_armoreditor.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** Finds and clicks things in the Modern editor through reflection (its nodes are not widgets). */
final class Mod {
	static boolean isModern(Screen s) {
		return s != null && s.getClass().getSimpleName().equals("ModernEditorScreen");
	}

	static void tab(ClientGameTestContext c, String tabName) {
		int[] r = c.computeOnClient(mc -> {
			Map<?, ?> rects = (Map<?, ?>) Refl.get(mc.gui.screen(), "tabRects");
			for (Map.Entry<?, ?> e : rects.entrySet()) {
				if (((Enum<?>) e.getKey()).name().equalsIgnoreCase(tabName)) return (int[]) e.getValue();
			}
			return null;
		});
		if (r == null) throw new RuntimeException("no modern tab " + tabName);
		Gt.left(c, r[0] + r[2] / 2.0, r[1] + r[3] / 2.0);
		c.waitTicks(4);
	}

	static Object section(Screen s, String tabName) {
		Map<?, ?> sections = (Map<?, ?>) Refl.get(s, "sections");
		for (Map.Entry<?, ?> e : sections.entrySet()) {
			if (((Enum<?>) e.getKey()).name().equalsIgnoreCase(tabName)) return e.getValue();
		}
		throw new RuntimeException("no section " + tabName);
	}

	static String nodeLabel(Object n) {
		String k = n.getClass().getSimpleName();
		try {
			if (k.equals("Button")) return ((Supplier<Component>) Refl.get(n, "label")).get().getString();
			if (k.equals("Switch")) return ((Component) Refl.get(n, "label")).getString();
		} catch (RuntimeException e) {
			return "";
		}
		return "";
	}

	/** Absolute centre {x, y} (GUI units) of a section node found by label, scrolling it into view. */
	static double[] node(ClientGameTestContext c, String tabName, String label) {
		for (int attempt = 0; attempt < 2; attempt++) {
			double[] res = c.computeOnClient(mc -> {
				Screen s = mc.gui.screen();
				Object sec = section(s, tabName);
				int cy = Refl.i(s, "cy");
				int ch = Refl.i(s, "ch");
				int cx = Refl.i(s, "cx");
				for (Object n : (List<?>) Refl.get(sec, "nodes")) {
					if (!nodeLabel(n).equals(label)) continue;
					int y = Refl.i(n, "y");
					int h = Refl.i(n, "h");
					float scroll = ((Number) Refl.get(sec, "scroll")).floatValue();
					if (y - scroll < 0 || y - scroll + h > ch) {
						float t = Math.max(0, y - 8);
						setScroll(sec, t);
						scroll = t;
					}
					return new double[]{cx + Refl.i(n, "x") + Refl.i(n, "w") / 2.0, cy + y - scroll + h / 2.0};
				}
				return null;
			});
			if (res == null) throw new RuntimeException("no modern node '" + label + "' in " + tabName);
			if (attempt == 0) c.waitTicks(2);
			else return res;
		}
		return null;
	}

	private static void setScroll(Object sec, float v) {
		try {
			for (String f : new String[]{"scroll", "scrollTarget"}) {
				java.lang.reflect.Field fld = sec.getClass().getDeclaredField(f);
				fld.setAccessible(true);
				fld.setFloat(sec, v);
			}
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException(e);
		}
	}

	static void clickNode(ClientGameTestContext c, String tabName, String label) {
		double[] p = node(c, tabName, label);
		Gt.left(c, p[0], p[1]);
		c.waitTicks(3);
	}

	/** Toolbar button by glyph. */
	static void tool(ClientGameTestContext c, String glyph) {
		double[] p = c.computeOnClient(mc -> {
			for (Object b : (List<?>) Refl.get(mc.gui.screen(), "chrome")) {
				if (glyph.equals(Refl.get(b, "glyph"))) {
					return new double[]{Refl.i(b, "x") + Refl.i(b, "w") / 2.0, Refl.i(b, "y") + Refl.i(b, "h") / 2.0};
				}
			}
			return null;
		});
		if (p == null) throw new RuntimeException("no toolbar glyph " + glyph);
		Gt.left(c, p[0], p[1]);
		c.waitTicks(4);
	}

	/** Centre of a custom node in a section by its width (to find the preview slots etc). */
	static double[] customByWidth(ClientGameTestContext c, String tabName, int width, int idx) {
		return c.computeOnClient(mc -> {
			Screen s = mc.gui.screen();
			Object sec = section(s, tabName);
			int cy = Refl.i(s, "cy");
			int cx = Refl.i(s, "cx");
			float scroll = ((Number) Refl.get(sec, "scroll")).floatValue();
			for (Object n : (List<?>) Refl.get(sec, "nodes")) {
				if (n.getClass().getSimpleName().equals("Custom") && Refl.i(n, "w") == width) {
					return new double[]{cx + Refl.i(n, "x"), cy + Refl.i(n, "y") - scroll, Refl.i(n, "w"), Refl.i(n, "h")};
				}
			}
			return null;
		});
	}

	/** Library category chips: abs {x,y,w,h} per chip. */
	@SuppressWarnings("unchecked")
	static List<double[]> chips(ClientGameTestContext c) {
		return c.computeOnClient(mc -> {
			Screen s = mc.gui.screen();
			Object sec = section(s, "library");
			Object first = ((List<?>) Refl.get(sec, "nodes")).get(0);
			int cy = Refl.i(s, "cy");
			int cx = Refl.i(s, "cx");
			float scroll = ((Number) Refl.get(sec, "scroll")).floatValue();
			List<int[]> chips = (List<int[]>) Refl.call(s, "categoryChips");
			List<double[]> out = new java.util.ArrayList<>();
			for (int[] ch : chips) {
				out.add(new double[]{cx + ch[1], cy + Refl.i(first, "y") + ch[2] - scroll, ch[3], 13});
			}
			return out;
		});
	}

	/** Modern library cards as widgets. */
	static List<AbstractWidget> cards(ClientGameTestContext c) {
		return c.computeOnClient(mc -> {
			List<AbstractWidget> out = new java.util.ArrayList<>();
			for (Object slot : (List<?>) Refl.get(mc.gui.screen(), "cards")) {
				out.add((AbstractWidget) Refl.get(slot, "card"));
			}
			return out;
		});
	}

	static List<AbstractWidget> cardsNow(net.minecraft.client.Minecraft mc) {
		List<AbstractWidget> out = new java.util.ArrayList<>();
		for (Object slot : (List<?>) Refl.get(mc.gui.screen(), "cards")) {
			out.add((AbstractWidget) Refl.get(slot, "card"));
		}
		return out;
	}

	static boolean hasPicker(ClientGameTestContext c) {
		return c.computeOnClient(mc -> Refl.get(mc.gui.screen(), "picker") != null);
	}

	/** Absolute centre of picker cell index. */
	static double[] pickerCell(ClientGameTestContext c, int index) {
		return c.computeOnClient(mc -> {
			Object p = Refl.get(mc.gui.screen(), "picker");
			if (p == null) return null;
			int col = index % 9;
			int row = index / 9;
			return new double[]{Refl.i(p, "x") + 4 + col * 18 + 9, Refl.i(p, "y") + 16 + row * 18 + 9};
		});
	}

	/** Absolute centre of a Modern library card by title, scrolling the section so it is visible. */
	static double[] cardAbs(ClientGameTestContext c, String title) {
		for (int attempt = 0; attempt < 3; attempt++) {
			double[] r = c.computeOnClient(mc -> {
				Screen s = mc.gui.screen();
				Object sec = section(s, "library");
				Object grid = Refl.get(s, "grid");
				int cy = Refl.i(s, "cy");
				int ch = Refl.i(s, "ch");
				int cx = Refl.i(s, "cx");
				for (Object slot : (List<?>) Refl.get(s, "cards")) {
					AbstractWidget card = (AbstractWidget) Refl.get(slot, "card");
					if (!card.getMessage().getString().equals(title)) continue;
					float fx = ((Number) Refl.get(Refl.get(slot, "x"), "value")).floatValue();
					float fy = ((Number) Refl.get(Refl.get(slot, "y"), "value")).floatValue();
					float scroll = ((Number) Refl.get(sec, "scroll")).floatValue();
					double ay = cy + Refl.i(grid, "y") + fy - scroll;
					if (ay < cy + 2 || ay + 84 > cy + ch - 2) {
						setScroll(sec, (float) Math.max(0, Refl.i(grid, "y") + fy - 6));
						return new double[]{-1, 0};
					}
					return new double[]{cx + Refl.i(grid, "x") + fx + 36, ay + 40};
				}
				return null;
			});
			if (r == null) throw new RuntimeException("no modern card " + title);
			if (r[0] >= 0) return r;
			c.waitTicks(3);
		}
		throw new RuntimeException("card never became visible: " + title);
	}

	/** Debug: describes every node of a section and which one is hit at gui point (px, py). */
	static String dumpNodes(ClientGameTestContext c, String tabName, double px, double py) {
		return c.computeOnClient(mc -> {
			Screen s = mc.gui.screen();
			Object sec = section(s, tabName);
			int cy = Refl.i(s, "cy");
			int cx = Refl.i(s, "cx");
			float scroll = ((Number) Refl.get(sec, "scroll")).floatValue();
			StringBuilder sb = new StringBuilder("cx=" + cx + " cy=" + cy + " ch=" + Refl.i(s, "ch") + " scroll=" + scroll + " point=" + px + "," + py + "\n");
			double lx = px - cx;
			double ly = py - cy + scroll;
			boolean first = true;
			for (Object n : (List<?>) Refl.get(sec, "nodes")) {
				int x = Refl.i(n, "x"), y = Refl.i(n, "y"), w = Refl.i(n, "w"), h = Refl.i(n, "h");
				boolean hit = lx - x >= 0 && ly - y >= 0 && lx - x < w && ly - y < h;
				float appear = ((Number) Refl.get(n, "appear")).floatValue();
				if (hit || y < 120) {
					sb.append("   ").append(n.getClass().getSimpleName()).append(' ').append(x).append(',').append(y).append(' ').append(w).append('x').append(h)
							.append(" appear=").append(appear).append(hit ? (first && appear > 0.5F ? " <== HIT FIRST" : " (hit)") : "").append('\n');
				}
				if (hit && appear > 0.5F) first = false;
			}
			return sb.toString();
		});
	}

	private Mod() {
	}
}
