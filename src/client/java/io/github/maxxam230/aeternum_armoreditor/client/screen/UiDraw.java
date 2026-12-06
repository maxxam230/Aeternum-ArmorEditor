package io.github.maxxam230.aeternum_armoreditor.client.screen;

import io.github.maxxam230.aeternum_armoreditor.StandState;
import io.github.maxxam230.aeternum_armoreditor.StandState.Part;
import io.github.maxxam230.aeternum_armoreditor.client.ClientConfig;
import io.github.maxxam230.aeternum_armoreditor.client.screen.modern.ModernSkin;
import io.github.maxxam230.aeternum_armoreditor.client.screen.modern.ModernTheme;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.ArmorStandRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.decoration.ArmorStand;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Shared drawing for panels, sunken frames, slots and 3D armor stand previews. Follows the editor
 * style: vanilla-like gray for Classic, dark glass for Modern.
 */
public final class UiDraw {
	public static final int TEXT_DARK = 0xFF404040;
	public static final int TEXT_MUTED = 0xFF6B6B6B;
	public static final int ACCENT = 0xFFFFE080;
	private static final Identifier SLOT_SPRITE = Identifier.withDefaultNamespace("container/slot");

	public static boolean modern() {
		return ClientConfig.get().modern();
	}

	/**
	 * A tooltip whose lines may contain newlines; every line is wrapped, so a "
" in a lang string
	 * becomes a real line break instead of a missing-glyph box.
	 */
	public static void tooltip(GuiGraphicsExtractor g, net.minecraft.client.gui.Font font, java.util.List<net.minecraft.network.chat.Component> lines, int x, int y) {
		java.util.List<net.minecraft.util.FormattedCharSequence> wrapped = new java.util.ArrayList<>();
		for (net.minecraft.network.chat.Component line : lines) {
			wrapped.addAll(font.split(line, 200));
		}
		g.setTooltipForNextFrame(font, wrapped, x, y);
	}

	public static void tooltip(GuiGraphicsExtractor g, net.minecraft.client.gui.Font font, net.minecraft.network.chat.Component text, int x, int y) {
		tooltip(g, font, java.util.List.of(text), x, y);
	}

	/** Body text on a panel. */
	public static int textDark() {
		return modern() ? ModernTheme.TEXT : TEXT_DARK;
	}

	/** Secondary text on a panel. */
	public static int textMuted() {
		return modern() ? ModernTheme.TEXT_MUTED : TEXT_MUTED;
	}

	/** Highlights (selected part, saved-preset star). */
	public static int accent() {
		return modern() ? ModernTheme.ACCENT : ACCENT;
	}

	/** An 18×18 inventory slot frame at x, y. */
	public static void slot(GuiGraphicsExtractor g, int x, int y) {
		if (modern()) {
			ModernSkin.slot(g, x, y, 18);
		} else {
			g.blitSprite(RenderPipelines.GUI_TEXTURED, SLOT_SPRITE, x, y, 18, 18);
		}
	}

	/** A small padlock, 7×9. */
	public static void padlock(GuiGraphicsExtractor g, int x, int y, int color) {
		ModernTheme.padlock(g, x, y, color);
	}

	/** A tiny gold padlock in the top-right corner of an 18×18 slot whose top-left is at (x, y). */
	public static void slotLock(GuiGraphicsExtractor g, int x, int y) {
		g.fill(x + 11, y + 1, x + 18, y + 9, 0xC0000000);
		ModernTheme.padlockSmall(g, x + 12, y + 1, 0xFFFFC857);
	}

