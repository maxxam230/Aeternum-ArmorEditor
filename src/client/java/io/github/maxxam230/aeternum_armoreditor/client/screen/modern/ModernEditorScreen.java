package io.github.maxxam230.aeternum_armoreditor.client.screen.modern;

import io.github.maxxam230.aeternum_armoreditor.StandState;
import io.github.maxxam230.aeternum_armoreditor.StandState.Part;
import io.github.maxxam230.aeternum_armoreditor.client.ClientConfig;
import io.github.maxxam230.aeternum_armoreditor.client.EditorController;
import io.github.maxxam230.aeternum_armoreditor.client.EditorKeys;
import io.github.maxxam230.aeternum_armoreditor.client.EditorSession;
import io.github.maxxam230.aeternum_armoreditor.client.library.PlayerLibrary;
import io.github.maxxam230.aeternum_armoreditor.client.screen.ClientSettingsScreen;
import io.github.maxxam230.aeternum_armoreditor.client.screen.EditorHost;
import io.github.maxxam230.aeternum_armoreditor.client.screen.EditorScreens;
import io.github.maxxam230.aeternum_armoreditor.client.screen.EquipmentRow;
import io.github.maxxam230.aeternum_armoreditor.client.screen.GuideScreen;
import io.github.maxxam230.aeternum_armoreditor.client.screen.HintBar;
import io.github.maxxam230.aeternum_armoreditor.client.screen.ItemPickerPopup;
import io.github.maxxam230.aeternum_armoreditor.client.screen.LibraryModel;
import io.github.maxxam230.aeternum_armoreditor.client.screen.PartPicker;
import io.github.maxxam230.aeternum_armoreditor.client.screen.PresetCard;
import io.github.maxxam230.aeternum_armoreditor.client.screen.SavePresetScreen;
import io.github.maxxam230.aeternum_armoreditor.client.screen.PoseLibraryScreen;
import io.github.maxxam230.aeternum_armoreditor.client.screen.UiDraw;
import io.github.maxxam230.aeternum_armoreditor.menu.StandEquipmentMenu;
import io.github.maxxam230.aeternum_armoreditor.network.StandActionPayload;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector2f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The modern editor: a big 3D viewport and a sidebar of animated sections (Pose, Stand, Move, Items,
 * Library). Adapts to the screen: a side panel on wide screens, a bottom sheet on narrow ones. Every
 * editing action goes through the same {@link EditorController} as the classic editor.
 */
public class ModernEditorScreen extends Screen implements EditorHost, ModernSkin.Themed {
	private static final int STATUS_H = 13;
	private static final int CARD_GAP = 6;

	private enum Mode { WIDE, MEDIUM, NARROW }

	enum Tab {
		POSE("✦"), STAND("▣"), MOVE("✥"), ITEMS("⚔"), LIBRARY("▤");

		final String icon;

		Tab(String icon) {
			this.icon = icon;
		}

		Component label() {
			return Component.translatable("gui.aeternum-armoreditor.modern.tab." + this.name().toLowerCase(Locale.ROOT));
		}
	}

	private static Tab lastTab = Tab.POSE;
	private static float sheetFraction = 0.55F;

	private final EditorSession session;
	private final StandState state;
	private final ClientConfig config = ClientConfig.get();
	private final EditorController controller;
	private final HintBar hints = new HintBar(HintBar.Context.EDITOR_POSE).modern();
	private final Ui.Ctx ctx = new Ui.Ctx();

	private boolean switchingToChild;
	private boolean replayOpen = true;
	private final Anim.Tween openTween = new Anim.Tween(420L);
	private final Anim.Tween closeTween = new Anim.Tween(150L);
	private boolean closing;

	// Layout.
	private Mode mode = Mode.WIDE;
	private int vx, vy, vw, vh;
	private int sx, sy, sw, sh;
	private int railX, railY, railW, railH;
	private int cx, cy, cw, ch;
	private int headerY;
	private final Map<Tab, int[]> tabRects = new EnumMap<>(Tab.class);

	// Sections and tab switching.
	private Tab tab = lastTab;
	private @Nullable Tab prevTab;
	private int tabDir = 1;
	private final Anim.Tween tabTween = new Anim.Tween(260L);
	private final Map<Tab, Ui.Section> sections = new EnumMap<>(Tab.class);
	private final Anim.Spring railLead = Anim.Spring.ui(0.0F);
	private final Anim.Spring railTrail = new Anim.Spring(0.0F, 120.0F, 18.0F);
	private boolean railPlaced;
	private final Map<Tab, Anim.Spring> tabBounce = new EnumMap<>(Tab.class);
	private Ui.@Nullable Node activeNode;
	private int activeOx, activeOy;
	private final List<Ui.Node> chrome = new ArrayList<>();
	private final Anim.Tween copyFlash = new Anim.Tween(450L);

	// Viewport.
	private enum Drag { NONE, ORBIT, POSE, SHEET }

	private Drag drag = Drag.NONE;
	private float orbitVelocity;
	private final Anim.Spring zoom = Anim.Spring.ui(1.0F);
	private long lastInteraction = Anim.millis();
	private @Nullable StandState tweenFrom;
	private final Anim.Tween poseTween = new Anim.Tween(260L);
	private final Anim.Tween pulse = new Anim.Tween(520L);
	private @Nullable Part hoveredPart;
	private float hoveredFade;
	private @Nullable Part lastSelected;

	// Toasts.
	private record Toast(Component text, long born, Anim.Spring slot) {
	}

	private final List<Toast> toasts = new ArrayList<>();

	// Typing an exact angle.
	private @Nullable EditBox angleBox;
	private int typingAxis;
	private float typingMin, typingMax;

	// Library.
	private EditBox searchBox;
	private String search = "";
	private LibraryModel.Tab libTab = LibraryModel.initialTab();
	private final List<CardSlot> cards = new ArrayList<>();
	private Ui.@Nullable Custom grid;
	private int gridColumns = 2;
	private final LibraryModel.HoverPreview hoverPreview;
	private PresetCard.@Nullable Model hoveredModel;
	private @Nullable ItemPickerPopup picker;
	private @Nullable Menu menu;
	private int librarySize = PlayerLibrary.get().entries().size();
	private final Anim.Tween fly = new Anim.Tween(650L);

	// Undo / redo button spins.
	private final Anim.Tween undoSpin = new Anim.Tween(420L);
	private final Anim.Tween redoSpin = new Anim.Tween(420L);

	// First-time tour.
	private int tourStep = -1;
	private final Anim.Spring[] spot = {Anim.Spring.ui(0), Anim.Spring.ui(0), Anim.Spring.ui(0), Anim.Spring.ui(0)};
	private boolean spotPlaced;
	private final Anim.Tween cardPop = new Anim.Tween(380L);
	private final List<Ui.Button> tourButtons = new ArrayList<>();

	private static final class CardSlot {
		PresetCard.Model model;
		PresetCard card;
		final Anim.Spring x = Anim.Spring.ui(0);
		final Anim.Spring y = Anim.Spring.ui(0);
		long appearAt;
		float hover;
	}

	public ModernEditorScreen(EditorSession session) {
		super(Component.translatable("gui.aeternum-armoreditor.title"));
		this.session = session;
		this.state = session.state;
		this.hoverPreview = new LibraryModel.HoverPreview(session);
		this.controller = new EditorController(session, new EditorController.Listener() {
			@Override
			public void refresh() {
			}

			@Override
			public void notify(Component message) {
				ModernEditorScreen.this.toast(message);
			}

			@Override
			public void limitHit(int dir) {
				Ui.Button button = ModernEditorScreen.this.moveButtons[dir];
				if (button != null) {
					button.warn.restart();
					button.shake.restart();
				}
			}

			@Override
			public void poseJumped(StandState from) {
				ModernEditorScreen.this.tweenFrom = from;
				ModernEditorScreen.this.poseTween.restart();
			}
		});
		for (Tab t : Tab.values()) {
			this.tabBounce.put(t, Anim.Spring.bouncy(1.0F));
		}
	}

	@Override
	public Screen asScreen() {
		return this;
	}

	@Override
	public EditorController controller() {
		return this.controller;
	}

	// ------------------------------------------------------------------ layout

	@Override
	protected void init() {
		this.switchingToChild = false;
		this.angleBox = null;
		this.activeNode = null;
		this.picker = null;
		this.menu = null;
		Ui.refusals = this::toast;
		if (this.replayOpen) {
			this.replayOpen = false;
			this.openTween.restart();
		}
		this.layout();
		this.buildChrome();
		this.buildSections();

		this.searchBox = new EditBox(this.font, 0, 0, 10, 14, Component.translatable("gui.aeternum-armoreditor.library.search"));
		this.searchBox.setHint(Component.translatable("gui.aeternum-armoreditor.library.search").withStyle(ChatFormatting.DARK_GRAY));
		this.searchBox.setValue(this.search);
		this.searchBox.setResponder(value -> {
			this.search = value;
			this.rebuildCards(false);
		});
		this.addRenderableWidget(this.searchBox);
		this.placeSearchBox();

		// Back from "Save pose…": fly a card onto the Library tab.
		int size = PlayerLibrary.get().entries().size();
		if (size > this.librarySize) {
			this.fly.restart();
			this.toast(Component.translatable("gui.aeternum-armoreditor.modern.saved"));
		}
		this.librarySize = size;
		this.rebuildCards(true);

		if (!this.config.seenTour && this.tourStep < 0) {
			this.tourStep = 0;
		}
		if (this.tourStep >= 0) {
			this.startTourStep();
		}
	}

	private void layout() {
		int m = this.width < 400 ? 4 : 8;
		int bottom = this.height - STATUS_H;
		// Side by side whenever the window is wide, or landscape and still roomy enough (4:3 windows); a bottom sheet otherwise.
		if (this.width >= 400 || (this.width >= 300 && this.width > this.height)) {
			this.mode = this.width >= 560 ? Mode.WIDE : Mode.MEDIUM;
			this.sw = this.mode == Mode.WIDE ? 236 : this.width >= 400 ? 200 : 192;
			this.railW = this.mode == Mode.WIDE ? 44 : 22;
			this.sx = this.width - m - this.sw;
			this.sy = m;
			this.sh = bottom - m - this.sy;
			this.vx = m;
			this.vy = m;
			this.vw = this.sx - m - this.vx;
			this.vh = this.sh;
			this.railX = this.sx + 4;
			this.railY = this.sy + 6;
			this.railH = this.sh - 12;
			this.cx = this.sx + this.railW + 12;
			this.cw = this.sw - this.railW - 20;
			this.headerY = this.sy + 8;
			this.cy = this.headerY + 20;
			this.ch = this.sy + this.sh - 6 - this.cy;
			int item = this.mode == Mode.WIDE ? 34 : 24;
			for (Tab t : Tab.values()) {
				this.tabRects.put(t, new int[]{this.railX, this.railY + t.ordinal() * (item + 3), this.railW, item});
			}
		} else {
			this.mode = Mode.NARROW;
			int sheetH = Math.round((bottom - m) * sheetFraction);
			this.sx = m;
			this.sw = this.width - 2 * m;
			this.sy = bottom - sheetH;
			this.sh = sheetH;
			this.vx = m;
			this.vy = m;
			this.vw = this.sw;
			this.vh = this.sy - 4 - this.vy;
			this.railX = this.sx + 6;
			this.railY = this.sy + 8;
			this.railW = this.sw - 12;
			this.railH = 18;
			this.cx = this.sx + 8;
			this.cw = this.sw - 16;
			this.headerY = this.railY + this.railH + 5;
			this.cy = this.headerY + 18;
			this.ch = this.sy + this.sh - 5 - this.cy;
			int each = (this.railW - 4 * 3) / 5;
			for (Tab t : Tab.values()) {
				this.tabRects.put(t, new int[]{this.railX + t.ordinal() * (each + 3), this.railY, each, this.railH});
			}
		}
	}

	private void placeSearchBox() {
		int w = Math.min(120, this.cw - this.font.width(Tab.LIBRARY.label()) - 10);
		this.searchBox.setX(this.cx + this.cw - w);
		this.searchBox.setY(this.headerY - 2);
		this.searchBox.setWidth(w);
		this.searchBox.visible = this.tab == Tab.LIBRARY && !this.closing;
	}

	// ------------------------------------------------------------------ toolbar

	/** A round icon button on the floating toolbar; its glyph can spin (undo/redo). */
	private final class ToolButton extends Ui.Node {
		private final String glyph;
		private final Runnable action;
		private final java.util.function.BooleanSupplier selected;
		private final Anim.@Nullable Tween spin;
		private final int spinDir;

		ToolButton(String glyph, Component tip, Runnable action, java.util.function.BooleanSupplier enabled,
				   java.util.function.BooleanSupplier selected, Anim.@Nullable Tween spin, int spinDir) {
			this.glyph = glyph;
			this.action = action;
			this.enabled = enabled;
			this.selected = selected;
			this.spin = spin;
			this.spinDir = spinDir;
			this.tooltip = () -> tip;
		}

		@Override
		boolean clickable() {
			return true;
		}

