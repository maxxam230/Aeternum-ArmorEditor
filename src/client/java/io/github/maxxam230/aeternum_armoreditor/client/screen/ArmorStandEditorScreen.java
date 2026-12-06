package io.github.maxxam230.aeternum_armoreditor.client.screen;

import io.github.maxxam230.aeternum_armoreditor.StandState;
import io.github.maxxam230.aeternum_armoreditor.StandState.Part;
import io.github.maxxam230.aeternum_armoreditor.client.ClientConfig;
import io.github.maxxam230.aeternum_armoreditor.client.EditorController;
import io.github.maxxam230.aeternum_armoreditor.client.EditorKeys;
import io.github.maxxam230.aeternum_armoreditor.client.EditorSession;
import io.github.maxxam230.aeternum_armoreditor.menu.StandEquipmentMenu;
import io.github.maxxam230.aeternum_armoreditor.network.StandActionPayload;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import org.joml.Vector2f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The armor stand editor: a classic gray container panel with a live 3D preview and equipment slots,
 * per-part pose controls and stand settings. It can be centred (three columns) or docked to a screen
 * edge (compact, tabbed) so the real stand stays visible in the world.
 */
public class ArmorStandEditorScreen extends Screen implements EditorHost {
	private static final int PAD = 8;
	private static final int PREVIEW_W = 110;
	private static final int POSE_W = 180;
	private static final int STAND_W = 110;
	private static final int CONTENT_H = 164;
	private static final int PREVIEW_H = CONTENT_H - EquipmentRow.SLOT - 4;
	private static final int CENTER_W = PAD + PREVIEW_W + PAD + POSE_W + PAD + STAND_W + PAD;
	private static final int DOCKED_W = PAD + POSE_W + PAD;
	private static final Part[] PART_ORDER = {Part.HEAD, Part.LEFT_ARM, Part.RIGHT_ARM, Part.BODY, Part.LEFT_LEG, Part.RIGHT_LEG};

	private final EditorSession session;
	private final StandState state;
	private final ClientConfig config = ClientConfig.get();
	private final EditorController controller;
	private boolean initialized;

	private boolean switchingToChild;
	/** Compact layout: one column with Preview / Pose / Stand tabs (docked, or when three columns don't fit). */
	private boolean compact;
	private Tab tab = Tab.POSE;
	private int previewX;
	private int previewY;
	private int previewW;
	private @Nullable EquipmentRow equipmentRow;
	private final HintBar hints = new HintBar(HintBar.Context.EDITOR_POSE);
	private DragMode drag = DragMode.NONE;

	// Layout, recomputed in init().
	private int left;
	private int top;
	private int panelW;
	private int panelH;
	private int contentTop;
	private int poseX;
	private int standX;
	private int standW;

	private final AngleSlider[] axisSliders = new AngleSlider[3];
	private final List<Button> partButtons = new ArrayList<>();
	private final List<AbstractWidget> poseWidgets = new ArrayList<>();
	private final List<AbstractWidget> standWidgets = new ArrayList<>();
	private AngleSlider yawSlider;
	private Button mirrorButton;
	private Button undoButton;
	private Button redoButton;
	private Button moreButton;
	/** The next notice is a warning (set by a refused move just before its message). */
	private boolean warnNext;
	/** The move button that hit the limit flashes red for a moment. */
	private int flashDir = -1;
	private long flashStart;
	private final Button[] moveButtons = new Button[7];
	/** ▲ and ▼: greyed out while the stand has gravity and the server won't let it be turned off. */
	private final List<Button> verticalButtons = new ArrayList<>();
	private @Nullable PopupMenu popup;

	// Typing an exact angle.
	private @Nullable EditBox angleBox;
	private @Nullable AngleSlider typingSlider;
	private int typingAxis;
	/** The state before the last slider click, so the first click of a double-click can be taken back. */
	private @Nullable StandState clickBefore;
	private @Nullable AngleSlider clickSlider;

	// First-time tour.
	private int tourStep = -1;
	private final List<Button> tourButtons = new ArrayList<>();

	private enum DragMode { NONE, SPIN, POSE }

	public ArmorStandEditorScreen(EditorSession session) {
		super(Component.translatable("gui.aeternum-armoreditor.title"));
		this.session = session;
		this.state = session.state;
		this.controller = new EditorController(session, new EditorController.Listener() {
			@Override
			public void refresh() {
				if (ArmorStandEditorScreen.this.initialized) {
					ArmorStandEditorScreen.this.refreshWidgets();
				}
			}

			@Override
			public void limitHit(int dir) {
				ArmorStandEditorScreen.this.warnNext = true;
				ArmorStandEditorScreen.this.flashDir = dir;
				ArmorStandEditorScreen.this.flashStart = Util.getMillis();
			}

			@Override
			public void notify(Component message) {
				ArmorStandEditorScreen.this.hints.notice(message, ArmorStandEditorScreen.this.warnNext
						|| message.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
						&& t.getKey().endsWith(".needs_no_gravity"));
				ArmorStandEditorScreen.this.warnNext = false;
			}
		});
	}

	@Override
	public Screen asScreen() {
		return this;
	}

	@Override
	public EditorController controller() {
		return this.controller;
	}

	private enum Tab { PREVIEW, POSE, STAND }

	private boolean docked() {
		return this.compact;
	}

	// ------------------------------------------------------------------ layout