	/** The classic inventory panel: black rounded outline, white top-left bevel, dark bottom-right bevel. */
	public static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		if (modern()) {
			ModernTheme.glassPanel(g, x, y, x + w, y + h, 6, 1.0F);
			return;
		}
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFFC6C6C6);
		g.fill(x + 1, y + 1, x + w - 3, y + 3, 0xFFFFFFFF);
		g.fill(x + 1, y + 1, x + 3, y + h - 3, 0xFFFFFFFF);
		g.fill(x + 3, y + h - 3, x + w - 1, y + h - 1, 0xFF555555);
		g.fill(x + w - 3, y + 3, x + w - 1, y + h - 1, 0xFF555555);
		g.fill(x + 2, y, x + w - 2, y + 1, 0xFF000000);
		g.fill(x + 2, y + h - 1, x + w - 2, y + h, 0xFF000000);
		g.fill(x, y + 2, x + 1, y + h - 2, 0xFF000000);
		g.fill(x + w - 1, y + 2, x + w, y + h - 2, 0xFF000000);
		g.fill(x + 1, y + 1, x + 2, y + 2, 0xFF000000);
		g.fill(x + w - 2, y + 1, x + w - 1, y + 2, 0xFF000000);
		g.fill(x + 1, y + h - 2, x + 2, y + h - 1, 0xFF000000);
		g.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, 0xFF000000);
	}

	/** A sunken slot-style frame with a soft dark gradient, like the inventory's player preview. */
	public static void inset(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, boolean lit) {
		if (modern()) {
			ModernTheme.roundRect(g, x0, y0, x1, y1, 4, ModernTheme.WELL);
			g.fillGradient(x0 + 1, y0 + 2, x1 - 1, y1 - 2, lit ? 0xFF262E40 : 0xFF181D28, lit ? 0xFF10141C : 0xFF0B0E14);
			ModernTheme.roundOutline(g, x0, y0, x1, y1, 4, lit ? ModernTheme.alpha(ModernTheme.ACCENT, 0.8F) : ModernTheme.BORDER);
			return;
		}
		g.fill(x0, y0, x1, y1, 0xFFFFFFFF);
		g.fill(x0, y0, x1 - 1, y1 - 1, 0xFF373737);
		g.fillGradient(x0 + 1, y0 + 1, x1 - 1, y1 - 1, lit ? 0xFF4A515C : 0xFF3A3F47, lit ? 0xFF1C1F24 : 0xFF15171B);
	}

	/** A faint elliptical floor shadow centred on {@code cx}. */
	public static void floor(GuiGraphicsExtractor g, int cx, int floorY, int radius) {
		for (int i = 0; i < 4; i++) {
			int half = radius - i * radius / 5;
			g.fill(cx - half, floorY - 1 + i / 2, cx + half, floorY + 2 - i / 2, 0x18000000 + (i * 0x0A000000));
		}
	}

	/** A 1px vertical divider using the panel's own bevel colours. */
	public static void divider(GuiGraphicsExtractor g, int x, int y0, int y1) {
		if (modern()) {
			g.fill(x, y0, x + 1, y1, ModernTheme.BORDER);
			return;
		}
		g.fill(x, y0, x + 1, y1, 0xFF8B8B8B);
		g.fill(x + 1, y0, x + 2, y1, 0xFFFFFFFF);
	}

	/** Where and how a stand preview is drawn, shared by drawing and click-picking. */
	public record View(int x0, int y0, int x1, int y1, int floorY, float yaw, float pitch, float size) {
		float centerX() {
			return (this.x0 + this.x1) / 2.0F;
		}

		float centerY() {
			return (this.y0 + this.y1) / 2.0F;
		}
	}

	/** How far (in blocks) the preview keeps the home floor in frame; further out, only the stand is framed. */
	public static final float FRAME_RANGE = 3.0F;

	/**
	 * Where a stand offset by {@code offsetY} blocks is drawn so that it, and its home floor when close
	 * enough, stay inside the preview.
	 *
	 * @param size        pixels per block, including the user's zoom
	 * @param homeY       y of the floor the stand was placed on
	 * @param standY      y of the stand's feet
	 * @param homeVisible whether the home floor is in frame (otherwise {@code homeBelow} says which edge it is past)
	 */
	public record Frame(float size, int homeY, int standY, boolean homeVisible, boolean homeBelow) {
	}

	/**
	 * Frames a stand in the box between {@code top} and {@code bottom}. With no offset the stand stands on
	 * {@code baseFloor} at {@code baseSize} pixels per block; with an offset the stand shrinks (and the view
	 * shifts) until stand and home floor fit. The user's zoom grows the stand about its floor afterwards.
	 */
	public static Frame frame(int top, int bottom, int baseFloor, float baseSize, float offsetY, float zoom) {
		float d = Mth.clamp(offsetY, -FRAME_RANGE, FRAME_RANGE);
		float low = Math.min(0.0F, d);
		float high = Math.max(0.0F, d) + 2.0F;
		float avail = Math.max(2.0F * baseSize, bottom - top - 8.0F);
		float fit = Math.min(1.0F, avail / ((high - low) * baseSize));
		float size = baseSize * fit;
		float home = baseFloor - baseSize + (low + high) / 2.0F * size;
		float feet = home - low * size;
		float head = home - high * size;
		if (head < top + 4.0F) {
			home += top + 4.0F - head;
		} else if (feet > bottom - 4.0F) {
			home -= feet - (bottom - 4.0F);
		}
		int homeY = Math.round(home);
		boolean visible = Math.abs(offsetY) <= FRAME_RANGE;
		return new Frame(size * zoom, homeY, Math.round(home - d * size), visible, offsetY > 0.0F);
	}

	/** A faint dashed line (or an edge arrow when out of frame) showing where the stand's home floor is. */
	public static void homeMarker(GuiGraphicsExtractor g, Frame frame, int x0, int x1, int top, int bottom) {
		int color = 0x66B8C4D0;
		if (frame.homeVisible()) {
			for (int x = x0 + 3; x < x1 - 3; x += 6) {
				g.fill(x, frame.homeY(), Math.min(x + 3, x1 - 3), frame.homeY() + 1, color);
			}
			return;
		}
		net.minecraft.client.gui.Font font = Minecraft.getInstance().font;
		// Home lies below a raised stand and above a sunken one.
		String arrow = frame.homeBelow() ? "▼" : "▲";
		int y = frame.homeBelow() ? bottom - font.lineHeight - 2 : top + 2;
		g.text(font, arrow, x1 - font.width(arrow) - 14, y, color, false);
	}

	/**
	 * Draws an armor stand in a GUI box with its feet on {@code view.floorY}.
	 *
	 * @param override  when set, pose and flags come from here instead of the entity (no network lag)
	 * @param offsetY   raise (+) or sink (-) the stand relative to the floor, in blocks
	 */
	public static void stand(GuiGraphicsExtractor g, ArmorStand entity, @Nullable StandState override, View view, float offsetY) {
		EntityRenderer<? super ArmorStand, ?> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
		EntityRenderState renderState = renderer.createRenderState(entity, 1.0F);
		if (renderState instanceof ArmorStandRenderState s) {
			if (override != null) {
				s.headPose = override.get(Part.HEAD);
				s.bodyPose = override.get(Part.BODY);
				s.leftArmPose = override.get(Part.LEFT_ARM);
				s.rightArmPose = override.get(Part.RIGHT_ARM);
				s.leftLegPose = override.get(Part.LEFT_LEG);
				s.rightLegPose = override.get(Part.RIGHT_LEG);
				s.showArms = override.showArms;
				s.showBasePlate = override.basePlate;
				s.isInvisible = override.invisible;
			}
			s.isInvisibleToPlayer = false; // invisible stands show as a translucent ghost
			s.bodyRot = 180.0F + view.yaw;
			s.wiggle = 100.0F;
			s.nameTag = null;
		}
		renderState.shadowPieces.clear();
		renderState.outlineColor = 0;

		float originY = view.floorY - offsetY * view.size;
		Vector3f translation = new Vector3f(0.0F, (originY - view.centerY()) / view.size, 0.0F);
		Quaternionf pitch = new Quaternionf().rotateX(view.pitch * Mth.DEG_TO_RAD);
		Quaternionf rotation = new Quaternionf().rotateZ(Mth.PI).mul(pitch);
		g.entity(renderState, view.size, translation, rotation, pitch, view.x0, view.y0, view.x1, view.y1);
	}

	private UiDraw() {
	}
}