		@Override
		void draw(Ui.Ctx c, int ax, int ay, boolean hot) {
			boolean sel = this.selected.getAsBoolean();
			if (sel) {
				ModernTheme.roundRect(c.g, ax, ay, ax + this.w, ay + this.h, 5, c.c(0xFF34407A));
				ModernTheme.roundOutline(c.g, ax, ay, ax + this.w, ay + this.h, 5, c.c(ModernTheme.alpha(ModernTheme.ACCENT, 0.8F)));
			} else if (this.hover > 0.01F) {
				ModernTheme.roundRect(c.g, ax, ay, ax + this.w, ay + this.h, 5, c.c(ModernTheme.alpha(0x22FFFFFF, this.hover)));
			}
			int color = !this.on() ? ModernTheme.TEXT_DIM : sel ? 0xFFFFFFFF : ModernTheme.mix(ModernTheme.TEXT_MUTED, 0xFFFFFFFF, this.hover);
			float angle = this.spin != null && this.spin.running() ? this.spinDir * 360.0F * Anim.easeOutBack(this.spin.t()) : 0.0F;
			int gw = c.font.width(this.glyph);
			c.g.pose().pushMatrix();
			c.g.pose().translate(ax + this.w / 2.0F, ay + this.h / 2.0F);
			if (angle != 0.0F) {
				c.g.pose().rotate(angle * Mth.DEG_TO_RAD);
			}
			c.g.text(c.font, this.glyph, -gw / 2, -4, c.c(color), false);
			c.g.pose().popMatrix();
		}

		@Override
		boolean mouseClicked(double lx, double ly, int button, boolean doubleClick) {
			if (button != InputConstants.MOUSE_BUTTON_LEFT) {
				return false;
			}
			EditorSession.playClick();
			this.action.run();
			return true;
		}
	}

	private void buildChrome() {
		this.chrome.clear();
		List<ToolButton> buttons = new ArrayList<>();
		buttons.add(new ToolButton("↶", tip("undo"), () -> {
			this.undoSpin.restart();
			this.controller.undo();
		}, this.session::canUndo, () -> false, this.undoSpin, -1));
		buttons.add(new ToolButton("↷", tip("redo"), () -> {
			this.redoSpin.restart();
			this.controller.redo();
		}, this.session::canRedo, () -> false, this.redoSpin, 1));
		buttons.add(new ToolButton("↔", Component.translatable("gui.aeternum-armoreditor.symmetry.tooltip"),
				this.controller::toggleSymmetry, () -> true, () -> this.config.symmetry, null, 0));
		buttons.add(new ToolButton("◉", Component.translatable("gui.aeternum-armoreditor.modern.walk",
				EditorKeys.HIDE.getTranslatedKeyMessage()), this::enterWalkMode, () -> true, () -> false, null, 0));
		buttons.add(new ToolButton("◧", Component.translatable("gui.aeternum-armoreditor.style.switch_to_classic"),
				this::switchStyle, () -> true, () -> false, null, 0));
		buttons.add(new ToolButton("⚙", Component.translatable("gui.aeternum-armoreditor.settings.title"),
				() -> this.openChild(new ClientSettingsScreen(this)), () -> true, () -> false, null, 0));
		buttons.add(new ToolButton("?", Component.translatable("gui.aeternum-armoreditor.guide.button"),
				this::openGuide, () -> true, () -> false, null, 0));
		buttons.add(new ToolButton("✕", Component.translatable("gui.done"), this::onClose, () -> true, () -> false, null, 0));
		int size = this.vw < 190 ? 16 : 18;
		// Wrap onto more rows when one row would be wider than the viewport (small windows), never clip.
		int fit = Math.max(1, (this.vw - 12 + 2) / (size + 2));
		int rows = (buttons.size() + fit - 1) / fit;
		int cols = (buttons.size() + rows - 1) / rows;
		int total = cols * size + (cols - 1) * 2 + 8;
		int left = this.vx + (this.vw - total) / 2 + 4;
		for (int i = 0; i < buttons.size(); i++) {
			ToolButton b = buttons.get(i);
			b.x = left + (i % cols) * (size + 2);
			b.y = this.vy + 6 + (i / cols) * (size + 2);
			b.w = size;
			b.h = size;
			this.chrome.add(b);
		}
	}

	private static Component tip(String key) {
		return Component.translatable("gui.aeternum-armoreditor." + key + ".tooltip");
	}

	// ------------------------------------------------------------------ sections

	private void buildSections() {
		this.sections.clear();
		long now = Anim.millis();
		for (Tab t : Tab.values()) {
			Ui.Section s = new Ui.Section(this.cw);
			switch (t) {
				case POSE -> this.buildPose(s);
				case STAND -> this.buildStand(s);
				case MOVE -> this.buildMove(s);
				case ITEMS -> this.buildItems(s);
				case LIBRARY -> this.buildLibrary(s);
			}
			s.shownAt = now;
			this.sections.put(t, s);
		}
	}

	private Component disabledByServer() {
		return Component.translatable("gui.aeternum-armoreditor.disabled_by_server");
	}

	private void buildPose(Ui.Section s) {
		s.heading(Component.translatable("gui.aeternum-armoreditor.modern.body_part"));
		s.add(new Ui.PartChips(this.controller::part, this.controller::selectPart), Ui.PartChips.height());
		s.heading(Component.translatable("gui.aeternum-armoreditor.modern.rotation"));
		String[] axes = {"x", "y", "z"};
		for (int axis = 0; axis < 3; axis++) {
			final int a = axis;
			int bw = 15;
			Ui.Slider slider = new Ui.Slider(Component.translatable("gui.aeternum-armoreditor.axis." + axes[axis]), -180, 180,
					() -> this.controller.angle(a), v -> this.controller.setAngle(a, (float) v), this.session::beginEdit,
					sl -> this.startTyping(sl, a));
			slider.tooltip = () -> Component.translatable("gui.aeternum-armoreditor.modern.slider.tooltip");
			s.place(slider, 0, 0, this.cw - 2 * bw - 8, 24);
			Ui.Button minus = new Ui.Button(Component.literal("−"), () -> this.controller.nudgeAngle(a, -1))
					.tip(Component.translatable("gui.aeternum-armoreditor.nudge.tooltip"));
			Ui.Button plus = new Ui.Button(Component.literal("+"), () -> this.controller.nudgeAngle(a, 1))
					.tip(Component.translatable("gui.aeternum-armoreditor.nudge.tooltip"));
			s.place(minus, this.cw - 2 * bw - 3, 11, bw, 13);
			s.place(plus, this.cw - bw, 11, bw, 13);
			s.advance(24);
		}
		// Slider fills take the selected part's colour.
		for (Ui.Node node : s.nodes) {
			if (node instanceof Ui.Slider slider) {
				slider.color = 0;
			}
		}
		s.heading(Component.translatable("gui.aeternum-armoreditor.modern.tools"));
		s.row(17,
				new Ui.Button(Component.translatable("gui.aeternum-armoreditor.reset_part"), this.controller::resetPart)
						.tip(Component.translatable("gui.aeternum-armoreditor.reset_part.tooltip")),
				new Ui.Button(Component.translatable("gui.aeternum-armoreditor.mirror"), this.controller::mirrorPart)
						.tip(Component.translatable("gui.aeternum-armoreditor.mirror.tooltip"))
						.when(this.controller::canMirror, () -> Component.translatable("gui.aeternum-armoreditor.modern.mirror.disabled")));
		s.add(new Ui.Switch(Component.translatable("gui.aeternum-armoreditor.modern.symmetry"), () -> this.config.symmetry,
				v -> this.controller.toggleSymmetry())
				.tip(() -> Component.translatable("gui.aeternum-armoreditor.symmetry.tooltip")), 16);
		s.row(17,
				new Ui.Button(Component.translatable("gui.aeternum-armoreditor.copy"), this.controller::copy)
						.tip(Component.translatable("gui.aeternum-armoreditor.copy.tooltip")),
				new Ui.Button(Component.translatable("gui.aeternum-armoreditor.paste"), this.controller::paste)
						.tip(Component.translatable("gui.aeternum-armoreditor.paste.tooltip"))
						.when(this.controller::canPaste, () -> Component.translatable("gui.aeternum-armoreditor.modern.paste.empty")),
				new Ui.Button(Component.translatable("gui.aeternum-armoreditor.randomize"), this.controller::randomize)
						.tip(Component.translatable("gui.aeternum-armoreditor.randomize.tooltip")));
		s.heading(Component.translatable("gui.aeternum-armoreditor.library"));
		s.row(18,
				new Ui.Button(Component.translatable("gui.aeternum-armoreditor.modern.save_pose"),
						() -> this.openChild(SavePresetScreen.save(this, this.session))).style(Ui.Style.PRIMARY)
						.tip(Component.translatable("gui.aeternum-armoreditor.save.tooltip")),
				new Ui.Button(Component.translatable("gui.aeternum-armoreditor.modern.browse"), () -> this.setTab(Tab.LIBRARY))
						.tip(Component.translatable("gui.aeternum-armoreditor.library.tooltip")));
	}

	private void buildStand(Ui.Section s) {
		s.heading(Component.translatable("gui.aeternum-armoreditor.modern.appearance"));
		this.toggle(s, "show_arms", () -> this.state.showArms, v -> this.state.showArms = v, () -> true, null);
		this.toggle(s, "small", () -> this.state.small, v -> this.state.small = v, () -> true, null);
		this.toggle(s, "base_plate", () -> this.state.basePlate, v -> this.state.basePlate = v, () -> true, null);
		this.toggle(s, "invisible", () -> this.state.invisible, v -> this.state.invisible = v,
				this.session::allowsInvisible, this::disabledByServer);
		this.toggle(s, "name_tag", () -> this.state.nameVisible && this.session.stand.hasCustomName(), v -> this.state.nameVisible = v,
				this.session.stand::hasCustomName, () -> Component.translatable("gui.aeternum-armoreditor.name_tag.unnamed"));
		s.heading(Component.translatable("gui.aeternum-armoreditor.modern.physics"));
		this.toggle(s, "gravity", () -> !this.state.noGravity, v -> this.state.noGravity = !v,
				this.session::allowsGravity, this::disabledByServer)
				.tip(() -> Component.translatable("gui.aeternum-armoreditor.gravity.tooltip"));
		this.toggle(s, "protected", () -> this.state.invulnerable, v -> this.state.invulnerable = v,
				this.session::allowsInvulnerable, this::disabledByServer)
				.tip(() -> protectedTooltip(this.session));
		s.heading(Component.translatable("gui.aeternum-armoreditor.modern.facing"));
		Ui.Slider yaw = new Ui.Slider(Component.translatable("gui.aeternum-armoreditor.rotation"), 0, 359,
				() -> this.state.yaw, v -> this.controller.setYaw((float) v), this.session::beginEdit, sl -> this.startTyping(sl, -1));
		yaw.tooltip = () -> Component.translatable("gui.aeternum-armoreditor.modern.slider.tooltip");
		s.add(yaw, 24);
		int compass = 58;
		s.place(new Ui.Custom(this::drawCompass, this::clickCompass), 0, 0, compass, compass)
				.tooltip = () -> Component.translatable("gui.aeternum-armoreditor.modern.compass.tooltip");
		int bx = compass + 8;
		s.place(new Ui.Button(Component.translatable("gui.aeternum-armoreditor.face_me"), this.controller::faceMe)
				.tip(Component.translatable("gui.aeternum-armoreditor.face_me.tooltip")), bx, 6, this.cw - bx, 18);
		s.place(new Ui.Button(Component.literal("⟲ 45°"), () -> this.controller.edit(() -> this.state.yaw = Mth.wrapDegrees(this.state.yaw - 45))),
				bx, 30, (this.cw - bx - 4) / 2, 18);
		s.place(new Ui.Button(Component.literal("45° ⟳"), () -> this.controller.edit(() -> this.state.yaw = Mth.wrapDegrees(this.state.yaw + 45))),
				bx + (this.cw - bx - 4) / 2 + 4, 30, this.cw - bx - (this.cw - bx - 4) / 2 - 4, 18);
		s.advance(compass);
	}

	static Component protectedTooltip(EditorSession session) {
		Component base = Component.translatable("gui.aeternum-armoreditor.protected.tooltip");
		if (session.protectedBy.isEmpty() || !session.original.invulnerable) {
			return base;
		}
		var player = net.minecraft.client.Minecraft.getInstance().player;
		boolean mine = player != null && player.getName().getString().equals(session.protectedBy);
		return base.copy().append("\n\n").append((mine
				? Component.translatable("gui.aeternum-armoreditor.protected.by_you")
				: Component.translatable("gui.aeternum-armoreditor.protected.by", session.protectedBy)).withStyle(ChatFormatting.GOLD));
	}

	private Ui.Switch toggle(Ui.Section s, String key, java.util.function.BooleanSupplier getter, java.util.function.Consumer<Boolean> setter,
							 java.util.function.BooleanSupplier enabled, java.util.function.@Nullable Supplier<Component> reason) {
		Ui.Switch sw = new Ui.Switch(Component.translatable("gui.aeternum-armoreditor." + key), getter,
				v -> this.controller.edit(() -> setter.accept(v)));
		sw.when(enabled, reason);
		return s.add(sw, 16);
	}