	@Override
	protected void init() {
		this.popup = null;
		this.switchingToChild = false;
		this.partButtons.clear();
		this.poseWidgets.clear();
		this.standWidgets.clear();
		this.tourButtons.clear();
		this.verticalButtons.clear();
		this.initialized = false;
		this.angleBox = null;
		this.typingSlider = null;

		// Three columns need ~440 GUI pixels; on narrower screens (high GUI scale, small window) use the
		// compact tabbed layout so every control stays reachable at every GUI scale.
		this.compact = this.config.dock != ClientConfig.Dock.CENTER || this.width < CENTER_W + 8;
		boolean docked = this.compact;
		this.panelW = docked ? DOCKED_W : CENTER_W;
		this.contentTop = docked ? 42 : 20;
		int bottomRow = this.contentTop + CONTENT_H + 6;
		this.panelH = bottomRow + 20 + PAD;
		this.left = switch (this.config.dock) {
			case LEFT -> 4;
			case RIGHT -> this.width - this.panelW - 4;
			case CENTER -> (this.width - this.panelW) / 2;
		};
		this.left = Math.max(0, Math.min(this.left, this.width - this.panelW));
		this.top = Math.max(0, (this.height - this.panelH - 14) / 2); // leave room for the hint strip below
		this.poseX = this.left + PAD + (docked ? 0 : PREVIEW_W + PAD);
		this.standX = docked ? this.poseX : this.poseX + POSE_W + PAD;
		this.standW = docked ? POSE_W : STAND_W;
		this.previewX = this.left + PAD;
		this.previewW = docked ? POSE_W : PREVIEW_W;
		int y0 = this.top + this.contentTop;
		this.previewY = y0;

		this.initHeader(docked);
		this.initPoseColumn(y0);
		this.initStandColumn(y0);
		this.initBottomRow(this.top + bottomRow, docked);

		this.equipmentRow = this.addRenderableWidget(new EquipmentRow(this.previewX + (this.previewW - EquipmentRow.SLOT * 6) / 2,
				y0 + PREVIEW_H + 4, i -> this.session.stand.getItemBySlot(StandEquipmentMenu.SLOTS[i]),
				slot -> this.openEquipment(), null, Component.translatable("gui.aeternum-armoreditor.slot.hint")));
		this.equipmentRow.active = this.session.allowsEquipment();
		this.equipmentRow.setLocked(() -> this.state.itemsLocked);

		if (!this.config.seenTour && this.tourStep < 0) {
			this.tourStep = 0;
		}
		if (this.tourStep >= 0) {
			this.showTourTab();
			this.initTourButtons();
		}
		this.applyTabVisibility();
		this.initialized = true;
		this.refreshWidgets();
	}

	/** In the compact layout, switch to the tab that holds what the current tour step points at. */
	private void showTourTab() {
		if (this.compact) {
			this.tab = switch (this.tourStep) {
				case 0 -> Tab.PREVIEW;
				case 3 -> Tab.STAND;
				default -> Tab.POSE;
			};
			this.applyTabVisibility();
		}
	}

	private void initHeader(boolean docked) {
		int right = this.left + this.panelW - PAD;
		Button guide = this.addRenderableWidget(Button.builder(Component.literal("?"), b -> this.openGuide())
				.bounds(right - 14, this.top + 4, 14, 14)
				.tooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.guide.button")))
				.build());
		guide.setTabOrderGroup(1);
		String dockGlyph = switch (this.config.dock) {
			case LEFT -> "◀";
			case RIGHT -> "▶";
			case CENTER -> "■";
		};
		this.addRenderableWidget(Button.builder(Component.literal("◧"), b -> this.switchStyle())
				.bounds(right - 82, this.top + 4, 14, 14)
				.tooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.style.switch_to_modern")))
				.build());
		this.addRenderableWidget(Button.builder(Component.literal("⚙"), b -> this.openSettings())
				.bounds(right - 66, this.top + 4, 14, 14)
				.tooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.settings.title")))
				.build());
		this.addRenderableWidget(Button.builder(Component.literal(dockGlyph), b -> this.cycleDock())
				.bounds(right - 30, this.top + 4, 14, 14)
				.tooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.dock.tooltip")))
				.build());
		Button symmetry = Button.builder(Component.literal("↔"), b -> {
					this.config.symmetry = !this.config.symmetry;
					this.refreshWidgets();
				})
				.bounds(right - 50, this.top + 4, 18, 14)
				.tooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.symmetry.tooltip")))
				.build();
		symmetry.setOverrideRenderHighlightedSprite(() -> this.config.symmetry || symmetry.isHoveredOrFocused());
		this.addRenderableWidget(symmetry);

		if (docked) {
			String[] keys = {"preview", "pose", "stand"};
			Tab[] tabs = Tab.values();
			int tabW = (POSE_W - 8) / 3;
			for (int i = 0; i < tabs.length; i++) {
				Tab t = tabs[i];
				Button tabButton = Button.builder(Component.translatable("gui.aeternum-armoreditor.section." + keys[i]), b -> this.setTab(t))
						.bounds(this.left + PAD + i * (tabW + 4), this.top + 20, i == 2 ? POSE_W - 2 * (tabW + 4) : tabW, 18).build();
				tabButton.setOverrideRenderHighlightedSprite(() -> this.tab == t || tabButton.isHoveredOrFocused());
				this.addRenderableWidget(tabButton);
			}
		}
	}