	private void drawCompass(Ui.Ctx c, int ax, int ay, int w, int h, boolean hot, float hover) {
		float r = w / 2.0F - 2;
		float mx = ax + w / 2.0F;
		float my = ay + h / 2.0F;
		ModernTheme.circle(c.g, mx, my, r + 1, c.c(ModernTheme.mix(ModernTheme.BORDER_STRONG, ModernTheme.ACCENT, hover * 0.6F)));
		ModernTheme.circle(c.g, mx, my, r, c.c(ModernTheme.WELL));
		for (int i = 0; i < 8; i++) {
			double a = Math.toRadians(i * 45);
			int px = Math.round(mx + (float) Math.sin(a) * (r - 4));
			int py = Math.round(my - (float) Math.cos(a) * (r - 4));
			c.g.fill(px - (i % 2 == 0 ? 1 : 0), py - (i % 2 == 0 ? 1 : 0), px + 1, py + 1, c.c(ModernTheme.TEXT_DIM));
		}
		String[] letters = {"N", "E", "S", "W"};
		for (int i = 0; i < 4; i++) {
			double a = Math.toRadians(i * 90);
			int px = Math.round(mx + (float) Math.sin(a) * (r - 11));
			int py = Math.round(my - (float) Math.cos(a) * (r - 11));
			c.g.text(c.font, letters[i], px - c.font.width(letters[i]) / 2, py - 4, c.c(i == 0 ? ModernTheme.DANGER : ModernTheme.TEXT_MUTED), false);
		}
		// Needle: where the stand faces (yaw 0 = south = down).
		double yaw = Math.toRadians(this.state.yaw);
		float dx = (float) -Math.sin(yaw);
		float dy = (float) Math.cos(yaw);
		for (int i = 0; i <= 10; i++) {
			float t = i / 10.0F;
			ModernTheme.circle(c.g, mx + dx * (r - 6) * t, my + dy * (r - 6) * t, i == 10 ? 2.5F : 1.0F, c.c(ModernTheme.ACCENT));
		}
		ModernTheme.circle(c.g, mx, my, 2, c.c(0xFFFFFFFF));
	}

	private boolean clickCompass(double lx, double ly, int button, boolean doubleClick) {
		double dx = lx - 29;
		double dy = ly - 29;
		if (dx * dx + dy * dy < 9) {
			return true;
		}
		float yaw = (float) Math.toDegrees(Math.atan2(-dx, dy));
		float snapped = this.minecraft.hasShiftDown() ? Math.round(yaw) : Math.round(yaw / 45.0F) * 45.0F;
		this.controller.edit(() -> this.state.yaw = Mth.wrapDegrees(snapped));
		EditorSession.playClick();
		return true;
	}

	private void buildMove(Ui.Section s) {
		s.heading(Component.translatable("gui.aeternum-armoreditor.modern.position"));
		Component help = Component.translatable("gui.aeternum-armoreditor.modern.move.help");
		s.add(Ui.Label.muted(() -> help), Ui.wrappedHeight(this.font, help, this.cw));
		int cell = Math.min(26, (this.cw - 8) / 5);
		int cellH = 20;
		String[] glyphs = {"←", "→", "↑", "↓", null, null, "⌂"};
		String[] keys = {"left", "right", "away", "toward", "up", "down", "home"};
		int[][] cells = {{0, 1}, {2, 1}, {1, 0}, {1, 2}, null, null, {1, 1}};
		java.util.function.BooleanSupplier nudge = this.session::allowsNudge;
		for (int i = 0; i < glyphs.length; i++) {
			if (glyphs[i] == null) {
				continue;
			}
			final int dir = i;
			Ui.Button b = new Ui.Button(Component.literal(glyphs[i]), () -> this.controller.nudgePosition(dir))
					.tip(Component.translatable("gui.aeternum-armoreditor.move." + keys[i]))
					.when(nudge, this::disabledByServer);
			this.moveButtons[dir] = b;
			s.place(b, cells[i][0] * (cell + 3), cells[i][1] * (cellH + 3), cell, cellH);
		}
		int ux = 3 * (cell + 3) + 6;
		int uw = this.cw - ux;
		java.util.function.BooleanSupplier vertical = () -> this.session.allowsNudge() && this.controller.canMoveVertically();
		java.util.function.Supplier<Component> verticalReason = () -> this.session.allowsNudge()
				? Component.translatable("gui.aeternum-armoreditor.move.needs_no_gravity") : this.disabledByServer();
		this.moveButtons[4] = new Ui.Button(Component.translatable("gui.aeternum-armoreditor.modern.up"), () -> this.controller.nudgePosition(4))
				.tip(Component.translatable("gui.aeternum-armoreditor.move.up")).when(vertical, verticalReason);
		s.place(this.moveButtons[4], ux, 0, uw, cellH);
		this.moveButtons[5] = new Ui.Button(Component.translatable("gui.aeternum-armoreditor.modern.down"), () -> this.controller.nudgePosition(5))
				.tip(Component.translatable("gui.aeternum-armoreditor.move.down")).when(vertical, verticalReason);
		s.place(this.moveButtons[5], ux, 2 * (cellH + 3), uw, cellH);
		s.place(Ui.Label.muted(() -> Component.translatable("gui.aeternum-armoreditor.modern.up_down_hint")), ux, cellH + 7, uw, 10);
		s.advance(3 * cellH + 6);
		s.heading(Component.translatable("gui.aeternum-armoreditor.modern.offset"));
		s.add(new Ui.Custom(this::drawReadout, null), 3 * 13);
	}

	/** The move buttons by direction (see EditorController#nudgePosition), to flash the one that hit the limit. */
	private final Ui.Button[] moveButtons = new Ui.Button[7];
	private final float[] shownOffset = new float[3];

	private void drawReadout(Ui.Ctx c, int ax, int ay, int w, int h, boolean hot, float hover) {
		float[] values = {this.state.offsetX, this.state.offsetY, this.state.offsetZ};
		String[] names = {"X", "Y", "Z"};
		int[] colors = {0xFFF87171, 0xFF4ADE80, 0xFF60A5FA};
		float range = Math.max(0.01F, this.session.nudgeRange);
		for (int i = 0; i < 3; i++) {
			this.shownOffset[i] = Anim.approach(this.shownOffset[i], values[i], 14.0F);
			int y = ay + i * 13;
			c.g.text(c.font, names[i], ax, y + 2, c.c(colors[i]), false);
			int bx0 = ax + 12;
			int bx1 = ax + w - 46;
			int mid = (bx0 + bx1) / 2;
			ModernTheme.roundRect(c.g, bx0, y + 4, bx1, y + 7, 1, c.c(0x1FFFFFFF));
			c.g.fill(mid, y + 2, mid + 1, y + 9, c.c(ModernTheme.BORDER_STRONG));
			int pos = mid + Math.round(Mth.clamp(this.shownOffset[i] / range, -1.0F, 1.0F) * (bx1 - bx0) / 2.0F);
			c.g.fill(Math.min(mid, pos), y + 4, Math.max(mid, pos) + 1, y + 7, c.c(colors[i]));
			ModernTheme.circle(c.g, pos + 0.5F, y + 5.5F, 2.5F, c.c(0xFFFFFFFF));
			String text = EditorController.formatOffset(values[i]);
			c.g.text(c.font, text, ax + w - c.font.width(text), y + 2, c.c(ModernTheme.TEXT), false);
		}
	}

	private void buildItems(Ui.Section s) {
		s.heading(Component.translatable("gui.aeternum-armoreditor.equipment"));
		java.util.function.BooleanSupplier equipment = this.session::allowsEquipment;
		Ui.Custom slots = new Ui.Custom(this::drawStandSlots, (lx, ly, b, d) -> {
			this.openEquipment();
			return true;
		});
		slots.enabled = equipment;
		slots.disabledReason = this::disabledByServer;
		s.add(slots, 24);
		s.row(18,
				new Ui.Button(Component.translatable("gui.aeternum-armoreditor.modern.open_equipment"), this::openEquipment)
						.style(Ui.Style.PRIMARY).tip(Component.translatable("gui.aeternum-armoreditor.equipment.open.tooltip"))
						.when(equipment, this::disabledByServer),
				new Ui.Button(Component.translatable("gui.aeternum-armoreditor.swap_hands"), () -> this.session.sendAction(StandActionPayload.Action.SWAP_HANDS))
						.tip(Component.translatable("gui.aeternum-armoreditor.swap_hands.tooltip"))
						.when(equipment, this::disabledByServer));
		this.toggle(s, "show_arms", () -> this.state.showArms, v -> this.state.showArms = v, () -> true, null);
		this.toggle(s, "lock_items", () -> this.state.itemsLocked, v -> this.state.itemsLocked = v,
				this.session::allowsItemLock, this::disabledByServer)
				.tip(() -> Component.translatable("gui.aeternum-armoreditor.lock_items.tooltip"));
		Component help = Component.translatable("gui.aeternum-armoreditor.modern.items.help");
		s.add(Ui.Label.muted(() -> help), Ui.wrappedHeight(this.font, help, this.cw));
	}

	private void drawStandSlots(Ui.Ctx c, int ax, int ay, int w, int h, boolean hot, float hover) {
		int size = 22;
		int gap = Math.max(2, (w - 6 * size) / 5);
		int hoveredSlot = -1;
		for (int i = 0; i < 6; i++) {
			int x = ax + i * (size + gap);
			boolean slotHot = hot && c.mx >= x && c.mx < x + size;
			if (slotHot) {
				hoveredSlot = i;
			}
			ModernTheme.roundRect(c.g, x, ay, x + size, ay + size, 4, c.c(slotHot ? ModernTheme.SURFACE_HOT : 0xFF0F131A));
			ModernTheme.roundOutline(c.g, x, ay, x + size, ay + size, 4, c.c(slotHot ? ModernTheme.alpha(ModernTheme.ACCENT, 0.8F) : 0x26FFFFFF));
			ItemStack stack = this.session.stand.getItemBySlot(StandEquipmentMenu.SLOTS[i]);
			if (!stack.isEmpty() && c.alpha > 0.5F) {
				c.g.item(stack, x + 3, ay + 3);
			} else if (stack.isEmpty()) {
				c.g.fill(x + 10, ay + 10, x + 12, ay + 12, c.c(0x30FFFFFF));
			}
			if (this.state.itemsLocked) {
				c.g.fill(x + size - 8, ay + 1, x + size - 1, ay + 9, c.c(0xD0000000));
				ModernTheme.padlockSmall(c.g, x + size - 7, ay + 1, c.c(ModernTheme.WARNING));
			}
		}
		if (hoveredSlot >= 0) {
			ItemStack stack = this.session.stand.getItemBySlot(StandEquipmentMenu.SLOTS[hoveredSlot]);
			List<Component> lines = new ArrayList<>();
			lines.add(stack.isEmpty() ? EquipmentRow.slotName(hoveredSlot) : stack.getHoverName());
			if (this.state.itemsLocked) {
				lines.add(Component.translatable("gui.aeternum-armoreditor.lock_items.marker").withStyle(ChatFormatting.GOLD));
			}
			lines.add(Component.translatable("gui.aeternum-armoreditor.slot.hint").withStyle(ChatFormatting.GRAY));
			UiDraw.tooltip(c.g, c.font, lines, c.mx, c.my);
		}
	}

	// ------------------------------------------------------------------ library section

	private void buildLibrary(Ui.Section s) {
		s.add(new Ui.Custom(this::drawCategories, this::clickCategory), this.categoryHeight());
		Component label = Component.translatable("gui.aeternum-armoreditor.modern.preview_items");
		// The label shares the row with the slots when there is room, otherwise it sits above them.
		boolean sameRow = this.cw >= PREVIEW_W + 4 + this.font.width(label) + 4;
		Ui.Custom slots = new Ui.Custom(this::drawPreviewSlots, this::clickPreviewSlots);
		// Keep the order: the slots node must be added before the label node, because Ui.Section.nodeAt picks the first match.
		if (this.height < 280 && !sameRow) {
			// Short window: drop the label so a full row of cards fits under the controls.
			s.place(slots, 0, 0, PREVIEW_W, 18);
			s.advance(18);
		} else if (sameRow) {
			s.place(slots, this.cw - PREVIEW_W, 0, PREVIEW_W, 18);
			s.place(Ui.Label.muted(() -> label), 0, 5, this.cw - PREVIEW_W - 4, 10);
			s.advance(18);
		} else {
			s.place(Ui.Label.muted(() -> label), 0, 0, this.cw, 10);
			s.place(slots, 0, 12, PREVIEW_W, 18);
			s.advance(30);
		}
		s.row(17,
				new Ui.Button(Component.translatable("gui.aeternum-armoreditor.modern.save_pose"),
						() -> this.openChild(SavePresetScreen.save(this, this.session))).style(Ui.Style.PRIMARY)
						.tip(Component.translatable("gui.aeternum-armoreditor.save.tooltip")),
				new Ui.Button(Component.translatable("gui.aeternum-armoreditor.modern.full_library"),
						() -> this.openChild(new PoseLibraryScreen(this, this.session)))
						.tip(Component.translatable("gui.aeternum-armoreditor.modern.full_library.tooltip")));
		this.gridColumns = Math.max(1, (this.cw + CARD_GAP) / (PresetCard.WIDTH + CARD_GAP));
		this.grid = s.add(new Ui.Custom(this::drawGrid, this::clickGrid), 10);
	}

	private List<int[]> categoryChips() {
		List<int[]> chips = new ArrayList<>();
		int x = 0;
		int y = 0;
		for (LibraryModel.Tab t : LibraryModel.visibleTabs()) {
			int w = this.font.width(t.label()) + 12;
			if (x > 0 && x + w > this.cw) {
				x = 0;
				y += 16;
			}
			chips.add(new int[]{t.ordinal(), x, y, w});
			x += w + 3;
		}
		return chips;
	}

	private int categoryHeight() {
		int max = 0;
		for (int[] chip : this.categoryChips()) {
			max = Math.max(max, chip[2]);
		}
		return max + 13;
	}

	private void drawCategories(Ui.Ctx c, int ax, int ay, int w, int h, boolean hot, float hover) {
		for (int[] chip : this.categoryChips()) {
			LibraryModel.Tab t = LibraryModel.Tab.values()[chip[0]];
			int x0 = ax + chip[1];
			int y0 = ay + chip[2];
			boolean sel = t == this.libTab;
			boolean chipHot = hot && c.mx >= x0 && c.mx < x0 + chip[3] && c.my >= y0 && c.my < y0 + 13;
			int bg = sel ? 0xFF34407A : chipHot ? ModernTheme.SURFACE_HOT : ModernTheme.SURFACE;
			ModernTheme.roundRect(c.g, x0, y0, x0 + chip[3], y0 + 13, 6, c.c(bg));
			if (sel) {
				ModernTheme.roundOutline(c.g, x0, y0, x0 + chip[3], y0 + 13, 6, c.c(ModernTheme.alpha(ModernTheme.ACCENT, 0.8F)));
			}
			c.g.text(c.font, t.label(), x0 + 6, y0 + 3, c.c(sel ? 0xFFFFFFFF : ModernTheme.TEXT_MUTED), false);
		}
	}

	private boolean clickCategory(double lx, double ly, int button, boolean doubleClick) {
		for (int[] chip : this.categoryChips()) {
			if (lx >= chip[1] && lx < chip[1] + chip[3] && ly >= chip[2] && ly < chip[2] + 13) {
				LibraryModel.Tab t = LibraryModel.Tab.values()[chip[0]];
				if (t != this.libTab) {
					this.libTab = t;
					LibraryModel.lastTab = t;
					EditorSession.playClick();
					this.rebuildCards(true);
				}
				return true;
			}
		}
		return false;
	}

	/** Width of the six preview slots, a gap and the stand-gear button. */
	private static final int PREVIEW_W = 6 * 18 + 4 + 18;
	private static final int PREVIEW_BUTTON_X = 6 * 18 + 4;
	/** Where the preview slots were last drawn (screen coordinates), to anchor the item picker. */
	private double lastMouseX;
	private double lastMouseY;
	private int previewX;
	private int previewY;

	/** The one place that says where a preview cell is: slots 0-5, then the stand-gear button as cell 6. */
	private static int previewCellX(int cell) {
		return cell == 6 ? PREVIEW_BUTTON_X : cell * 18;
	}

	/** Which preview cell a point (relative to the slots) is over, or -1. Used for drawing, hover and clicks. */
	private static int previewCellAt(double lx, double ly) {
		if (ly < 0 || ly >= 18) {
			return -1;
		}
		for (int cell = 0; cell < 7; cell++) {
			if (lx >= previewCellX(cell) && lx < previewCellX(cell) + 18) {
				return cell;
			}
		}
		return -1;
	}

	private void drawPreviewSlots(Ui.Ctx c, int ax, int ay, int w, int h, boolean hot, float hover) {
		this.previewX = ax;
		this.previewY = ay;
		int hovered = hot ? previewCellAt(c.mx - ax, c.my - ay) : -1;
		for (int i = 0; i < 6; i++) {
			int x = ax + previewCellX(i);
			boolean picking = this.picker != null && this.picker.slot == i;
			ModernTheme.roundRect(c.g, x, ay, x + 18, ay + 18, 3, c.c(i == hovered || picking ? ModernTheme.SURFACE_HOT : 0xFF1C222D));
			c.g.fill(x + 2, ay + 1, x + 16, ay + 2, c.c(0x30FFFFFF));
			ModernTheme.roundOutline(c.g, x, ay, x + 18, ay + 18, 3, c.c(picking ? ModernTheme.ACCENT : i == hovered ? ModernTheme.alpha(ModernTheme.ACCENT, 0.8F) : 0x60FFFFFF));
			ItemStack stack = LibraryModel.PREVIEW_GEAR[i];
			if (stack.isEmpty()) {
				c.g.blitSprite(RenderPipelines.GUI_TEXTURED, EquipmentRow.emptyIcon(i), x + 1, ay + 1, 16, 16, c.c(i == hovered ? 0xFFFFFFFF : 0xE0FFFFFF));
			} else {
				c.g.item(stack, x + 1, ay + 1);
			}
		}
		int bx = ax + PREVIEW_BUTTON_X;
		boolean bHot = hovered == 6;
		boolean same = LibraryModel.matchesStandGear(this.session.stand);
		ModernTheme.roundRect(c.g, bx, ay, bx + 18, ay + 18, 3, c.c(same ? 0xFF34407A : bHot ? ModernTheme.SURFACE_HOT : ModernTheme.SURFACE));
		if (same) {
			ModernTheme.roundOutline(c.g, bx, ay, bx + 18, ay + 18, 3, c.c(ModernTheme.alpha(ModernTheme.ACCENT, 0.8F)));
		}
		c.g.text(c.font, "⟲", bx + 5, ay + 5, c.c(same || bHot ? 0xFFFFFFFF : ModernTheme.TEXT_MUTED), false);
		// One tooltip only: the button's own, or the hovered slot's.
		if (bHot) {
			UiDraw.tooltip(c.g, c.font, Component.translatable("gui.aeternum-armoreditor.library.use_gear.tooltip"), c.mx, c.my);
		} else if (hovered >= 0) {
			ItemStack stack = LibraryModel.PREVIEW_GEAR[hovered];
			UiDraw.tooltip(c.g, c.font, List.of(stack.isEmpty() ? EquipmentRow.slotName(hovered) : stack.getHoverName(),
					Component.translatable("gui.aeternum-armoreditor.library.preview_slot.hint").withStyle(ChatFormatting.GRAY)), c.mx, c.my);
		}
	}