	private void initPoseColumn(int y0) {
		int x = this.poseX;
		for (int i = 0; i < PART_ORDER.length; i++) {
			Part part = PART_ORDER[i];
			Button button = Button.builder(partName(part), b -> this.selectPart(part))
					.bounds(x + (i % 3) * 60, y0 + (i / 3) * 22, 60, 20)
					.tooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.part.tooltip",
							EditorKeys.ALL.get(part.ordinal()).getTranslatedKeyMessage())))
					.build();
			button.setOverrideRenderHighlightedSprite(() -> this.config.selectedPart == part || button.isHoveredOrFocused());
			this.partButtons.add(this.pose(button));
		}

		String[] axes = {"x", "y", "z"};
		for (int axis = 0; axis < 3; axis++) {
			final int a = axis;
			int rowY = y0 + 46 + axis * 22;
			AngleSlider slider = new AngleSlider(x, rowY, 136,
					Component.translatable("gui.aeternum-armoreditor.axis." + axes[axis]),
					-180, 180,
					() -> this.state.pose[this.config.selectedPart.ordinal()][a],
					v -> {
						this.state.pose[this.config.selectedPart.ordinal()][a] = (float) v;
						this.afterPartEdit();
						this.session.changed();
					},
					() -> this.beginSliderClick(this.axisSliders[a]),
					fromDoubleClick -> this.startTyping(this.axisSliders[a], a, fromDoubleClick));
			slider.setTooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.slider.tooltip")));
			this.axisSliders[axis] = this.pose(slider);
			this.pose(Button.builder(Component.literal("-"), b -> this.nudgeAngle(a, -1))
					.bounds(x + 138, rowY, 20, 20)
					.tooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.nudge.tooltip")))
					.build());
			this.pose(Button.builder(Component.literal("+"), b -> this.nudgeAngle(a, 1))
					.bounds(x + 160, rowY, 20, 20)
					.tooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.nudge.tooltip")))
					.build());
		}

		this.pose(Button.builder(Component.translatable("gui.aeternum-armoreditor.reset_part"), b -> this.resetPart())
				.bounds(x, y0 + 114, 88, 20)
				.tooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.reset_part.tooltip")))
				.build());
		this.mirrorButton = this.pose(Button.builder(Component.translatable("gui.aeternum-armoreditor.mirror"), b -> this.mirrorPart())
				.bounds(x + 92, y0 + 114, 88, 20)
				.tooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.mirror.tooltip")))
				.build());
		this.pose(Button.builder(Component.translatable("gui.aeternum-armoreditor.library"), b -> this.openLibrary())
				.bounds(x, y0 + 136, 120, 20)
				.tooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.library.tooltip")))
				.build());
		this.pose(Button.builder(Component.translatable("gui.aeternum-armoreditor.save"), b -> this.openChild(SavePresetScreen.save(this, this.session)))
				.bounds(x + 124, y0 + 136, 56, 20)
				.tooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.save.tooltip")))
				.build());
	}

	private void initStandColumn(int y0) {
		int x = this.standX;
		int w = this.standW;
		int ty = y0;
		this.stand(new ToggleWidget(x, ty, w, Component.translatable("gui.aeternum-armoreditor.show_arms"),
				() -> this.state.showArms, v -> this.edit(() -> this.state.showArms = v)));
		this.stand(new ToggleWidget(x, ty += 14, w, Component.translatable("gui.aeternum-armoreditor.small"),
				() -> this.state.small, v -> this.edit(() -> this.state.small = v)));
		this.stand(new ToggleWidget(x, ty += 14, w, Component.translatable("gui.aeternum-armoreditor.base_plate"),
				() -> this.state.basePlate, v -> this.edit(() -> this.state.basePlate = v)));
		ToggleWidget invisible = this.stand(new ToggleWidget(x, ty += 14, w, Component.translatable("gui.aeternum-armoreditor.invisible"),
				() -> this.state.invisible, v -> this.edit(() -> this.state.invisible = v)));
		this.serverGate(invisible, this.session.allowsInvisible());
		ToggleWidget gravity = this.stand(new ToggleWidget(x, ty += 14, w, Component.translatable("gui.aeternum-armoreditor.gravity"),
				() -> !this.state.noGravity, v -> this.edit(() -> this.state.noGravity = !v)));
		gravity.setTooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.gravity.tooltip")));
		this.serverGate(gravity, this.session.allowsGravity());
		ToggleWidget nameToggle = this.stand(new ToggleWidget(x, ty += 14, w, Component.translatable("gui.aeternum-armoreditor.name_tag"),
				() -> this.state.nameVisible && this.session.stand.hasCustomName(), v -> this.edit(() -> this.state.nameVisible = v)));
		nameToggle.active = this.session.stand.hasCustomName();
		if (!nameToggle.active) {
			nameToggle.setTooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.name_tag.unnamed")));
		}
		ToggleWidget protect = this.stand(new ToggleWidget(x, ty += 14, w, Component.translatable("gui.aeternum-armoreditor.protected"),
				() -> this.state.invulnerable, v -> this.edit(() -> this.state.invulnerable = v)));
		protect.setTooltip(Tooltip.create(protectedTooltip(this.session)));
		this.serverGate(protect, this.session.allowsInvulnerable());

		this.yawSlider = this.stand(new AngleSlider(x, y0 + 99, w,
				Component.translatable("gui.aeternum-armoreditor.rotation"),
				0, 359,
				() -> this.state.yaw,
				v -> {
					this.state.yaw = Mth.wrapDegrees((float) v);
					this.session.changed();
				},
				() -> this.beginSliderClick(this.yawSlider),
				fromDoubleClick -> this.startTyping(this.yawSlider, -1, fromDoubleClick)));
		this.yawSlider.setTooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.slider.tooltip")));

		// Move pad, a 3×3 grid: ← → ↑ ↓ around ⌂ (relative to where the player looks), ▲ ▼ in the right corners.
		String[] glyphs = {"←", "→", "↑", "↓", "▲", "▼", "⌂"};
		String[] keys = {"left", "right", "away", "toward", "up", "down", "home"};
		int[][] cells = {{0, 1}, {2, 1}, {1, 0}, {1, 2}, {2, 0}, {2, 2}, {1, 1}}; // column, row per direction
		int cellW = 16;
		int cellH = 13;
		int padY = y0 + 121;
		for (int i = 0; i < glyphs.length; i++) {
			final int dir = i;
			Button nudge = this.stand(Button.builder(Component.literal(glyphs[i]), b -> this.nudgePosition(dir))
					.bounds(x + cells[i][0] * (cellW + 1), padY + cells[i][1] * (cellH + 1), cellW, cellH)
					.tooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.move." + keys[i])))
					.build());
			this.moveButtons[dir] = nudge;
			this.serverGate(nudge, this.session.allowsNudge());
			if (i == 4 || i == 5) {
				this.verticalButtons.add(nudge);
			}
		}

		// Face Me and Equipment beside the pad.
		int bx = x + 3 * (cellW + 1) + 4;
		int bw = x + w - bx;
		this.stand(Button.builder(Component.translatable("gui.aeternum-armoreditor.face_me"), b -> this.faceMe())
				.bounds(bx, padY, bw, 20)
				.tooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.face_me.tooltip")))
				.build());
		Button equipment = this.stand(Button.builder(Component.translatable("gui.aeternum-armoreditor.equipment.open"), b -> this.openEquipment())
				.bounds(bx, padY + 22, bw, 20)
				.tooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.equipment.open.tooltip")))
				.build());
		this.serverGate(equipment, this.session.allowsEquipment());

	}

	private void initBottomRow(int by, boolean docked) {
		// Undo, Redo, ⋯ (Copy / Paste / Random) and Done. In the three-column layout Done sits under the
		// Stand column; Undo/Redo/⋯ share the space under the preview and Pose columns.
		int x = this.left + PAD;
		int doneX = docked ? this.left + PAD + POSE_W - 56 : this.standX;
		int doneW = docked ? 56 : STAND_W;
		int moreW = 20;
		int undoW = (doneX - 4 - x - moreW - 4) / 2;
		this.undoButton = this.addRenderableWidget(Button.builder(Component.translatable("gui.aeternum-armoreditor.undo"), b -> this.undo())
				.bounds(x, by, undoW, 20)
				.tooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.undo.tooltip")))
				.build());
		this.redoButton = this.addRenderableWidget(Button.builder(Component.translatable("gui.aeternum-armoreditor.redo"), b -> this.redo())
				.bounds(x + undoW + 2, by, undoW, 20)
				.tooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.redo.tooltip")))
				.build());
		this.moreButton = this.addRenderableWidget(Button.builder(Component.literal("⋯"), b -> this.openMoreMenu())
				.bounds(x + 2 * (undoW + 2), by, moreW, 20)
				.tooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.more.tooltip")))
				.build());
		this.addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> this.onClose())
				.bounds(doneX, by, doneW, 20)
				.build());
	}

	/** Copy, Paste and Random, in a small menu above the ⋯ button. */
	private void openMoreMenu() {
		this.stopTyping(true);
		List<PopupMenu.Item> items = List.of(
				new PopupMenu.Item(Component.translatable("gui.aeternum-armoreditor.copy"), this::copy, true,
						Component.translatable("gui.aeternum-armoreditor.copy.tooltip")),
				new PopupMenu.Item(Component.translatable("gui.aeternum-armoreditor.paste"), this::paste,
						this.controller.canPaste(), Component.translatable("gui.aeternum-armoreditor.paste.tooltip")),
				new PopupMenu.Item(Component.translatable("gui.aeternum-armoreditor.randomize"),
						this.controller::randomize, true,
						Component.translatable("gui.aeternum-armoreditor.randomize.tooltip")));
		this.popup = new PopupMenu(items, 80, this.moreButton.getX() + this.moreButton.getWidth() / 2,
				this.moreButton.getY(), this.moreButton.getY() + 20, this.width, this.height, () -> this.popup = null);
		EditorSession.playClick();
	}


	private <T extends AbstractWidget> T pose(T widget) {
		this.poseWidgets.add(this.addRenderableWidget(widget));
		return widget;
	}

	private <T extends AbstractWidget> T stand(T widget) {
		this.standWidgets.add(this.addRenderableWidget(widget));
		return widget;
	}

	/** Greys out an option the server turned off, and says so. */
	private void serverGate(AbstractWidget widget, boolean allowed) {
		if (!allowed) {
			widget.active = false;
			widget.setTooltip(Tooltip.create(Component.translatable("gui.aeternum-armoreditor.disabled_by_server")));
		}
	}

	private void applyTabVisibility() {
		boolean docked = this.docked();
		for (AbstractWidget widget : this.poseWidgets) {
			widget.visible = !docked || this.tab == Tab.POSE;
		}
		for (AbstractWidget widget : this.standWidgets) {
			widget.visible = !docked || this.tab == Tab.STAND;
		}
		if (this.equipmentRow != null) {
			this.equipmentRow.visible = !docked || this.tab == Tab.PREVIEW;
		}
	}

	private void setTab(Tab tab) {
		this.stopTyping(true);
		this.tab = tab;
		this.applyTabVisibility();
	}

	private boolean hintInHeader() {
		return this.docked() && (ClientConfig.get().showHints || this.hints.noticeActive()) && !HintBar.fitsOutside(this.top, this.panelH, this.height);
	}

	/** Hints follow the compact tab, or in the three-column layout the column under the mouse. */
	private HintBar.Context hintContext(int mouseX, int mouseY) {
		if (this.docked()) {
			return switch (this.tab) {
				case PREVIEW -> HintBar.Context.EDITOR_PREVIEW;
				case POSE -> HintBar.Context.EDITOR_POSE;
				case STAND -> HintBar.Context.EDITOR_STAND;
			};
		}
		if (mouseY < this.top || mouseY >= this.top + this.panelH || mouseX < this.left || mouseX >= this.left + this.panelW) {
			return this.hints.context(); // keep the current hints while the mouse is outside the panel
		}
		if (mouseX < this.poseX - PAD / 2) {
			return HintBar.Context.EDITOR_PREVIEW;
		}
		return mouseX < this.standX - PAD / 2 ? HintBar.Context.EDITOR_POSE : HintBar.Context.EDITOR_STAND;
	}

	/** Whether the 3D preview is on screen right now. */
	private boolean previewShown() {
		return !this.docked() || this.tab == Tab.PREVIEW;
	}

	private static Component partName(Part part) {
		return Component.translatable("gui.aeternum-armoreditor.part." + part.key);
	}

	private void refreshWidgets() {
		for (AngleSlider slider : this.axisSliders) {
			slider.refresh();
		}
		this.yawSlider.refresh();
		for (int i = 0; i < this.partButtons.size(); i++) {
			Component name = partName(PART_ORDER[i]);
			this.partButtons.get(i).setMessage(PART_ORDER[i] == this.config.selectedPart ? name.copy().withStyle(ChatFormatting.YELLOW) : name);
		}
		this.mirrorButton.active = this.controller.canMirror();
		this.undoButton.active = this.session.canUndo();
		this.redoButton.active = this.session.canRedo();
		for (Button button : this.verticalButtons) {
			boolean canMove = this.session.allowsNudge() && this.controller.canMoveVertically();
			button.active = canMove;
			if (this.session.allowsNudge()) {
				button.setTooltip(Tooltip.create(Component.translatable(canMove
						? (button == this.verticalButtons.getFirst() ? "gui.aeternum-armoreditor.move.up" : "gui.aeternum-armoreditor.move.down")
						: "gui.aeternum-armoreditor.move.needs_no_gravity")));
			}
		}
	}

	/** The Protected toggle's tooltip, saying who protected the stand. */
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

	// ------------------------------------------------------------------ editing

	private void edit(Runnable change) {
		this.controller.edit(change);
	}

	private void afterPartEdit() {
		this.controller.afterPartEdit();
	}

	private void selectPart(Part part) {
		this.controller.selectPart(part);
	}

	private void nudgeAngle(int axis, int direction) {
		this.controller.nudgeAngle(axis, direction);
	}

	private void resetPart() {
		this.controller.resetPart();
	}

	private void mirrorPart() {
		this.controller.mirrorPart();
	}

	private void copy() {
		this.controller.copy();
	}

	private void paste() {
		this.controller.paste();
	}

	private void undo() {
		this.controller.undo();
	}

	private void redo() {
		this.controller.redo();
	}

	private void faceMe() {
		this.controller.faceMe();
	}

	private void nudgePosition(int dir) {
		this.controller.nudgePosition(dir);
	}

	/** Swaps to the modern editor, keeping the session. */
	private void switchStyle() {
		this.stopTyping(true);
		this.switchingToChild = true;
		this.minecraft.gui.setScreen(EditorScreens.switchStyle(this.session));
	}

	private void cycleDock() {
		ClientConfig.Dock[] docks = ClientConfig.Dock.values();
		this.config.dock = docks[(this.config.dock.ordinal() + 1) % docks.length];
		this.config.save();
		this.rebuildWidgets();
	}

	// ------------------------------------------------------------------ typing exact angles

	/** A plain click on an angle slider: starts an undo step and remembers the state in case it turns into a double-click. */
	private void beginSliderClick(AngleSlider slider) {
		this.clickBefore = this.session.state.copy();
		this.clickSlider = slider;
		this.session.beginEdit();
	}

	/** @param axis 0-2 for the selected part's axes, -1 for the stand's facing */
	private void startTyping(AngleSlider slider, int axis, boolean fromDoubleClick) {
		this.stopTyping(false);
		if (fromDoubleClick && slider == this.clickSlider && this.clickBefore != null) {
			// The first click of the double-click moved the slider: take that back, so the box starts
			// from the old value, Escape keeps it and Enter makes a single undo step.
			this.session.takeBack(this.clickBefore);
			slider.refresh();
		}
		this.clickBefore = null;
		this.clickSlider = null;
		this.typingSlider = slider;
		this.typingAxis = axis;
		EditBox box = new EditBox(this.font, slider.getX() + 1, slider.getY() + 1, slider.getWidth() - 2, slider.getHeight() - 2,
				Component.translatable("gui.aeternum-armoreditor.type_angle"));
		box.setMaxLength(8);
		box.setValue(String.valueOf(Math.round(slider.displayAngle())));
		box.moveCursorToEnd(false);
		box.setHighlightPos(0); // all selected: typing replaces the value
		box.setHint(Component.translatable("gui.aeternum-armoreditor.type_angle.hint", slider.label()).withStyle(ChatFormatting.GRAY));
		slider.visible = false;
		this.angleBox = this.addRenderableWidget(box);
		this.setFocused(box);
	}

	private void stopTyping(boolean commit) {
		if (this.angleBox == null || this.typingSlider == null) {
			return;
		}
		EditBox box = this.angleBox;
		AngleSlider slider = this.typingSlider;
		this.angleBox = null;
		this.typingSlider = null;
		this.removeWidget(box);
		slider.visible = true;
		this.applyTabVisibility();

		Float value = null;
		if (commit) {
			try {
				value = Float.parseFloat(box.getValue().replace("°", "").replace(',', '.').trim());
			} catch (NumberFormatException ignored) {
			}
		}
		if (value != null && Float.isFinite(value)) {
			float v = Mth.clamp(value, (float) slider.min(), (float) slider.max());
			this.controller.commitTyped(this.typingAxis, v, true);
		}
		this.setFocused(slider);
		this.refreshWidgets();
	}

	// ------------------------------------------------------------------ child screens

	private void openChild(Screen screen) {
		this.stopTyping(true);
		this.switchingToChild = true;
		this.minecraft.gui.setScreen(screen);
	}

	/** Called by the library, guide and save popup to come back to this editor. */
	@Override
	public void returnFromChild() {
		this.switchingToChild = false;
		this.minecraft.gui.setScreen(this);
	}

	/** Walk mode: close the editor (keeping the session) so the player can move around the stand. */
	@Override
	public void enterWalkMode() {
		this.stopTyping(true);
		this.drag = DragMode.NONE;
		this.switchingToChild = true;
		this.controller.enterWalkMode(this);
	}

	/** Asks the server to open the chest-like equipment menu; it replaces this screen when it arrives. */
	private void openEquipment() {
		this.stopTyping(true);
		this.controller.openEquipment(this);
	}

	@Override
	public void openLibrary() {
		this.openChild(new PoseLibraryScreen(this, this.session));
	}

	private void openSettings() {
		this.openChild(new ClientSettingsScreen(this));
	}

	@Override
	public void openGuide() {
		this.openChild(new GuideScreen(this, this.session));
	}

	/** Restarts the first-time tour (from the guide). */
	@Override
	public void replayTour() {
		this.config.dock = ClientConfig.Dock.CENTER;
		this.tourStep = 0;
		this.returnFromChild();
	}

	// ------------------------------------------------------------------ lifecycle

	@Override
	public void tick() {
		if (!this.session.tick()) {
			this.onClose();
			return;
		}
		this.undoButton.active = this.session.canUndo();
		this.redoButton.active = this.session.canRedo();
	}

	@Override
	public void removed() {
		if (!this.switchingToChild && this.session.equipmentPending <= 0) {
			this.session.close();
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false; // keep the integrated server ticking so edits apply live
	}

	@Override
	public boolean isInGameUi() {
		return true;
	}

	// ------------------------------------------------------------------ input

	private UiDraw.Frame previewFrame() {
		return UiDraw.frame(this.previewY + 1, this.previewY + PREVIEW_H - 1, this.previewY + PREVIEW_H - 16, 46.0F, this.state.offsetY, this.config.zoom);
	}

	/** The preview view, with the floor line where the stand was placed. */
	private UiDraw.View previewView() {
		int x0 = this.previewX;
		int y0 = this.previewY;
		UiDraw.Frame f = this.previewFrame();
		return new UiDraw.View(x0 + 1, y0 + 1, x0 + this.previewW - 1, y0 + PREVIEW_H - 1, f.homeY(),
				this.config.previewYaw, this.config.previewPitch, f.size());
	}

	/** The preview view with the floor line moved to where the (raised or sunk) stand's feet are. */
	private UiDraw.View standView() {
		UiDraw.View v = this.previewView();
		return new UiDraw.View(v.x0(), v.y0(), v.x1(), v.y1(), this.previewFrame().standY(), v.yaw(), v.pitch(), v.size());
	}

	private boolean inPreview(double x, double y) {
		if (!this.previewShown()) {
			return false;
		}
		return x >= this.previewX && x < this.previewX + this.previewW && y >= this.previewY && y < this.previewY + PREVIEW_H;
	}

	private @Nullable Part partUnderMouse(double x, double y) {
		return this.inPreview(x, y) ? PartPicker.pick(x, y, this.state, this.standView(), this.state.small ? 0.5F : 1.0F) : null;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (this.popup != null) {
			return this.popup.mouseClicked(event, doubleClick);
		}
		if (this.tourStep < 0 && this.hints.mouseClicked(event.x(), event.y())) {
			return true;
		}
		if (this.tourStep >= 0) {
			for (Button button : List.copyOf(this.tourButtons)) {
				if (button.isMouseOver(event.x(), event.y())) {
					return button.mouseClicked(event, doubleClick);
				}
			}
			return true;
		}
		if (this.angleBox != null && !this.angleBox.isMouseOver(event.x(), event.y())) {
			this.stopTyping(true);
		}
		if (super.mouseClicked(event, doubleClick)) {
			if (this.angleBox != null) {
				this.setFocused(this.angleBox); // a double-click opened the box; don't let the slider take focus back
				this.setDragging(false); // or a small mouse move would drag-select in the box and undo the select-all
			}
			return true;
		}
		if (this.inPreview(event.x(), event.y())) {
			if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
				Part picked = this.partUnderMouse(event.x(), event.y());
				if (picked != null && picked != this.config.selectedPart) {
					this.selectPart(picked);
					EditorSession.playClick();
				}
				this.drag = DragMode.SPIN;
				return true;
			}
			if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
				Part picked = this.partUnderMouse(event.x(), event.y());
				if (picked != null) {
					this.selectPart(picked);
				}
				this.session.beginEdit();
				this.drag = DragMode.POSE;
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		switch (this.drag) {
			case SPIN -> {
				this.config.previewYaw = Mth.wrapDegrees(this.config.previewYaw - (float) dx * 2.0F);
				this.config.previewPitch = Mth.clamp(this.config.previewPitch - (float) dy, -35.0F, 35.0F);
				return true;
			}
			case POSE -> {
				float[] p = this.state.pose[this.config.selectedPart.ordinal()];
				p[0] += (float) dy * 1.5F;
				p[this.minecraft.hasShiftDown() ? 2 : 1] += (float) dx * 1.5F;
				this.afterPartEdit();
				this.session.changed();
				for (AngleSlider slider : this.axisSliders) {
					slider.refresh();
				}
				return true;
			}
			default -> {
				return super.mouseDragged(event, dx, dy);
			}
		}
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (this.angleBox == null) {
			this.session.endEdit(); // drops a slider click or drag that changed nothing
		}
		if (this.drag != DragMode.NONE) {
			this.drag = DragMode.NONE;
			this.refreshWidgets();
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (this.inPreview(x, y)) {
			this.config.zoom = Mth.clamp(this.config.zoom + (float) scrollY * 0.1F, 0.5F, 2.5F);
			return true;
		}
		return super.mouseScrolled(x, y, scrollX, scrollY);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (this.popup != null && event.isEscape()) {
			this.popup = null;
			return true;
		}
		// Typing an angle: Enter confirms, Escape cancels, everything else goes to the box.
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
		if (this.tourStep >= 0) {
			if (event.isEscape()) {
				this.endTour();
			} else if (event.isConfirmation()) {
				this.nextTourStep();
			}
			return true;
		}
		if (this.controller.handleShortcut(event, this)) {
			return true;
		}
		return super.keyPressed(event);
	}

	// ------------------------------------------------------------------ tour

	private static final int TOUR_STEPS = 5;

	private void initTourButtons() {
		int[] bubble = this.tourBubble();
		Button next = Button.builder(Component.translatable(this.tourStep == TOUR_STEPS - 1
						? "gui.aeternum-armoreditor.tour.finish" : "gui.aeternum-armoreditor.tour.next"), b -> this.nextTourStep())
				.bounds(bubble[0] + bubble[2] - 6 - 60, bubble[1] + bubble[3] - 22, 60, 16).build();
		Button skip = Button.builder(Component.translatable("gui.aeternum-armoreditor.tour.skip"), b -> this.endTour())
				.bounds(bubble[0] + 6, bubble[1] + bubble[3] - 22, 50, 16).build();
		this.tourButtons.add(this.addWidget(next));
		this.tourButtons.add(this.addWidget(skip));
	}

	private void nextTourStep() {
		if (this.tourStep >= TOUR_STEPS - 1) {
			this.endTour();
			return;
		}
		this.tourStep++;
		this.showTourTab();
		EditorSession.playClick();
		for (Button button : this.tourButtons) {
			this.removeWidget(button);
		}
		this.tourButtons.clear();
		this.initTourButtons();
	}

	private void endTour() {
		this.tourStep = -1;
		this.config.seenTour = true;
		this.config.save();
		for (Button button : this.tourButtons) {
			this.removeWidget(button);
		}
		this.tourButtons.clear();
	}

	/** The area each tour step points at: x, y, w, h. */
	private int[] tourTarget() {
		int y0 = this.top + this.contentTop;
		return switch (this.tourStep) {
			case 0 -> new int[]{this.previewX, this.previewY, this.previewW, CONTENT_H};
			case 1 -> new int[]{this.poseX, y0, POSE_W, 42};
			case 2 -> new int[]{this.poseX, y0 + 46, POSE_W, 64};
			case 3 -> new int[]{this.standX, y0, this.standW, CONTENT_H};
			default -> new int[]{this.poseX, y0 + 136, POSE_W, 20};
		};
	}

	/** The speech bubble next to the target: x, y, w, h. */
	private int[] tourBubble() {
		int[] t = this.tourTarget();
		int w = Math.min(170, this.width - 8);
		// Size the bubble to its text: title row, wrapped body, button row.
		int bodyLines = this.font.split(Component.translatable("gui.aeternum-armoreditor.tour." + this.tourStep + ".body"), w - 12).size();
		int h = 18 + bodyLines * 9 + 28;
		int x = Mth.clamp(t[0] + t[2] / 2 - w / 2, 4, Math.max(4, this.width - w - 4));
		int y = t[1] + t[3] + 6;
		if (y + h > this.height - 4) {
			y = t[1] - h - 6;
		}
		if (y < 4) {
			// No room above or below: sit beside the target, or failing that over its lower edge.
			y = Mth.clamp(t[1], 4, Math.max(4, this.height - h - 4));
			if (t[0] + t[2] + 6 + w <= this.width - 4) {
				x = t[0] + t[2] + 6;
			} else if (t[0] - w - 6 >= 4) {
				x = t[0] - w - 6;
			} else {
				y = Math.max(4, this.height - h - 4);
			}
		}
		return new int[]{x, y, w, h};
	}

	private void drawTour(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		g.nextStratum();
		int[] t = this.tourTarget();
		int dim = 0xB0000000;
		g.fill(0, 0, this.width, t[1] - 2, dim);
		g.fill(0, t[1] + t[3] + 2, this.width, this.height, dim);
		g.fill(0, t[1] - 2, t[0] - 2, t[1] + t[3] + 2, dim);
		g.fill(t[0] + t[2] + 2, t[1] - 2, this.width, t[1] + t[3] + 2, dim);
		g.outline(t[0] - 2, t[1] - 2, t[2] + 4, t[3] + 4, UiDraw.ACCENT);

		int[] b = this.tourBubble();
		UiDraw.panel(g, b[0], b[1], b[2], b[3]);
		g.text(this.font, Component.translatable("gui.aeternum-armoreditor.tour." + this.tourStep + ".title"), b[0] + 6, b[1] + 6, UiDraw.TEXT_DARK, false);
		g.text(this.font, (this.tourStep + 1) + "/" + TOUR_STEPS, b[0] + b[2] - 6 - this.font.width("0/0"), b[1] + 6, UiDraw.TEXT_MUTED, false);
		g.textWithWordWrap(this.font, Component.translatable("gui.aeternum-armoreditor.tour." + this.tourStep + ".body"),
				b[0] + 6, b[1] + 18, b[2] - 12, UiDraw.TEXT_DARK, false);
		for (Button button : this.tourButtons) {
			button.extractRenderState(g, mouseX, mouseY, a);
		}
	}

	// ------------------------------------------------------------------ rendering

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		UiDraw.panel(graphics, this.left, this.top, this.panelW, this.panelH);

		Component standName = this.session.stand.hasCustomName() ? this.session.stand.getCustomName() : this.title;
		int titleWidth = this.docked() ? this.panelW - 2 * PAD - 88 : PREVIEW_W;
		if (!this.hintInHeader()) {
			graphics.text(this.font, this.font.substrByWidth(standName, titleWidth).getString(), this.left + PAD, this.top + 7, UiDraw.TEXT_DARK, false);
		}
		if (!this.docked()) {
			graphics.text(this.font, Component.translatable("gui.aeternum-armoreditor.section.pose"), this.poseX, this.top + 7, UiDraw.TEXT_DARK, false);
			graphics.text(this.font, Component.translatable("gui.aeternum-armoreditor.section.stand"), this.standX, this.top + 7, UiDraw.TEXT_DARK, false);
			int y0 = this.top + this.contentTop;
			UiDraw.divider(graphics, this.poseX - PAD / 2 - 1, y0, y0 + CONTENT_H);
			UiDraw.divider(graphics, this.standX - PAD / 2 - 1, y0, y0 + CONTENT_H);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		if (this.previewShown()) {
			this.drawPreview(graphics, mouseX, mouseY);
		}
		super.extractRenderState(graphics, mouseX, mouseY, a);
		if (this.popup != null) {
			this.popup.extract(graphics, mouseX, mouseY, a);
		}
		this.hints.setContext(this.hintContext(mouseX, mouseY));
		if (this.hintInHeader()) {
			// No room around the compact panel (smallest screens): the tip replaces the title in the header.
			this.hints.extractInline(graphics, this.font, this.left + PAD, this.top + 7, this.panelW - 2 * PAD - 88, mouseX, mouseY);
		} else {
			this.hints.extract(graphics, this.font, this.left, this.top, this.panelW, this.panelH, this.width, this.height, mouseX, mouseY);
		}
		this.drawLimitFlash(graphics);
		if (this.tourStep >= 0) {
			this.drawTour(graphics, mouseX, mouseY, a);
		}
	}

	/** Tints the move button that hit the limit red, fading out. */
	private void drawLimitFlash(GuiGraphicsExtractor graphics) {
		if (this.flashDir < 0) {
			return;
		}
		long age = Util.getMillis() - this.flashStart;
		Button button = this.moveButtons[this.flashDir];
		if (age > 700L || button == null || !button.visible) {
			if (age > 700L) {
				this.flashDir = -1;
			}
			return;
		}
		int alpha = (int) (0xA0 * (1.0F - age / 700.0F));
		graphics.fill(button.getX(), button.getY(), button.getX() + button.getWidth(), button.getY() + button.getHeight(), ARGB.color(alpha, 0xFF3030));
	}

	private void drawPreview(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		int x0 = this.previewX;
		int y0 = this.previewY;
		int x1 = x0 + this.previewW;
		int y1 = y0 + PREVIEW_H;
		UiDraw.View view = this.previewView();

		UiDraw.inset(graphics, x0, y0, x1, y1, false);
		if (this.previewFrame().homeVisible()) {
			UiDraw.floor(graphics, (x0 + x1) / 2, view.floorY(), 34);
		}
		if (Math.abs(this.state.offsetY) > 0.001F) {
			UiDraw.homeMarker(graphics, this.previewFrame(), x0, x1, y0, y1);
		}
		UiDraw.stand(graphics, this.session.stand, this.state, this.standView(), 0.0F);

		// Highlight the selected part (and the one under the mouse) over the 3D view.
		graphics.nextStratum();
		float scale = this.state.small ? 0.5F : 1.0F;
		Part hovered = this.drag == DragMode.NONE && this.tourStep < 0 ? this.partUnderMouse(mouseX, mouseY) : null;
		if (hovered != null && hovered != this.config.selectedPart) {
			this.drawSegment(graphics, PartPicker.project(hovered, this.state, this.standView(), scale), 0xC0FFFFFF);
		}
		if (this.state.showArms || (this.config.selectedPart != Part.LEFT_ARM && this.config.selectedPart != Part.RIGHT_ARM)) {
			this.drawSegment(graphics, PartPicker.project(this.config.selectedPart, this.state, this.standView(), scale), UiDraw.ACCENT);
		}

		graphics.text(this.font, partName(this.config.selectedPart), x0 + 4, y0 + 4, UiDraw.ACCENT, true);
		if (this.config.symmetry) {
			graphics.text(this.font, "↔", x1 - 10, y0 + 4, UiDraw.ACCENT, true);
		}
		// How far the stand was moved from where it was placed.
		if (Math.abs(this.state.offsetX) + Math.abs(this.state.offsetY) + Math.abs(this.state.offsetZ) > 0.001F) {
			String moved = "↕ " + EditorController.formatOffset(this.state.offsetY);
			if (Math.abs(this.state.offsetX) + Math.abs(this.state.offsetZ) > 0.001F) {
				moved += "  ↔ " + EditorController.formatBlocks((float) Math.hypot(this.state.offsetX, this.state.offsetZ));
			}
			graphics.text(this.font, moved, x0 + 4, y1 - 11, 0xFFB8C4D0, true);
		}
		// A small "?" in the corner explains the mouse controls.
		boolean helpHover = mouseX >= x1 - 12 && mouseX < x1 - 1 && mouseY >= y1 - 12 && mouseY < y1 - 1;
		graphics.text(this.font, "?", x1 - 9, y1 - 11, helpHover ? 0xFFFFFFFF : 0xFF8A8F98, false);
		if (helpHover) {
			graphics.setComponentTooltipForNextFrame(this.font, List.of(
					Component.translatable("gui.aeternum-armoreditor.preview.pick"),
					Component.translatable("gui.aeternum-armoreditor.preview.spin").withStyle(ChatFormatting.GRAY),
					Component.translatable("gui.aeternum-armoreditor.preview.pose").withStyle(ChatFormatting.GRAY),
					Component.translatable("gui.aeternum-armoreditor.preview.zoom").withStyle(ChatFormatting.GRAY)
			), mouseX, mouseY);
		} else if (hovered != null && this.tourStep < 0) {
			graphics.setTooltipForNextFrame(Component.translatable("gui.aeternum-armoreditor.preview.select", partName(hovered)), mouseX, mouseY);
		}
	}

	/** A dotted line along a projected limb, clipped to the preview box. */
	private void drawSegment(GuiGraphicsExtractor graphics, PartPicker.Segment segment, int color) {
		Vector2f a = segment.from();
		Vector2f b = segment.to();
		float length = a.distance(b);
		int steps = Math.max(1, (int) (length / 3.0F));
		int x0 = this.previewX + 1;
		int y0 = this.previewY + 1;
		int x1 = x0 + this.previewW - 2;
		int y1 = y0 + PREVIEW_H - 2;
		for (int i = 0; i <= steps; i++) {
			float t = i / (float) steps;
			int x = Math.round(a.x + (b.x - a.x) * t);
			int y = Math.round(a.y + (b.y - a.y) * t);
			if (x > x0 && x < x1 - 2 && y > y0 && y < y1 - 2) {
				graphics.fill(x, y, x + 2, y + 2, color);
			}
		}
	}

}