	private boolean clickPreviewSlots(double lx, double ly, int button, boolean doubleClick) {
		int cell = previewCellAt(lx, ly);
		if (cell < 0) {
			return false;
		}
		if (cell == 6) {
			if (button == InputConstants.MOUSE_BUTTON_LEFT) {
				boolean cleared = LibraryModel.useStandGear(this.session.stand);
				EditorSession.playClick();
				this.rebuildCards(false);
				this.toast(Component.translatable(cleared ? "gui.aeternum-armoreditor.modern.preview_cleared_all"
						: "gui.aeternum-armoreditor.modern.preview_using_stand"));
			}
			return true;
		}
		if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
			LibraryModel.setPreview(cell, ItemStack.EMPTY);
			EditorSession.playClick();
			this.rebuildCards(false);
			this.toast(Component.translatable("gui.aeternum-armoreditor.modern.preview_cleared_slot"));
			return true;
		}
		if (button != InputConstants.MOUSE_BUTTON_LEFT) {
			return true;
		}
		this.hoverPreview.end();
		// Anchored to the slot that was clicked, like Classic.
		int anchorX = this.previewX + previewCellX(cell) + 9;
		this.picker = new ItemPickerPopup(cell, EquipmentRow.slotName(cell), this.minecraft.player.getInventory(),
				LibraryModel.fitsPreviewSlot(this.session.stand, cell), LibraryModel.pickerFirst(this.session.stand, cell),
				anchorX, this.previewY, this.width, this.height);
		EditorSession.playClick();
		return true;
	}

	/** Rebuilds the card list. Cards that stay glide to their new spot; new ones fade in one after another. */
	private void rebuildCards(boolean stagger) {
		Map<String, CardSlot> old = new HashMap<>();
		for (CardSlot slot : this.cards) {
			old.put(slot.model.id().isEmpty() ? slot.model.title().getString() : slot.model.id(), slot);
		}
		this.cards.clear();
		this.hoverPreview.end();
		ItemStack[] gear = LibraryModel.previewGear();
		long now = Anim.millis();
		List<PresetCard.Model> models = LibraryModel.models(this.libTab, this.search);
		for (int i = 0; i < models.size(); i++) {
			PresetCard.Model model = models.get(i);
			String id = model.id().isEmpty() ? model.title().getString() : model.id();
			CardSlot slot = stagger ? null : old.get(id);
			int[] target = this.cardTarget(i);
			if (slot == null) {
				slot = new CardSlot();
				slot.x.snap(target[0]);
				slot.y.snap(target[1]);
				slot.appearAt = now + (stagger ? (i / Math.max(1, this.gridColumns)) * 40L + (i % Math.max(1, this.gridColumns)) * 20L : 0L);
			}
			slot.model = model;
			slot.card = new PresetCard(0, 0, model, gear, card -> {
			}, null);
			slot.x.target = target[0];
			slot.y.target = target[1];
			this.cards.add(slot);
		}
		if (this.grid != null) {
			int rows = (this.cards.size() + this.gridColumns - 1) / this.gridColumns;
			this.grid.h = Math.max(30, rows * (PresetCard.HEIGHT + CARD_GAP));
			Ui.Section s = this.sections.get(Tab.LIBRARY);
			if (s != null) {
				s.contentHeight = this.grid.y + this.grid.h + 4;
			}
		}
	}

	private int[] cardTarget(int index) {
		int cols = Math.max(1, this.gridColumns);
		int used = cols * PresetCard.WIDTH + (cols - 1) * CARD_GAP;
		int offset = Math.max(0, (this.cw - used) / 2);
		return new int[]{offset + (index % cols) * (PresetCard.WIDTH + CARD_GAP), (index / cols) * (PresetCard.HEIGHT + CARD_GAP)};
	}

	private void drawGrid(Ui.Ctx c, int ax, int ay, int w, int h, boolean hot, float hover) {
		this.hoveredModel = null;
		if (this.cards.isEmpty()) {
			Component empty = Component.translatable(this.libTab == LibraryModel.Tab.MINE
					? "gui.aeternum-armoreditor.library.empty_mine" : "gui.aeternum-armoreditor.library.empty");
			c.g.textWithWordWrap(c.font, empty, ax, ay + 6, w, c.c(ModernTheme.TEXT_DIM), false);
			return;
		}
		long now = Anim.millis();
		boolean blocked = this.menu != null || this.picker != null;
		for (CardSlot slot : this.cards) {
			float e = Anim.enabled() ? Anim.easeOutCubic((now - slot.appearAt) / 260.0F) : 1.0F;
			if (e <= 0.0F) {
				continue;
			}
			float fx = slot.x.update();
			float fy = slot.y.update();
			int x0 = ax + Math.round(fx);
			int y0 = ay + Math.round(fy) + Math.round((1.0F - e) * 12.0F);
			if (y0 > this.cy + this.ch || y0 + PresetCard.HEIGHT < this.cy) {
				continue;
			}
			boolean cardHot = hot && !blocked && c.mx >= x0 && c.mx < x0 + PresetCard.WIDTH && c.my >= y0 && c.my < y0 + PresetCard.HEIGHT;
			slot.hover = Anim.approach(slot.hover, cardHot ? 1.0F : 0.0F, 14.0F);
			// Parallax: lean a little towards the mouse.
			int tilt = cardHot && !Anim.reduced() ? Math.round((c.mx - (x0 + PresetCard.WIDTH / 2.0F)) / (PresetCard.WIDTH / 2.0F) * 2.0F) : 0;
			if (slot.hover > 0.02F) {
				ModernTheme.shadow(c.g, x0 + tilt, y0 - 2, x0 + tilt + PresetCard.WIDTH, y0 + 68, 5, slot.hover * c.alpha);
				ModernTheme.roundOutline(c.g, x0 + tilt - 1, y0 - 3, x0 + tilt + PresetCard.WIDTH + 1, y0 + 69, 5,
						c.c(ModernTheme.alpha(ModernTheme.ACCENT, slot.hover)));
			}
			slot.card.setX(x0 + tilt);
			slot.card.setY(y0);
			int mx = cardHot ? c.mx : -10000;
			slot.card.extractRenderState(c.g, mx, cardHot ? c.my : -10000, 0.0F);
			if (cardHot) {
				this.hoveredModel = slot.model;
				if (!Anim.reduced()) {
					this.drawShine(c, x0 + tilt, y0 - 2);
				}
			}
		}
	}

	/** A soft diagonal light band sweeping across a hovered card. */
	private void drawShine(Ui.Ctx c, int x0, int y0) {
		float phase = (Anim.millis() % 1600L) / 1600.0F;
		int band = x0 - 30 + Math.round(phase * (PresetCard.WIDTH + 60));
		c.g.enableScissor(x0 + 1, y0 + 1, x0 + PresetCard.WIDTH - 1, y0 + 67);
		for (int r = 0; r < 66; r += 2) {
			int bx = band + r / 3;
			c.g.fill(bx, y0 + 1 + r, bx + 7, y0 + 3 + r, 0x12FFFFFF);
			c.g.fill(bx + 2, y0 + 1 + r, bx + 4, y0 + 3 + r, 0x10FFFFFF);
		}
		c.g.disableScissor();
	}

	private boolean clickGrid(double lx, double ly, int button, boolean doubleClick) {
		for (CardSlot slot : this.cards) {
			float x = slot.x.value;
			float y = slot.y.value;
			if (lx >= x && lx < x + PresetCard.WIDTH && ly >= y && ly < y + PresetCard.HEIGHT) {
				if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
					if (slot.model.isSaved()) {
						this.openCardMenu(slot.model);
					}
					return true;
				}
				this.hoverPreview.end();
				this.controller.applyModel(slot.model);
				this.toast(Component.translatable("gui.aeternum-armoreditor.modern.applied", slot.model.title()));
				return true;
			}
		}
		return false;
	}

	private void openCardMenu(PresetCard.Model model) {
		PlayerLibrary.Entry entry = model.entry();
		if (entry == null) {
			return;
		}
		this.hoverPreview.end();
		List<Menu.Item> items = new ArrayList<>();
		items.add(new Menu.Item(Component.translatable("gui.aeternum-armoreditor.library.menu.apply"), () -> this.controller.applyModel(model), false));
		items.add(new Menu.Item(Component.translatable("gui.aeternum-armoreditor.library.menu.rename"),
				() -> this.openChild(SavePresetScreen.rename(this, this.session, entry)), false));
		items.add(new Menu.Item(Component.translatable("gui.aeternum-armoreditor.library.menu.update"), () -> {
			PlayerLibrary.get().update(entry, this.state, this.session.stand);
			this.toast(Component.translatable("gui.aeternum-armoreditor.modern.updated", entry.name));
			this.rebuildCards(false);
		}, false));
		items.add(new Menu.Item(Component.translatable("gui.aeternum-armoreditor.library.menu.delete"), () -> this.openChild(new ConfirmScreen(
				confirmed -> {
					if (confirmed) {
						PlayerLibrary.get().remove(entry);
						this.librarySize = PlayerLibrary.get().entries().size();
						if (LibraryModel.isEmpty(this.libTab)) {
							this.libTab = LibraryModel.Tab.ALL;
						}
					}
					this.returnFromChild();
				},
				Component.translatable("gui.aeternum-armoreditor.library.delete.title"),
				Component.translatable("gui.aeternum-armoreditor.library.delete.message", entry.name))), true));
		this.menu = new Menu(items, (int) this.lastMouseX, (int) this.lastMouseY, this.width, this.height);
		EditorSession.playClick();
	}

	/** A small glass context menu that pops in at the mouse. */
	private static final class Menu {
		record Item(Component label, Runnable action, boolean danger) {
		}

		final List<Item> items;
		final int x;
		final int y;
		final int w;
		final int h;
		final Anim.Tween pop = new Anim.Tween(220L).restart();
		final float[] hover;

		Menu(List<Item> items, int mx, int my, int screenW, int screenH) {
			this.items = items;
			int width = 90;
			for (Item item : items) {
				width = Math.max(width, net.minecraft.client.Minecraft.getInstance().font.width(item.label) + 20);
			}
			this.w = width;
			this.h = items.size() * 16 + 6;
			this.x = Mth.clamp(mx, 2, screenW - this.w - 2);
			this.y = Mth.clamp(my, 2, screenH - this.h - 2);
			this.hover = new float[items.size()];
		}

		int itemAt(double mx, double my) {
			if (mx < this.x || mx >= this.x + this.w || my < this.y + 3 || my >= this.y + this.h - 3) {
				return -1;
			}
			return (int) ((my - this.y - 3) / 16);
		}

		void draw(Ui.Ctx c) {
			float e = Anim.easeOutBack(this.pop.t());
			c.g.pose().pushMatrix();
			c.g.pose().translate(this.x, this.y);
			c.g.pose().scale(0.85F + 0.15F * e, 0.85F + 0.15F * e);
			c.g.pose().translate(-this.x, -this.y);
			ModernTheme.glassPanel(c.g, this.x, this.y, this.x + this.w, this.y + this.h, 5, Mth.clamp(this.pop.t() * 2.0F, 0.0F, 1.0F));
			int hot = this.itemAt(c.mx, c.my);
			for (int i = 0; i < this.items.size(); i++) {
				this.hover[i] = Anim.approach(this.hover[i], i == hot ? 1.0F : 0.0F, 18.0F);
				int iy = this.y + 3 + i * 16;
				if (this.hover[i] > 0.01F) {
					ModernTheme.roundRect(c.g, this.x + 3, iy, this.x + this.w - 3, iy + 15, 3,
							ModernTheme.alpha(this.items.get(i).danger ? 0x50F87171 : 0x407C93FF, this.hover[i]));
				}
				c.g.text(c.font, this.items.get(i).label, this.x + 9, iy + 4,
						this.items.get(i).danger ? ModernTheme.DANGER : ModernTheme.TEXT, false);
			}
			c.g.pose().popMatrix();
		}
	}

	// ------------------------------------------------------------------ tabs

	private void setTab(Tab t) {
		if (t == this.tab) {
			return;
		}
		this.stopTyping(true);
		if (this.tab == Tab.LIBRARY) {
			this.hoverPreview.end();
		}
		this.prevTab = this.tab;
		this.tabDir = t.ordinal() > this.tab.ordinal() ? 1 : -1;
		this.tab = t;
		lastTab = t;
		this.tabTween.restart();
		this.sections.get(t).shownAt = Anim.millis();
		if (t == Tab.LIBRARY) {
			this.rebuildCards(true);
		}
		this.placeSearchBox();
		EditorSession.playClick();
	}

	private HintBar.Context hintContext() {
		if (this.inViewport(this.lastMouseX, this.lastMouseY)) {
			return HintBar.Context.EDITOR_PREVIEW;
		}
		return switch (this.tab) {
			case POSE -> HintBar.Context.EDITOR_POSE;
			case LIBRARY -> HintBar.Context.LIBRARY;
			default -> HintBar.Context.EDITOR_STAND;
		};
	}

	// ------------------------------------------------------------------ actions

	/** Toasts of the same kind replace each other: all position messages are one kind, otherwise the text decides. */
	private static String toastKind(Component message) {
		if (message.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
				&& t.getKey().startsWith("gui.aeternum-armoreditor.move.")) {
			return "move";
		}
		return message.getString();
	}

	private void toast(Component message) {
		long now = Anim.millis();
		String kind = toastKind(message);
		for (int i = 0; i < this.toasts.size(); i++) {
			if (toastKind(this.toasts.get(i).text()).equals(kind)) {
				Toast old = this.toasts.remove(i);
				this.toasts.add(new Toast(message, now, old.slot()));
				return;
			}
		}
		Anim.Spring slot = Anim.Spring.ui(-1.0F);
		this.toasts.add(new Toast(message, now, slot));
		while (this.toasts.size() > 3) {
			this.toasts.removeFirst();
		}
		if (message.getString().equals(Component.translatable("gui.aeternum-armoreditor.copied").getString())) {
			this.copyFlash.restart();
		}
	}

	private void openChild(Screen screen) {
		this.stopTyping(true);
		this.hoverPreview.end();
		this.switchingToChild = true;
		this.minecraft.gui.setScreen(screen);
	}

	@Override
	public void returnFromChild() {
		this.switchingToChild = false;
		this.minecraft.gui.setScreen(this);
	}

	@Override
	public void replayTour() {
		this.tourStep = 0;
		this.spotPlaced = false;
		this.returnFromChild();
	}

	@Override
	public void openLibrary() {
		this.setTab(this.tab == Tab.LIBRARY ? (this.prevTab != null && this.prevTab != Tab.LIBRARY ? this.prevTab : Tab.POSE) : Tab.LIBRARY);
	}

	@Override
	public void openGuide() {
		this.openChild(new GuideScreen(this, this.session));
	}

	@Override
	public void enterWalkMode() {
		this.stopTyping(true);
		this.hoverPreview.end();
		this.drag = Drag.NONE;
		this.switchingToChild = true;
		this.replayOpen = true;
		this.controller.enterWalkMode(this);
	}

	private void openEquipment() {
		this.stopTyping(true);
		this.hoverPreview.end();
		this.replayOpen = true;
		this.controller.openEquipment(this);
	}

	private void switchStyle() {
		this.stopTyping(true);
		this.hoverPreview.end();
		this.switchingToChild = true;
		this.minecraft.gui.setScreen(EditorScreens.switchStyle(this.session));
	}

	// ------------------------------------------------------------------ typing exact angles

	private void startTyping(Ui.Slider slider, int axis) {
		this.stopTyping(false);
		Ui.Section s = this.sections.get(this.tab);
		int ax = this.cx + slider.x;
		int ay = this.cy + slider.y - Math.round(s.scroll);
		int[] pill = slider.pill();
		EditBox box = new EditBox(this.font, ax + pill[0] - 14, ay - 1, pill[2] + 14, 14, Component.translatable("gui.aeternum-armoreditor.type_angle"));
		box.setMaxLength(8);
		box.setValue(String.valueOf(Math.round(slider.value())));
		box.setHint(Component.translatable("gui.aeternum-armoreditor.type_angle.hint", slider.label()).withStyle(ChatFormatting.DARK_GRAY));
		this.typingAxis = axis;
		this.typingMin = slider.min;
		this.typingMax = slider.max;
		this.angleBox = this.addRenderableWidget(box);
		this.setFocused(box);
	}

	private void stopTyping(boolean commit) {
		if (this.angleBox == null) {
			return;
		}
		EditBox box = this.angleBox;
		this.angleBox = null;
		this.removeWidget(box);
		if (commit) {
			try {
				float value = Float.parseFloat(box.getValue().replace("°", "").replace(',', '.').trim());
				if (Float.isFinite(value)) {
					this.controller.commitTyped(this.typingAxis, Mth.clamp(value, this.typingMin, this.typingMax), true);
				}
			} catch (NumberFormatException ignored) {
			}
		}
		this.setFocused(null);
	}

	// ------------------------------------------------------------------ lifecycle

	@Override
	public void tick() {
		if (!this.session.tick()) {
			this.closeNow();
			return;
		}
		this.hints.setContext(this.hintContext());
		if (this.tab == Tab.LIBRARY && !this.closing && this.menu == null && this.picker == null) {
			this.hoverPreview.tick(this.hoveredModel);
		} else {
			this.hoverPreview.end();
		}
		// Orbit inertia is per tick for stable feel.
		if (this.drag != Drag.ORBIT && Math.abs(this.orbitVelocity) > 0.05F) {
			this.config.previewYaw = Mth.wrapDegrees(this.config.previewYaw + this.orbitVelocity);
			this.orbitVelocity *= 0.82F;
		}
	}

	@Override
	public void onClose() {
		if (this.closing) {
			return;
		}
		this.stopTyping(true);
		this.hoverPreview.end();
		if (Anim.enabled()) {
			this.closing = true;
			this.closeTween.restart();
			this.placeSearchBox();
		} else {
			this.closeNow();
		}
	}

	private void closeNow() {
		this.minecraft.gui.setScreen(null);
	}

	@Override
	public void removed() {
		this.hoverPreview.end();
		if (!this.switchingToChild && this.session.equipmentPending <= 0 && !this.session.isWalking()) {
			this.session.close();
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public boolean isInGameUi() {
		return true;
	}

	/** 0..1: how far the screen is open (eases in on open, out on close). */
	private float presence() {
		if (this.closing) {
			return 1.0F - Anim.easeInOutCubic(this.closeTween.t());
		}
		return Anim.easeOutCubic(this.openTween.t());
	}

	// ------------------------------------------------------------------ rendering

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		float p = this.presence();
		graphics.fillGradient(0, 0, this.width, this.height, ModernTheme.alpha(0x50080B12, p), ModernTheme.alpha(0x90020306, p));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		if (this.closing && !this.closeTween.running()) {
			this.closeNow();
			return;
		}
		this.lastMouseX = mouseX;
		this.lastMouseY = mouseY;
		boolean overlay = this.tourStep >= 0 || this.menu != null || this.picker != null;
		int mx = overlay ? -10000 : mouseX;
		int my = overlay ? -10000 : mouseY;
		Ui.Ctx c = this.ctx;
		c.g = g;
		c.font = this.font;
		c.mx = mx;
		c.my = my;
		c.alpha = 1.0F;

		this.drawViewport(c);
		this.drawSidebar(c);
		this.drawChrome(c);
		this.drawStatus(c, mx, my);
		super.extractRenderState(g, mouseX, mouseY, a);

		g.nextStratum();
		c.mx = mouseX;
		c.my = mouseY;
		this.drawToasts(c);
		this.drawFly(c);
		if (this.menu != null) {
			this.menu.draw(c);
		}
		if (this.picker != null) {
			this.picker.extract(g, this.font, mouseX, mouseY);
		}
		if (this.tourStep >= 0) {
			this.drawTour(c);
		}
	}

	// ---- viewport

	private boolean inViewport(double x, double y) {
		return x >= this.vx && x < this.vx + this.vw && y >= this.vy && y < this.vy + this.vh;
	}

	/**
	 * Where the stand and its home floor sit in the viewport, shrunk so a moved stand stays in frame.
	 * The framed area leaves out the toolbar at the top and the part/offset pills at the bottom.
	 */
	private UiDraw.Frame frame() {
		int top = this.chrome.isEmpty() ? this.vy + 1 : this.chromeBounds()[3] + 4;
		int bottom = this.vy + this.vh - 21;
		float base = Mth.clamp(Math.min(this.vh * 0.30F, (bottom - top - 8) / 2.0F), 12.0F, 120.0F);
		return UiDraw.frame(top, bottom, this.vy + Math.round(this.vh * 0.80F), base, this.state.offsetY, this.zoom.value);
	}

	private UiDraw.View view(boolean raised) {
		UiDraw.Frame frame = this.frame();
		float size = frame.size();
		int floor = raised ? frame.standY() : frame.homeY();
		float yaw = this.config.previewYaw;
		if (!Anim.reduced() && Anim.millis() - this.lastInteraction > 4000L && this.drag == Drag.NONE) {
			// Idle: sway gently so the stand feels alive.
			float t = (Anim.millis() - this.lastInteraction - 4000L) / 1000.0F;
			yaw += (float) Math.sin(t * 0.8F) * 10.0F * Math.min(1.0F, t / 2.0F);
		}
		return new UiDraw.View(this.vx + 1, this.vy + 1, this.vx + this.vw - 1, this.vy + this.vh - 1, floor, yaw, this.config.previewPitch, size);
	}

	/** The pose shown in the preview: tweening from the previous pose after big jumps. */
	private StandState displayState() {
		if (this.tweenFrom == null || !this.poseTween.running()) {
			this.tweenFrom = null;
			return this.state;
		}
		float t = Anim.easeOutCubic(this.poseTween.t());
		StandState shown = this.state.copy();
		for (int i = 0; i < StandState.PART_COUNT; i++) {
			for (int k = 0; k < 3; k++) {
				float from = this.tweenFrom.pose[i][k];
				float to = this.state.pose[i][k];
				shown.pose[i][k] = from + Mth.wrapDegrees(to - from) * t;
			}
		}
		return shown;
	}

	private void drawViewport(Ui.Ctx c) {
		GuiGraphicsExtractor g = c.g;
		float p = this.presence();
		int inset = Math.round((1.0F - p) * 10.0F);
		int x0 = this.vx + inset;
		int y0 = this.vy + inset;
		int x1 = this.vx + this.vw - inset;
		int y1 = this.vy + this.vh - inset;
		ModernTheme.shadow(g, x0, y0, x1, y1, 8, p);
		ModernTheme.roundRect(g, x0, y0, x1, y1, 8, ModernTheme.alpha(0xB80A0D14, p));
		ModernTheme.roundOutline(g, x0, y0, x1, y1, 8, ModernTheme.alpha(ModernTheme.BORDER, p));
		if (p < 0.05F) {
			return;
		}
		this.zoom.target = this.config.zoom;
		this.zoom.update();

		UiDraw.View view = this.view(false);
		int cxm = (x0 + x1) / 2;
		g.enableScissor(x0 + 1, y0 + 1, x1 - 1, y1 - 1);
		// A soft spotlight behind the stand and a perspective floor grid.
		UiDraw.View standView = this.view(true);
		int glowY = standView.floorY() - Math.round(view.size());
		for (int i = 5; i >= 1; i--) {
			int rr = Math.round(view.size() * (0.5F + i * 0.22F));
			ModernTheme.roundRect(g, cxm - rr, glowY - rr, cxm + rr, glowY + rr, 8, ModernTheme.alpha(0x0A6E86FF, p));
		}
		for (int k = 0; k < 6; k++) {
			int gy = view.floorY() + k * (2 + k * 2);
			if (gy >= y1) {
				break;
			}
			int half = Math.round(view.size() * (1.2F + k * 0.45F));
			g.fill(cxm - half, gy, cxm + half, gy + 1, ModernTheme.alpha(0x2E8FA8FF, p * (1.0F - k / 6.0F)));
		}
		for (int k = -4; k <= 4; k++) {
			int top = Math.round(view.size() * 0.25F * k);
			int bottom = Math.round(view.size() * 0.9F * k);
			int steps = 8;
			for (int s = 0; s < steps; s++) {
				float t = s / (float) steps;
				int gx = cxm + Math.round(Mth.lerp(t, top, bottom));
				int gy = view.floorY() + Math.round(t * 30.0F);
				g.fill(gx, gy, gx + 1, gy + 2, ModernTheme.alpha(0x1E8FA8FF, p * (1.0F - t)));
			}
		}
		UiDraw.floor(g, cxm, view.floorY(), Math.round(view.size() * 0.75F));
		if (Math.abs(this.state.offsetY) > 0.001F) {
			UiDraw.homeMarker(g, this.frame(), x0, x1, y0, y1);
		}
		g.disableScissor();

		StandState shown = this.displayState();
		UiDraw.View raised = this.view(true);
		UiDraw.stand(g, this.session.stand, shown, raised, 0.0F);

		g.nextStratum();
		g.enableScissor(x0 + 1, y0 + 1, x1 - 1, y1 - 1);
		float scale = this.state.small ? 0.5F : 1.0F;
		Part selected = this.controller.part();
		if (selected != this.lastSelected) {
			this.lastSelected = selected;
			this.pulse.restart();
		}
		Part hovered = this.drag == Drag.NONE && this.tourStep < 0 && this.inViewport(c.mx, c.my)
				? PartPicker.pick(c.mx, c.my, this.state, raised, scale) : null;
		if (hovered != null && hovered != selected) {
			this.hoveredPart = hovered;
		}
		this.hoveredFade = Anim.approach(this.hoveredFade, hovered != null && hovered != selected ? 1.0F : 0.0F, 14.0F);
		if (this.hoveredPart != null && this.hoveredFade > 0.02F) {
			PartPicker.Segment s = PartPicker.project(this.hoveredPart, shown, raised, scale);
			this.drawGlow(g, s, ModernTheme.alpha(ModernTheme.partColor(this.hoveredPart), 0.8F * this.hoveredFade * p), false);
		}
		boolean armHidden = !this.state.showArms && (selected == Part.LEFT_ARM || selected == Part.RIGHT_ARM);
		if (!armHidden) {
			PartPicker.Segment s = PartPicker.project(selected, shown, raised, scale);
			int color = ModernTheme.partColor(selected);
			this.drawGlow(g, s, ModernTheme.alpha(color, p), true);
			// A light pulse runs along the limb when it gets selected.
			if (this.pulse.running() && !Anim.reduced()) {
				float t = Anim.easeOutCubic(this.pulse.t());
				float px = Mth.lerp(t, s.from().x, s.to().x);
				float py = Mth.lerp(t, s.from().y, s.to().y);
				ModernTheme.circle(g, px, py, 4.0F * (1.0F - t) + 1.5F, ModernTheme.alpha(0xFFFFFFFF, 1.0F - t));
			}
			ModernTheme.circle(g, s.from().x, s.from().y, 3.0F, ModernTheme.alpha(color, p));
			ModernTheme.circle(g, s.from().x, s.from().y, 1.5F, ModernTheme.alpha(0xFFFFFFFF, p));
		}
		g.disableScissor();
		if (hovered != null && hovered != selected && this.tourStep < 0) {
			g.setTooltipForNextFrame(this.font, Component.translatable("gui.aeternum-armoreditor.preview.select",
					Component.translatable("gui.aeternum-armoreditor.part." + hovered.key)), c.mx, c.my);
		}
		this.drawViewportOverlays(c, x0, y0, x1, y1, p);
	}

	private void drawGlow(GuiGraphicsExtractor g, PartPicker.Segment segment, int color, boolean strong) {
		Vector2f a = segment.from();
		Vector2f b = segment.to();
		float length = a.distance(b);
		int steps = Math.max(1, (int) (length / 2.0F));
		int halo = ModernTheme.alpha(color, strong ? 0.28F : 0.18F);
		for (int i = 0; i <= steps; i++) {
			float t = i / (float) steps;
			int x = Math.round(a.x + (b.x - a.x) * t);
			int y = Math.round(a.y + (b.y - a.y) * t);
			g.fill(x - 2, y - 2, x + 3, y + 3, halo);
			g.fill(x, y, x + (strong ? 2 : 1), y + (strong ? 2 : 1), color);
		}
	}

	private void drawViewportOverlays(Ui.Ctx c, int x0, int y0, int x1, int y1, float p) {
		GuiGraphicsExtractor g = c.g;
		Part part = this.controller.part();
		Component name = Component.translatable("gui.aeternum-armoreditor.part." + part.key);
		int pw = this.font.width(name) + 18;
		int py = y1 - 20;
		ModernTheme.roundRect(g, x0 + 6, py, x0 + 6 + pw, py + 14, 7, ModernTheme.alpha(0xD0161B26, p));
		ModernTheme.roundRect(g, x0 + 11, py + 4, x0 + 17, py + 10, 3, ModernTheme.alpha(ModernTheme.partColor(part), p));
		g.text(this.font, name, x0 + 20, py + 3, ModernTheme.alpha(ModernTheme.TEXT, p), false);
		int bx = x0 + 6 + pw + 4;
		if (this.config.symmetry) {
			ModernTheme.roundRect(g, bx, py, bx + 16, py + 14, 7, ModernTheme.alpha(0xD034407A, p));
			g.text(this.font, "↔", bx + 4, py + 3, ModernTheme.alpha(0xFFFFFFFF, p), false);
			bx += 20;
		}
		if (Math.abs(this.state.offsetX) + Math.abs(this.state.offsetY) + Math.abs(this.state.offsetZ) > 0.001F) {
			String moved = "↕ " + EditorController.formatOffset(this.state.offsetY);
			if (Math.abs(this.state.offsetX) + Math.abs(this.state.offsetZ) > 0.001F) {
				moved += "  ↔ " + EditorController.formatBlocks((float) Math.hypot(this.state.offsetX, this.state.offsetZ));
			}
			int mw = this.font.width(moved) + 12;
			ModernTheme.roundRect(g, bx, py, bx + mw, py + 14, 7, ModernTheme.alpha(0xD0161B26, p));
			g.text(this.font, moved, bx + 6, py + 3, ModernTheme.alpha(ModernTheme.TEXT_MUTED, p), false);
		}
		// "?" with the mouse controls, and the zoom level.
		int hx = x1 - 20;
		boolean helpHot = c.mx >= hx && c.mx < hx + 14 && c.my >= py && c.my < py + 14;
		ModernTheme.roundRect(g, hx, py, hx + 14, py + 14, 7, ModernTheme.alpha(helpHot ? 0xE02E3648 : 0xD0161B26, p));
		g.text(this.font, "?", hx + 5, py + 3, ModernTheme.alpha(helpHot ? 0xFFFFFFFF : ModernTheme.TEXT_MUTED, p), false);
		if (helpHot) {
			g.setComponentTooltipForNextFrame(this.font, List.of(
					Component.translatable("gui.aeternum-armoreditor.preview.pick"),
					Component.translatable("gui.aeternum-armoreditor.preview.spin").withStyle(ChatFormatting.GRAY),
					Component.translatable("gui.aeternum-armoreditor.preview.pose").withStyle(ChatFormatting.GRAY),
					Component.translatable("gui.aeternum-armoreditor.preview.zoom").withStyle(ChatFormatting.GRAY),
					Component.translatable("gui.aeternum-armoreditor.modern.preview.reset").withStyle(ChatFormatting.GRAY)), c.mx, c.my);
		}
		if (Math.abs(this.config.zoom - 1.0F) > 0.01F) {
			String zoomText = Math.round(this.config.zoom * 100) + "%";
			g.text(this.font, zoomText, hx - this.font.width(zoomText) - 6, py + 3, ModernTheme.alpha(ModernTheme.TEXT_DIM, p), false);
		}
	}

	// ---- sidebar

	private void drawSidebar(Ui.Ctx c) {
		GuiGraphicsExtractor g = c.g;
		float open = this.closing ? this.presence() : Anim.easeOutBack(this.openTween.t());
		float fade = this.presence();
		int slide = Math.round((1.0F - open) * 48.0F);
		int ox = this.mode == Mode.NARROW ? 0 : slide;
		int oy = this.mode == Mode.NARROW ? slide : 0;
		ModernTheme.glassPanel(g, this.sx + ox, this.sy + oy, this.sx + this.sw + ox, this.sy + this.sh + oy, 8, fade);
		if (fade < 0.05F) {
			return;
		}
		if (this.mode == Mode.NARROW) {
			// Drag handle to resize the sheet.
			int hx = this.sx + this.sw / 2;
			boolean hot = Math.abs(c.my - (this.sy + 3)) < 5 && Math.abs(c.mx - hx) < 24;
			g.fill(hx - 14, this.sy + 3 + oy, hx + 14, this.sy + 5 + oy, ModernTheme.alpha(hot || this.drag == Drag.SHEET ? 0xFF98A2B3 : 0x60FFFFFF, fade));
		}
		this.drawRail(c, ox, oy, fade);

		// Section title.
		Component title = this.tab.label();
		g.text(this.font, title, this.cx + ox, this.headerY + 2 + oy, ModernTheme.alpha(ModernTheme.TEXT, fade), false);
		if (this.tab == Tab.POSE) {
			Part part = this.controller.part();
			int tx = this.cx + ox + this.font.width(title) + 6;
			Component partName = Component.translatable("gui.aeternum-armoreditor.part." + part.key);
			g.text(this.font, "· ", tx, this.headerY + 2 + oy, ModernTheme.alpha(ModernTheme.TEXT_DIM, fade), false);
			g.text(this.font, partName, tx + this.font.width("· "), this.headerY + 2 + oy, ModernTheme.alpha(ModernTheme.partColor(part), fade), false);
		}

		// Sections, sliding between tabs.
		g.enableScissor(this.cx - 4 + ox, this.cy + oy, this.cx + this.cw + 4 + ox, this.cy + this.ch + oy);
		boolean inside = c.mx >= this.cx - 4 && c.mx < this.cx + this.cw + 4 && c.my >= this.cy && c.my < this.cy + this.ch;
		float t = this.tabTween.t();
		if (this.prevTab != null && t < 1.0F) {
			float e = Anim.easeOutCubic(t);
			int dist = this.mode == Mode.NARROW ? 30 : 24;
			this.drawSection(c, this.sections.get(this.prevTab), ox - Math.round(this.tabDir * e * dist), oy, fade * (1.0F - e), false);
			this.drawSection(c, this.sections.get(this.tab), ox + Math.round(this.tabDir * (1.0F - e) * dist), oy, fade * e, inside);
		} else {
			this.drawSection(c, this.sections.get(this.tab), ox, oy, fade, inside);
		}
		// Copy: a quick accent flash over the Pose section.
		if (this.copyFlash.running() && this.tab == Tab.POSE) {
			g.fill(this.cx - 4, this.cy, this.cx + this.cw + 4, this.cy + this.ch, ModernTheme.alpha(0x307C93FF, 1.0F - this.copyFlash.t()));
		}
		g.disableScissor();
		this.drawScrollbar(c, this.sections.get(this.tab), ox, oy, fade);
	}

	private void drawSection(Ui.Ctx c, Ui.Section section, int ox, int oy, float alpha, boolean mouseInside) {
		section.animate(this.ch);
		int originX = this.cx + ox;
		int originY = this.cy + oy - Math.round(section.scroll);
		float saved = c.alpha;
		c.alpha = alpha;
		c.mouseInside = mouseInside;
		for (Ui.Node node : section.nodes) {
			int top = originY + node.y;
			if (top > this.cy + this.ch + 10 || top + node.h < this.cy - 10) {
				continue;
			}
			if (node instanceof Ui.Slider slider && slider.color == 0 || node instanceof Ui.Slider s2 && this.tab == Tab.POSE && section == this.sections.get(Tab.POSE)) {
				((Ui.Slider) node).color = ModernTheme.partColor(this.controller.part());
			}
			node.render(c, originX, originY);
		}
		c.alpha = saved;
		c.mouseInside = false;
	}

	private void drawScrollbar(Ui.Ctx c, Ui.Section section, int ox, int oy, float fade) {
		float max = section.maxScroll(this.ch);
		if (max <= 0) {
			return;
		}
		boolean hot = c.mx >= this.cx + this.cw && c.mx < this.sx + this.sw && c.my >= this.cy && c.my < this.cy + this.ch;
		float recent = Mth.clamp(1.0F - (Anim.millis() - section.lastScrollActivity - 600L) / 400.0F, 0.0F, 1.0F);
		float a = Math.max(Math.max(recent, hot ? 1.0F : 0.0F), 0.25F) * fade;
		int barH = Math.max(14, this.ch * this.ch / section.contentHeight);
		int barY = this.cy + Math.round((this.ch - barH) * (section.scroll / max));
		int x = this.cx + this.cw + 4 + ox;
		ModernTheme.roundRect(c.g, x, barY + oy, x + 3, barY + barH + oy, 1, ModernTheme.alpha(0xFF98A2B3, a * 0.7F));
	}

	private void drawRail(Ui.Ctx c, int ox, int oy, float fade) {
		GuiGraphicsExtractor g = c.g;
		boolean vertical = this.mode != Mode.NARROW;
		int[] r = this.tabRects.get(this.tab);
		float target = vertical ? r[1] : r[0];
		this.railLead.target = target;
		this.railTrail.target = target;
		if (!this.railPlaced) {
			this.railLead.snap(target);
			this.railTrail.snap(target);
			this.railPlaced = true;
		}
		float lead = this.railLead.update();
		float trail = this.railTrail.update();
		// The indicator stretches between a fast and a slow spring: a jelly-like slide.
		int size = vertical ? r[3] : r[2];
		int a0 = Math.round(Math.min(lead, trail));
		int a1 = Math.round(Math.max(lead, trail)) + size;
		if (vertical) {
			ModernTheme.roundRect(g, r[0] + ox, a0 + oy, r[0] + r[2] + ox, a1 + oy, 6, ModernTheme.alpha(0xFF2C3766, fade));
			ModernTheme.roundRect(g, r[0] + ox - 1, a0 + 6 + oy, r[0] + ox + 2, a1 - 6 + oy, 1, ModernTheme.alpha(ModernTheme.ACCENT, fade));
		} else {
			ModernTheme.roundRect(g, a0 + ox, r[1] + oy, a1 + ox, r[1] + r[3] + oy, 6, ModernTheme.alpha(0xFF2C3766, fade));
			ModernTheme.roundRect(g, a0 + 6 + ox, r[1] + r[3] - 2 + oy, a1 - 6 + ox, r[1] + r[3] + 1 + oy, 1, ModernTheme.alpha(ModernTheme.ACCENT, fade));
		}
		for (Tab t : Tab.values()) {
			int[] rect = this.tabRects.get(t);
			boolean hot = c.mx >= rect[0] && c.mx < rect[0] + rect[2] && c.my >= rect[1] && c.my < rect[1] + rect[3];
			boolean sel = t == this.tab;
			Anim.Spring bounce = this.tabBounce.get(t);
			float s = bounce.update();
			int color = ModernTheme.alpha(sel ? 0xFFFFFFFF : hot ? ModernTheme.TEXT : ModernTheme.TEXT_MUTED, fade);
			int iconY = this.mode == Mode.WIDE ? rect[1] + 7 : rect[1] + (rect[3] - 8) / 2;
			int iconX = rect[0] + rect[2] / 2 + ox;
			if (this.mode == Mode.NARROW) {
				int lw = this.font.width(t.label());
				boolean fits = lw + 14 <= rect[2];
				iconX = fits ? rect[0] + (rect[2] - lw - 12) / 2 + ox + 4 : iconX;
				if (fits) {
					g.text(this.font, t.label(), iconX + 8, iconY + oy, color, false);
				}
			}
			g.pose().pushMatrix();
			g.pose().translate(iconX, iconY + 4 + oy);
			g.pose().scale(s, s);
			g.text(this.font, t.icon, -this.font.width(t.icon) / 2, -4, sel ? ModernTheme.alpha(ModernTheme.ACCENT, fade) : color, false);
			g.pose().popMatrix();
			if (this.mode == Mode.WIDE) {
				String label = this.font.plainSubstrByWidth(t.label().getString(), rect[2] - 2);
				g.text(this.font, label, rect[0] + (rect[2] - this.font.width(label)) / 2 + ox, rect[1] + 20 + oy, color, false);
			}
			if (hot && this.mode != Mode.WIDE && this.tourStep < 0) {
				g.setTooltipForNextFrame(this.font, t.label(), c.mx, c.my);
			}
		}
	}

	// ---- toolbar, status, toasts, fly

	private void drawChrome(Ui.Ctx c) {
		float p = this.presence();
		if (p < 0.05F || this.chrome.isEmpty()) {
			return;
		}
		int[] box = this.chromeBounds();
		int drop = Math.round((1.0F - p) * -12.0F);
		ModernTheme.glassPanel(c.g, box[0] - 4, box[1] - 3 + drop, box[2] + 4, box[3] + 3 + drop, 6, p);
		c.alpha = p;
		c.mouseInside = true;
		for (Ui.Node node : this.chrome) {
			node.render(c, 0, drop);
		}
		c.alpha = 1.0F;
		c.mouseInside = false;
	}

	/** The toolbar buttons' bounding box: x0, y0, x1, y1 (it may wrap onto more than one row). */
	private int[] chromeBounds() {
		int[] box = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
		for (Ui.Node node : this.chrome) {
			box[0] = Math.min(box[0], node.x);
			box[1] = Math.min(box[1], node.y);
			box[2] = Math.max(box[2], node.x + node.w);
			box[3] = Math.max(box[3], node.y + node.h);
		}
		return box;
	}

	private void drawStatus(Ui.Ctx c, int mx, int my) {
		if (!this.config.showHints || HintBar.count(this.hints.context()) == 0) {
			return;
		}
		float p = this.presence();
		int y0 = this.height - STATUS_H + 1;
		int x0 = this.vx;
		int x1 = this.sx + this.sw;
		boolean hot = mx >= x0 && mx < x1 && my >= y0;
		ModernTheme.roundRect(c.g, x0, y0, x1, this.height - 1, 5, ModernTheme.alpha(hot ? 0xD0202634 : 0xA0121620, p));
		Component prefix = Component.translatable("gui.aeternum-armoreditor.hint.prefix");
		int pw = this.font.width(prefix) + 8;
		ModernTheme.roundRect(c.g, x0 + 2, y0 + 2, x0 + 2 + pw, this.height - 3, 4, ModernTheme.alpha(0xFF34407A, p));
		c.g.text(this.font, prefix, x0 + 6, y0 + 2, ModernTheme.alpha(0xFFFFFFFF, p), false);
		Component text = this.hints.current();
		String full = text.getString();
		int shownChars = full.length();
		if (!Anim.reduced()) {
			// Type the tip out.
			shownChars = Math.min(full.length(), (int) ((Anim.millis() - this.hints.shownAt()) / 14L));
		}
		String shown = this.font.plainSubstrByWidth(full.substring(0, shownChars), x1 - x0 - pw - 12);
		c.g.text(this.font, shown, x0 + pw + 8, y0 + 2, ModernTheme.alpha(ModernTheme.TEXT_MUTED, p), false);
		if (hot && this.tourStep < 0) {
			c.g.setComponentTooltipForNextFrame(this.font, List.of(text,
					Component.translatable("gui.aeternum-armoreditor.hint.next").withStyle(ChatFormatting.GRAY)), mx, my);
		}
	}

	private void drawToasts(Ui.Ctx c) {
		long now = Anim.millis();
		this.toasts.removeIf(t -> now - t.born() > 2400L);
		int baseY = this.vy + this.vh - 40;
		int n = this.toasts.size();
		int maxText = Math.min(this.vw - 32, 260);
		int stack = 0; // pixels from the bottom toast up to this one
		for (int i = n - 1; i >= 0; i--) {
			Toast toast = this.toasts.get(i);
			List<net.minecraft.util.FormattedCharSequence> lines = this.font.split(toast.text(), maxText);
			int textW = 0;
			for (net.minecraft.util.FormattedCharSequence line : lines) {
				textW = Math.max(textW, this.font.width(line));
			}
			int h = 6 + 9 * Math.max(1, lines.size());
			Anim.Spring slot = toast.slot();
			slot.target = stack;
			if (slot.value < 0) {
				slot.snap(stack);
			}
			float pos = slot.update();
			stack += h + 3;
			long age = now - toast.born();
			float in = Anim.enabled() ? Anim.easeOutBack(age / 260.0F) : 1.0F;
			float out = Mth.clamp((2400L - age) / 300.0F, 0.0F, 1.0F);
			float alpha = Mth.clamp(Math.min(age / 150.0F, out), 0.0F, 1.0F);
			int w = textW + 16;
			int x = this.vx + (this.vw - w) / 2;
			int y = baseY + 15 - h - Math.round(pos) + Math.round((1.0F - in) * 10.0F);
			ModernTheme.shadow(c.g, x, y, x + w, y + h, 7, alpha);
			ModernTheme.roundRect(c.g, x, y, x + w, y + h, 7, ModernTheme.alpha(0xF0222A3A, alpha));
			ModernTheme.roundOutline(c.g, x, y, x + w, y + h, 7, ModernTheme.alpha(ModernTheme.alpha(ModernTheme.ACCENT, 0.5F), alpha));
			for (int l = 0; l < lines.size(); l++) {
				c.g.text(this.font, lines.get(l), x + 8, y + 4 + l * 9, ModernTheme.alpha(ModernTheme.TEXT, alpha), false);
			}
		}
	}

	/** A saved pose: a little card shrinks and flies onto the Library tab, which then bounces. */
	private void drawFly(Ui.Ctx c) {
		if (!this.fly.running()) {
			return;
		}
		float t = Anim.easeInOutCubic(this.fly.t());
		int[] target = this.tabRects.get(Tab.LIBRARY);
		float fx = Mth.lerp(t, this.vx + this.vw / 2.0F, target[0] + target[2] / 2.0F);
		float fy = Mth.lerp(t, this.vy + this.vh / 2.0F, target[1] + target[3] / 2.0F) - (float) Math.sin(t * Math.PI) * 40.0F;
		float size = Mth.lerp(t, 1.0F, 0.2F);
		int w = Math.round(36 * size);
		int h = Math.round(42 * size);
		ModernTheme.roundRect(c.g, Math.round(fx) - w / 2, Math.round(fy) - h / 2, Math.round(fx) + w / 2, Math.round(fy) + h / 2, 3,
				ModernTheme.alpha(ModernTheme.ACCENT, 1.0F - t * 0.3F));
		if (this.fly.t() > 0.95F) {
			Anim.Spring bounce = this.tabBounce.get(Tab.LIBRARY);
			bounce.velocity = 12.0F;
		}
	}

	// ------------------------------------------------------------------ tour

	private static final int TOUR_STEPS = 5;

	private void startTourStep() {
		Tab needed = switch (this.tourStep) {
			case 1, 2 -> Tab.POSE;
			case 3 -> Tab.STAND;
			default -> this.tab;
		};
		if (needed != this.tab) {
			this.setTab(needed);
		}
		this.cardPop.restart();
		this.tourButtons.clear();
		int[] b = this.tourCard();
		Ui.Button skip = new Ui.Button(Component.translatable("gui.aeternum-armoreditor.tour.skip"), this::endTour).style(Ui.Style.GHOST);
		Ui.Button next = new Ui.Button(Component.translatable(this.tourStep == TOUR_STEPS - 1
				? "gui.aeternum-armoreditor.tour.finish" : "gui.aeternum-armoreditor.tour.next"), this::nextTourStep).style(Ui.Style.PRIMARY);
		skip.x = b[0] + 6;
		skip.y = b[1] + b[3] - 22;
		skip.w = 50;
		skip.h = 16;
		next.x = b[0] + b[2] - 66;
		next.y = b[1] + b[3] - 22;
		next.w = 60;
		next.h = 16;
		this.tourButtons.add(skip);
		this.tourButtons.add(next);
	}

	private void nextTourStep() {
		if (this.tourStep >= TOUR_STEPS - 1) {
			this.endTour();
			return;
		}
		this.tourStep++;
		this.startTourStep();
	}

	private void endTour() {
		this.tourStep = -1;
		this.config.seenTour = true;
		this.config.save();
		this.tourButtons.clear();
	}

	private int[] tourTarget() {
		Ui.Section pose = this.sections.get(Tab.POSE);
		return switch (this.tourStep) {
			case 0 -> new int[]{this.vx, this.vy, this.vw, this.vh};
			case 1 -> {
				Ui.Node chips = pose.nodes.get(1);
				yield new int[]{this.cx + chips.x, this.cy + chips.y - Math.round(pose.scroll), chips.w, chips.h};
			}
			case 2 -> {
				Ui.Node first = pose.nodes.get(3);
				yield new int[]{this.cx, this.cy + first.y - Math.round(pose.scroll), this.cw, 3 * 28};
			}
			case 3 -> new int[]{this.cx - 2, this.cy, this.cw + 4, this.ch};
			default -> this.tabRects.get(Tab.LIBRARY);
		};
	}

	private int[] tourCard() {
		int[] t = this.tourTarget();
		int w = Math.min(190, this.width - 8);
		int lines = this.font.split(Component.translatable("gui.aeternum-armoreditor.tour." + this.tourStep + ".body"), w - 14).size();
		int h = 20 + lines * 9 + 30;
		int x = Mth.clamp(t[0] + t[2] / 2 - w / 2, 4, Math.max(4, this.width - w - 4));
		int y = t[1] + t[3] + 8;
		if (y + h > this.height - 4) {
			y = t[1] - h - 8;
		}
		if (y < 4) {
			y = Mth.clamp(t[1] + 10, 4, Math.max(4, this.height - h - 4));
			if (t[0] - w - 8 >= 4) {
				x = t[0] - w - 8;
			} else if (t[0] + t[2] + 8 + w <= this.width - 4) {
				x = t[0] + t[2] + 8;
			}
		}
		return new int[]{x, y, w, h};
	}

	private void drawTour(Ui.Ctx c) {
		GuiGraphicsExtractor g = c.g;
		int[] target = this.tourTarget();
		for (int i = 0; i < 4; i++) {
			this.spot[i].target = target[i];
			if (!this.spotPlaced) {
				this.spot[i].snap(target[i]);
			}
			this.spot[i].update();
		}
		this.spotPlaced = true;
		int x0 = Math.round(this.spot[0].value) - 3;
		int y0 = Math.round(this.spot[1].value) - 3;
		int x1 = Math.round(this.spot[0].value + this.spot[2].value) + 3;
		int y1 = Math.round(this.spot[1].value + this.spot[3].value) + 3;
		float breathe = Anim.reduced() ? 0.0F : (float) Math.sin(Anim.millis() / 600.0) * 0.06F;
		int dim = ModernTheme.alpha(0xC0030508, 0.94F + breathe);
		g.fill(0, 0, this.width, y0, dim);
		g.fill(0, y1, this.width, this.height, dim);
		g.fill(0, y0, x0, y1, dim);
		g.fill(x1, y0, this.width, y1, dim);
		ModernTheme.roundOutline(g, x0, y0, x1, y1, 6, ModernTheme.alpha(ModernTheme.ACCENT, 0.8F + breathe * 3));

		int[] b = this.tourCard();
		float e = Anim.easeOutBack(this.cardPop.t());
		g.pose().pushMatrix();
		float pivotX = b[0] + b[2] / 2.0F;
		float pivotY = b[1] + b[3] / 2.0F;
		g.pose().translate(pivotX, pivotY);
		g.pose().scale(0.8F + 0.2F * e, 0.8F + 0.2F * e);
		g.pose().translate(-pivotX, -pivotY);
		ModernTheme.glassPanel(g, b[0], b[1], b[0] + b[2], b[1] + b[3], 7, Mth.clamp(this.cardPop.t() * 2.5F, 0.0F, 1.0F));
		ModernTheme.accentBar(g, b[0] + 7, b[1] + 1, b[0] + b[2] - 7, b[1] + 3, 1.0F);
		g.text(this.font, Component.translatable("gui.aeternum-armoreditor.tour." + this.tourStep + ".title"), b[0] + 8, b[1] + 8, ModernTheme.TEXT, false);
		String count = (this.tourStep + 1) + "/" + TOUR_STEPS;
		g.text(this.font, count, b[0] + b[2] - 8 - this.font.width(count), b[1] + 8, ModernTheme.TEXT_DIM, false);
		g.textWithWordWrap(this.font, Component.translatable("gui.aeternum-armoreditor.tour." + this.tourStep + ".body"),
				b[0] + 8, b[1] + 20, b[2] - 14, ModernTheme.TEXT_MUTED, false);
		c.mouseInside = true;
		for (Ui.Button button : this.tourButtons) {
			button.render(c, 0, 0);
		}
		c.mouseInside = false;
		g.pose().popMatrix();
	}

	// ------------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x();
		double my = event.y();
		int button = event.button();
		this.lastMouseX = mx;
		this.lastMouseY = my;
		if (this.closing) {
			return true;
		}
		if (this.tourStep >= 0) {
			for (Ui.Button b : List.copyOf(this.tourButtons)) {
				if (b.contains(mx - b.x, my - b.y)) {
					return b.click(mx - b.x, my - b.y, button, doubleClick);
				}
			}
			return true;
		}
		if (this.picker != null) {
			switch (this.picker.click(mx, my, button)) {
				case ItemPickerPopup.Pick pick -> {
					LibraryModel.setPreview(this.picker.slot, pick.stack());
					this.picker = null;
					EditorSession.playClick();
					this.rebuildCards(false);
				}
				case ItemPickerPopup.Close close -> this.picker = null;
				case ItemPickerPopup.Nothing nothing -> {
				}
			}
			return true;
		}
		if (this.menu != null) {
			int item = this.menu.itemAt(mx, my);
			Menu m = this.menu;
			this.menu = null;
			if (item >= 0 && item < m.items.size()) {
				EditorSession.playClick();
				m.items.get(item).action().run();
			}
			return true;
		}
		if (this.angleBox != null && !this.angleBox.isMouseOver(mx, my)) {
			this.stopTyping(true);
		}
		if (super.mouseClicked(event, doubleClick)) {
			return true;
		}
		if (this.searchBox.isFocused() && !this.searchBox.isMouseOver(mx, my)) {
			this.searchBox.setFocused(false);
			this.setFocused(null);
		}
		// Status line: next tip.
		if (my >= this.height - STATUS_H && this.config.showHints) {
			this.hints.next();
			EditorSession.playClick();
			return true;
		}
		for (Ui.Node node : this.chrome) {
			if (node.contains(mx - node.x, my - node.y)) {
				return node.click(mx - node.x, my - node.y, button, doubleClick);
			}
		}
		for (Tab t : Tab.values()) {
			int[] r = this.tabRects.get(t);
			if (mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]) {
				this.setTab(t);
				this.tabBounce.get(t).velocity = -6.0F;
				return true;
			}
		}
		if (this.mode == Mode.NARROW && Math.abs(my - (this.sy + 3)) < 6 && Math.abs(mx - (this.sx + this.sw / 2.0)) < 30) {
			this.drag = Drag.SHEET;
			return true;
		}
		if (mx >= this.cx - 4 && mx < this.cx + this.cw + 4 && my >= this.cy && my < this.cy + this.ch) {
			Ui.Section s = this.sections.get(this.tab);
			double lx = mx - this.cx;
			double ly = my - this.cy + s.scroll;
			Ui.Node node = s.nodeAt(lx, ly);
			if (node != null && node.click(lx - node.x, ly - node.y, button, doubleClick)) {
				this.activeNode = node;
				this.activeOx = this.cx + node.x;
				this.activeOy = this.cy + node.y;
				return true;
			}
			return true;
		}
		if (this.inViewport(mx, my)) {
			this.lastInteraction = Anim.millis();
			UiDraw.View raised = this.view(true);
			Part picked = PartPicker.pick(mx, my, this.state, raised, this.state.small ? 0.5F : 1.0F);
			if (button == InputConstants.MOUSE_BUTTON_LEFT) {
				if (doubleClick && picked == null) {
					this.config.previewYaw = -25.0F;
					this.config.previewPitch = -8.0F;
					this.config.zoom = 1.0F;
					this.orbitVelocity = 0.0F;
					return true;
				}
				if (picked != null && picked != this.controller.part()) {
					this.controller.selectPart(picked);
					EditorSession.playClick();
				}
				this.drag = Drag.ORBIT;
				this.orbitVelocity = 0.0F;
				return true;
			}
			if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
				if (picked != null) {
					this.controller.selectPart(picked);
				}
				this.session.beginEdit();
				this.drag = Drag.POSE;
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		this.lastMouseX = event.x();
		this.lastMouseY = event.y();
		if (this.activeNode != null) {
			Ui.Section s = this.sections.get(this.tab);
			return this.activeNode.mouseDragged(event.x() - this.activeOx, event.y() - this.activeOy + s.scroll, dx, dy);
		}
		switch (this.drag) {
			case ORBIT -> {
				this.lastInteraction = Anim.millis();
				this.config.previewYaw = Mth.wrapDegrees(this.config.previewYaw - (float) dx * 2.0F);
				this.config.previewPitch = Mth.clamp(this.config.previewPitch - (float) dy, -35.0F, 35.0F);
				this.orbitVelocity = Mth.lerp(0.5F, this.orbitVelocity, (float) -dx * 2.0F);
				return true;
			}
			case POSE -> {
				this.lastInteraction = Anim.millis();
				float[] p = this.state.pose[this.controller.part().ordinal()];
				p[0] += (float) dy * 1.5F;
				p[this.minecraft.hasShiftDown() ? 2 : 1] += (float) dx * 1.5F;
				this.controller.afterPartEdit();
				this.session.changed();
				return true;
			}
			case SHEET -> {
				float bottom = this.height - STATUS_H;
				sheetFraction = Mth.clamp((bottom - (float) event.y()) / (bottom - 4.0F), 0.45F, 0.70F);
				this.layout();
				return true;
			}
			default -> {
				return super.mouseDragged(event, dx, dy);
			}
		}
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		this.session.endEdit(); // drops a slider click or drag that changed nothing
		if (this.activeNode != null) {
			this.activeNode.mouseReleased();
			this.activeNode = null;
			return true;
		}
		if (this.drag == Drag.SHEET) {
			this.drag = Drag.NONE;
			this.rebuildWidgets();
			return true;
		}
		if (this.drag != Drag.NONE) {
			if (this.drag == Drag.POSE) {
				this.drag = Drag.NONE;
			} else {
				this.drag = Drag.NONE; // the orbit keeps spinning with its velocity and slows down
			}
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (this.picker != null) {
			if (this.picker.isMouseOver(x, y)) {
				this.picker.scroll(scrollY);
			}
			return true;
		}
		if (this.menu != null || this.tourStep >= 0) {
			return true;
		}
		if (x >= this.cx - 4 && x < this.sx + this.sw && y >= this.cy && y < this.cy + this.ch) {
			this.stopTyping(true);
			Ui.Section s = this.sections.get(this.tab);
			double lx = x - this.cx;
			double ly = y - this.cy + s.scroll;
			Ui.Node node = s.nodeAt(lx, ly);
			if (node instanceof Ui.Slider && node.on() && node.mouseScrolled(scrollY)) {
				return true;
			}
			s.scrollBy(scrollY, this.ch);
			return true;
		}
		if (this.inViewport(x, y)) {
			this.lastInteraction = Anim.millis();
			this.config.zoom = Mth.clamp(this.config.zoom + (float) scrollY * 0.1F, 0.5F, 2.5F);
			return true;
		}
		return super.mouseScrolled(x, y, scrollX, scrollY);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (this.closing) {
			return true;
		}
		if (this.angleBox != null) {
			if (event.isConfirmation()) {
				this.stopTyping(true);
				return true;
			}
			if (event.isEscape()) {
				this.stopTyping(false);
				return true;
			}
			return super.keyPressed(event);
		}
		if (event.isEscape() && this.picker != null) {
			this.picker = null;
			return true;
		}
		if (event.isEscape() && this.menu != null) {
			this.menu = null;
			return true;
		}
		if (this.tourStep >= 0) {
			if (event.isEscape()) {
				this.endTour();
			} else if (event.isConfirmation()) {
				this.nextTourStep();
			}
			return true;
		}
		if (this.searchBox.isFocused()) {
			if (event.isEscape()) {
				this.searchBox.setFocused(false);
				this.setFocused(null);
				return true;
			}
			return super.keyPressed(event);
		}
		if (this.controller.handleShortcut(event, this)) {
			if (EditorController.isRedoKey(event)) {
				this.redoSpin.restart();
			} else if (EditorController.isUndoKey(event)) {
				this.undoSpin.restart();
			}
			return true;
		}
		return super.keyPressed(event);
	}
}
