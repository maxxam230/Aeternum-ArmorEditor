package io.github.maxxam230.aeternum_armoreditor.gametest;

import io.github.maxxam230.aeternum_armoreditor.client.ClientConfig;
import io.github.maxxam230.aeternum_armoreditor.client.EditorSession;
import io.github.maxxam230.aeternum_armoreditor.client.screen.LibraryModel;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;

import java.util.List;

public class ArmorEditorClientGameTest implements FabricClientGameTest {
	private static final int GROUP_PASS = 0;
	private int steps;
	private int failed;
	private TestSingleplayerContext sp;
	private ClientConfig.EditorStyle style = ClientConfig.EditorStyle.CLASSIC;
	private String sty = "classic";
	private int gs = 2;
	private Snap home;

	interface Body {
		void run() throws Exception;
	}

	private static void log(String s) {
		System.out.println("[GT] " + s);
	}

	static String T(String key) {
		return Component.translatable("gui.aeternum-armoreditor." + key).getString();
	}

	private String shotName(String area, String what) {
		return area + "_" + this.sty + "_gs" + this.gs + "_" + what;
	}

	private void shot(ClientGameTestContext c, String area, String what) {
		c.runOnClient(mc -> mc.gui.toastManager().clear());
		c.waitTicks(1);
		c.takeScreenshot(this.shotName(area, what));
	}

	/** Runs one step; a failure is logged, screenshotted and the editor is re-established. */
	private void step(ClientGameTestContext c, String name, Body body) {
		this.steps++;
		try {
			body.run();
			log("PASS " + name);
		} catch (Throwable t) {
			this.failed++;
			log("FAIL " + name + " :: " + t);
			try {
				c.takeScreenshot("FAIL_" + name.replace(' ', '-'));
			} catch (Throwable ignored) {
			}
			try {
				this.ensureEditor(c);
			} catch (Throwable t2) {
				log("recover failed: " + t2);
			}
		}
	}

	private static boolean isEditor(String n) {
		return n.equals("ArmorStandEditorScreen") || n.equals("ModernEditorScreen");
	}

	private void esc(ClientGameTestContext c) {
		c.getInput().pressKey(InputConstants.KEY_ESCAPE);
		c.waitTicks(4);
	}

	private void ensureEditor(ClientGameTestContext c) {
		for (int i = 0; i < 6; i++) {
			String n = Gt.screenName(c);
			if (isEditor(n)) {
				boolean modern = n.equals("ModernEditorScreen");
				if (modern != (this.style == ClientConfig.EditorStyle.MODERN)) {
					this.esc(c);
					continue;
				}
				return;
			}
			if (n.equals("null")) {
				Gt.style(c, this.style);
				this.openEditor(c);
			} else {
				this.esc(c);
			}
		}
		throw new RuntimeException("could not get the editor open, screen=" + Gt.screenName(c));
	}

	private void resetStand(ClientGameTestContext c) {
		Snap now = this.stand();
		if (this.home == null || now == null) return;
		if (Math.abs(now.y() - this.home.y()) > 0.001 || Math.abs(now.x() - this.home.x()) > 0.001 || Math.abs(now.z() - this.home.z()) > 0.001 || now.noGravity() != this.home.noGravity() || !now.poses().equals(this.home.poses())) {
			log("RESET stand from " + now.x() + "," + now.y() + "," + now.z() + " ng=" + now.noGravity());
			this.sp.getServer().runOnServer(s -> {
				for (var level : s.getAllLevels()) {
					for (ArmorStand a : level.getEntitiesOfClass(ArmorStand.class, new AABB(-30, -70, -30, 30, 300, 30))) {
						a.setNoGravity(this.home.noGravity());
						a.setHeadPose(ArmorStand.DEFAULT_HEAD_POSE);
						a.setBodyPose(ArmorStand.DEFAULT_BODY_POSE);
						a.setLeftArmPose(ArmorStand.DEFAULT_LEFT_ARM_POSE);
						a.setRightArmPose(ArmorStand.DEFAULT_RIGHT_ARM_POSE);
						a.setLeftLegPose(ArmorStand.DEFAULT_LEFT_LEG_POSE);
						a.setRightLegPose(ArmorStand.DEFAULT_RIGHT_LEG_POSE);
						a.teleportTo(this.home.x(), this.home.y(), this.home.z());
					}
				}
			});
			c.waitTicks(5);
		}
	}

	private void openEditor(ClientGameTestContext c) {
		this.resetStand(c);
		this.sp.getServer().runCommand("tp @p 0.5 ~ 0.5 0 20");
		c.waitTicks(3);
		c.getInput().holdKey(o -> o.keyShift);
		c.waitTicks(3);
		c.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		c.waitTicks(12);
		c.getInput().releaseKey(o -> o.keyShift);
		c.waitTicks(2);
		if (!isEditor(Gt.screenName(c))) {
			throw new RuntimeException("editor did not open, screen=" + Gt.screenName(c));
		}
	}

	private void closeEditor(ClientGameTestContext c) {
		for (int i = 0; i < 4 && !Gt.screenName(c).equals("null"); i++) {
			this.esc(c);
		}
	}

	// ------------------------------------------------------------------ server state

	record Snap(double x, double y, double z, String poses, String items, boolean noGravity) {
	}

	private Snap stand() {
		return this.sp.getServer().computeOnServer(s -> {
			for (var level : s.getAllLevels()) {
				List<ArmorStand> list = level.getEntitiesOfClass(ArmorStand.class, new AABB(-30, -70, -30, 30, 300, 30));
				if (!list.isEmpty()) {
					ArmorStand a = list.get(0);
					StringBuilder items = new StringBuilder();
					for (EquipmentSlot slot : EquipmentSlot.values()) {
						if (slot == EquipmentSlot.BODY || slot == EquipmentSlot.SADDLE) continue;
						items.append(slot.getName()).append('=').append(a.getItemBySlot(slot)).append(';');
					}
					String poses = a.getHeadPose() + "|" + a.getBodyPose() + "|" + a.getLeftArmPose() + "|" + a.getRightArmPose()
							+ "|" + a.getLeftLegPose() + "|" + a.getRightLegPose();
					return new Snap(a.getX(), a.getY(), a.getZ(), poses, items.toString(), a.isNoGravity());
				}
			}
			return null;
		});
	}

	private String inventory() {
		return this.sp.getServer().computeOnServer(s -> {
			var p = s.getPlayerList().getPlayers().get(0);
			StringBuilder sb = new StringBuilder();
			for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
				var st = p.getInventory().getItem(i);
				if (!st.isEmpty()) sb.append(i).append(':').append(st).append(';');
			}
			return sb.toString();
		});
	}

	private boolean locked(ClientGameTestContext c) {
		return c.computeOnClient(mc -> EditorSession.active() != null && EditorSession.active().state.itemsLocked);
	}

	// ------------------------------------------------------------------ the test

	@Override
	public void runTest(ClientGameTestContext c) {
		c.runOnClient(mc -> {
			ClientConfig cfg = ClientConfig.get();
			cfg.animations = false;
			cfg.seenTour = true;
			cfg.showHint = false;
			cfg.editorStyle = ClientConfig.EditorStyle.CLASSIC;
		});
		boolean only = System.getenv("GT_ONLY") != null;
		if (!only) this.titleScreenAndModMenu(c);

		try (TestSingleplayerContext single = c.worldBuilder().create()) {
			this.sp = single;
			single.getServer().runCommand("gamemode creative @p");
			single.getServer().runCommand("time set noon");
			single.getServer().runCommand("tp @p 0.5 ~ 0.5 0 20");
			c.waitTicks(10);
			single.getServer().runCommand("execute as @p at @p run summon armor_stand ~ ~ ~2 {ShowArms:1b,equipment:{head:{id:\"minecraft:iron_helmet\",count:1},chest:{id:\"minecraft:iron_chestplate\",count:1},legs:{id:\"minecraft:iron_leggings\",count:1},feet:{id:\"minecraft:iron_boots\",count:1},mainhand:{id:\"minecraft:iron_sword\",count:1}}}");
			single.getServer().runCommand("item replace entity @p inventory.0 with minecraft:golden_sword");
			single.getServer().runCommand("item replace entity @p inventory.1 with minecraft:golden_helmet");
			single.getServer().runCommand("item replace entity @p inventory.2 with minecraft:apple 16");
			single.getServer().runCommand("item replace entity @p inventory.3 with minecraft:golden_apple 4");
			single.getServer().runCommand("item replace entity @p inventory.4 with minecraft:golden_boots");
			c.waitTicks(10);
			this.home = this.stand();
			log("HOME " + this.home);

			if (only) {
				single.getServer().runCommand("item replace entity @p inventory.5 with minecraft:iron_leggings");
				single.getServer().runCommand("item replace entity @p inventory.6 with minecraft:stone 8");
				single.getServer().runCommand("item replace entity @p inventory.7 with minecraft:diamond_chestplate");
				c.waitTicks(5);
				for (var st : new ClientConfig.EditorStyle[]{ClientConfig.EditorStyle.MODERN, ClientConfig.EditorStyle.CLASSIC}) {
					this.style = st;
					this.sty = st == ClientConfig.EditorStyle.CLASSIC ? "classic" : "modern";
					Gt.style(c, st);
					this.gs = 2;
					Gt.setScale(c, 2);
					this.step(c, "q1-keys " + this.sty, () -> this.q1Keys(c));
					this.step(c, "q23-sliders " + this.sty, () -> this.q23Sliders(c));
					this.step(c, "q4-labels " + this.sty, () -> this.q4Labels(c));
					this.step(c, "q5-equipment " + this.sty, () -> this.q5Equipment(c));
					this.step(c, "q6-limit " + this.sty, () -> this.q6Limit(c));
					this.step(c, "q7-offsets " + this.sty, () -> this.q7Offsets(c));
				}
				for (var st : new ClientConfig.EditorStyle[]{ClientConfig.EditorStyle.MODERN, ClientConfig.EditorStyle.CLASSIC}) {
					this.style = st;
					this.sty = st == ClientConfig.EditorStyle.CLASSIC ? "classic" : "modern";
					Gt.style(c, st);
					for (int[] wh : new int[][]{{640, 480}, {666, 500}}) {
						c.getInput().resizeWindow(wh[0], wh[1]);
						c.waitTicks(5);
						this.gs = 2;
						Gt.guiScale(c, 2);
						c.waitTicks(3);
						String tag = (wh[0] / 2) + "x" + (wh[1] / 2);
						this.step(c, "q8-small " + this.sty + " " + tag, () -> this.q8Small(c, tag));
					}
					c.getInput().resizeWindow(854, 480);
					c.waitTicks(5);
					Gt.setScale(c, 2);
					if (st == ClientConfig.EditorStyle.CLASSIC) this.step(c, "q9-dblclick classic", () -> this.q9Dbl(c));
				}
				log("SUMMARY(only) steps=" + this.steps + " failed=" + this.failed);
				return;
			}
			for (var st : new ClientConfig.EditorStyle[]{ClientConfig.EditorStyle.CLASSIC, ClientConfig.EditorStyle.MODERN}) {
				this.style = st;
				this.sty = st == ClientConfig.EditorStyle.CLASSIC ? "classic" : "modern";
				Gt.style(c, st);
				for (int scale : new int[]{2, 3, 4}) {
					this.gs = scale;
					Gt.setScale(c, scale);
					this.suite(c, scale == 2);
				}
			}
			// Behaviour with real state, in both styles.
			for (var st : new ClientConfig.EditorStyle[]{ClientConfig.EditorStyle.CLASSIC, ClientConfig.EditorStyle.MODERN}) {
				this.style = st;
				this.sty = st == ClientConfig.EditorStyle.CLASSIC ? "classic" : "modern";
				Gt.style(c, st);
				this.gs = 2;
				Gt.setScale(c, 2);
				this.undoSingle(c);
				this.behaviour(c);
			}
			// Other GUI scales and a small window.
			for (var st : new ClientConfig.EditorStyle[]{ClientConfig.EditorStyle.CLASSIC, ClientConfig.EditorStyle.MODERN}) {
				this.style = st;
				this.sty = st == ClientConfig.EditorStyle.CLASSIC ? "classic" : "modern";
				Gt.style(c, st);
				for (int scale : new int[]{1, 4}) {
					this.gs = scale;
					Gt.setScale(c, scale);
					this.mainAndLibrary(c, "scale");
				}
				c.getInput().resizeWindow(320, 240);
				c.waitTicks(5);
				for (int scale : new int[]{1}) {
					this.gs = scale;
					Gt.setScale(c, scale);
					this.mainAndLibrary(c, "win320x240");
				}
				c.getInput().resizeWindow(854, 480);
				c.waitTicks(5);
			}
			this.closeEditor(c);
		}
		log("SUMMARY steps=" + this.steps + " failed=" + this.failed);
	}

	// ------------------------------------------------------------------ title screen / ModMenu

	private void titleScreenAndModMenu(ClientGameTestContext c) {
		this.step(c, "titlescreen", () -> {
			c.waitForScreen(net.minecraft.client.gui.screens.TitleScreen.class);
			c.waitTicks(10);
			c.takeScreenshot("menu_title");
			log("TITLE " + Gt.dump(c));
		});
		for (var st : new ClientConfig.EditorStyle[]{ClientConfig.EditorStyle.CLASSIC, ClientConfig.EditorStyle.MODERN}) {
			this.sty = st == ClientConfig.EditorStyle.CLASSIC ? "classic" : "modern";
			Gt.style(c, st);
			for (int scale : new int[]{1, 2, 3, 4}) {
				this.gs = scale;
				this.step(c, "modmenu-config " + this.sty + " gs" + scale, () -> {
					Gt.setScale(c, scale);
					c.waitForScreen(net.minecraft.client.gui.screens.TitleScreen.class);
					if (scale == 2 && st == ClientConfig.EditorStyle.CLASSIC) {
						Gt.clickLabel(c, "Mods");
						c.waitTicks(10);
						log("MODS SCREEN " + Gt.screenName(c));
						this.shot(c, "modmenu", "modlist");
						c.getInput().pressKey(InputConstants.KEY_ESCAPE);
						c.waitTicks(5);
					}
					c.setScreen(() -> new io.github.maxxam230.aeternum_armoreditor.client.screen.ModConfigScreen(c.computeOnClient(mc -> mc.gui.screen())));
					c.waitTicks(8);
					log("CONFIG " + Gt.screenName(c));
					this.shot(c, "modmenu", "config-title");
					Gt.style(c, st);
					Gt.scrollMid(c, -30);
					c.waitTicks(5);
					this.shot(c, "modmenu", "config-title-scrolled");
					Gt.scrollMid(c, -30);
					c.waitTicks(5);
					this.shot(c, "modmenu", "config-title-scrolled2");
					this.esc(c);
					if (!Gt.screenName(c).equals("TitleScreen")) {
						throw new RuntimeException("config did not return to title, screen=" + Gt.screenName(c));
					}
				});
			}
		}
	}

	// ------------------------------------------------------------------ per style/scale suite

	private void suite(ClientGameTestContext c, boolean extras) {
		this.step(c, "open-editor " + this.sty + " gs" + this.gs, () -> {
			this.closeEditor(c);
			this.openEditor(c);
			String n = Gt.screenName(c);
			String want = this.style == ClientConfig.EditorStyle.CLASSIC ? "ArmorStandEditorScreen" : "ModernEditorScreen";
			if (!n.equals(want)) throw new RuntimeException("expected " + want + " got " + n);
			if (this.sty.equals("classic")) log("DUMP " + Gt.dump(c));
			this.shot(c, "editor", "main");
		});
		this.step(c, "parts " + this.sty + " gs" + this.gs, () -> {
			this.ensureEditor(c);
			c.getInput().pressKey(InputConstants.KEY_1);
			c.waitTicks(4);
			this.shot(c, "editor", "part-head");
			c.getInput().pressKey(InputConstants.KEY_4);
			c.waitTicks(4);
			this.shot(c, "editor", "part-rightarm");
			c.getInput().pressKey(InputConstants.KEY_3);
			c.waitTicks(4);
			this.shot(c, "editor", "part-leftarm");
		});
		this.step(c, "tabs " + this.sty + " gs" + this.gs, () -> {
			this.ensureEditor(c);
			if (this.style == ClientConfig.EditorStyle.CLASSIC) {
				for (String t : new String[]{"Preview", "Stand", "Pose"}) {
					Gt.clickLabel(c, t);
					c.waitTicks(3);
					this.shot(c, "editor", "tab-" + t.toLowerCase());
				}
			} else {
				for (String t : new String[]{"stand", "move", "items", "pose"}) {
					Mod.tab(c, t);
					this.shot(c, "editor", "tab-" + t);
				}
			}
		});
		if (this.style == ClientConfig.EditorStyle.CLASSIC) {
			this.step(c, "more-menu " + this.sty + " gs" + this.gs, () -> {
				this.ensureEditor(c);
				Gt.clickLabel(c, "Pose");
				if (!Gt.clickLabel(c, "⋯")) throw new RuntimeException("no ⋯ button");
				c.waitTicks(4);
				this.shot(c, "editor", "more-menu");
				this.esc(c);
				this.ensureEditor(c);
			});
		}
		this.step(c, "library " + this.sty + " gs" + this.gs, () -> this.library(c));
		this.step(c, "guide " + this.sty + " gs" + this.gs, () -> {
			this.ensureEditor(c);
			if (this.style == ClientConfig.EditorStyle.CLASSIC) Gt.clickLabel(c, "?");
			else Mod.tool(c, "?");
			c.waitTicks(5);
			if (!Gt.screenName(c).equals("GuideScreen")) throw new RuntimeException("guide not open: " + Gt.screenName(c));
			this.shot(c, "guide", "start");
			Gt.scrollMid(c, -10);
			c.waitTicks(3);
			this.shot(c, "guide", "scrolled");
			this.esc(c);
			this.ensureEditor(c);
		});
		this.step(c, "save-screen " + this.sty + " gs" + this.gs, () -> {
			this.ensureEditor(c);
			if (this.style == ClientConfig.EditorStyle.CLASSIC) {
				Gt.clickLabel(c, "Pose");
				if (!Gt.clickLabel(c, "Save")) throw new RuntimeException("no Save");
			} else {
				Mod.tab(c, "library");
				Mod.clickNode(c, "library", T("modern.save_pose"));
			}
			c.waitTicks(5);
			if (!Gt.screenName(c).equals("SavePresetScreen")) throw new RuntimeException("save not open: " + Gt.screenName(c));
			this.shot(c, "save", "screen");
			this.esc(c);
			this.ensureEditor(c);
		});
		this.step(c, "settings " + this.sty + " gs" + this.gs, () -> {
			this.ensureEditor(c);
			if (this.style == ClientConfig.EditorStyle.CLASSIC) Gt.clickLabel(c, "⚙");
			else Mod.tool(c, "⚙");
			c.waitTicks(5);
			if (!Gt.screenName(c).equals("ClientSettingsScreen")) throw new RuntimeException("settings not open: " + Gt.screenName(c));
			this.shot(c, "settings", "screen");
			Gt.scrollMid(c, -10);
			c.waitTicks(3);
			this.shot(c, "settings", "scrolled");
			this.esc(c);
			this.ensureEditor(c);
		});
		this.step(c, "equipment+lock " + this.sty + " gs" + this.gs, () -> {
			this.ensureEditor(c);
			if (this.style == ClientConfig.EditorStyle.CLASSIC) {
				Gt.clickLabel(c, "Stand");
				if (!Gt.clickLabel(c, "Gear…")) throw new RuntimeException("no Gear… button");
			} else {
				Mod.tab(c, "items");
				Mod.clickNode(c, "items", T("modern.open_equipment"));
			}
			c.waitTicks(10);
			log("EQUIP screen=" + Gt.screenName(c));
			this.shot(c, "equipment", "menu");
			if (!Gt.screenName(c).equals("StandEquipmentScreen")) throw new RuntimeException("equipment not open: " + Gt.screenName(c));
			log("EQUIP DUMP " + Gt.dump(c));
			if (extras || true) {
				Gt.clickLabel(c, "Lock items");
				c.waitTicks(4);
				this.shot(c, "equipment", "lock-on");
				log("LOCKED(client state)=" + this.locked(c));
			}
			this.esc(c);
			c.waitTicks(5);
			this.ensureEditor(c);
			// The padlock check: back in the editor, with items locked.
			if (this.style == ClientConfig.EditorStyle.CLASSIC) {
				Gt.clickLabel(c, "Preview");
				c.waitTicks(3);
				this.shot(c, "locked", "preview-tab");
				Gt.clickLabel(c, "Stand");
				c.waitTicks(3);
				this.shot(c, "locked", "stand-tab");
			} else {
				Mod.tab(c, "items");
				c.waitTicks(3);
				this.shot(c, "locked", "items-tab");
				Mod.tab(c, "pose");
				this.shot(c, "locked", "pose-tab");
			}
			// Unlock again so later tests are not affected.
			if (this.style == ClientConfig.EditorStyle.MODERN) {
				Mod.tab(c, "items");
				Mod.clickNode(c, "items", T("lock_items"));
				c.waitTicks(3);
				this.shot(c, "locked", "items-tab-unlocked");
			} else {
				Gt.clickLabel(c, "Gear…");
				c.waitTicks(10);
				Gt.clickLabel(c, "Lock items");
				c.waitTicks(4);
				this.shot(c, "equipment", "lock-off");
				this.esc(c);
				this.ensureEditor(c);
			}
			log("LOCKED after unlock(client)=" + this.locked(c));
		});
		this.step(c, "close " + this.sty + " gs" + this.gs, () -> this.closeEditor(c));
	}

	// ------------------------------------------------------------------ library flow

	private void chk(String name, boolean ok) {
		log("CHK " + name + " " + (ok ? "PASS" : "FAIL"));
	}

	private String pickerItems(ClientGameTestContext c) {
		return c.computeOnClient(mc -> {
			Object p = Refl.get(mc.gui.screen(), "picker");
			if (p == null) return "<none>";
			StringBuilder sb = new StringBuilder("x=" + Refl.i(p, "x") + " y=" + Refl.i(p, "y") + " [");
			for (Object o : (List<?>) Refl.get(p, "items")) {
				var st = (net.minecraft.world.item.ItemStack) o;
				sb.append(st.isEmpty() ? "EMPTY" : st.getHoverName().getString()).append(", ");
			}
			return sb.append("]").toString();
		});
	}

	private String toasts(ClientGameTestContext c) {
		if (this.style == ClientConfig.EditorStyle.CLASSIC) return "<classic: no toasts>";
		return c.computeOnClient(mc -> {
			StringBuilder sb = new StringBuilder();
			for (Object t : (List<?>) Refl.get(mc.gui.screen(), "toasts")) sb.append(Refl.get(t, "text")).append('|');
			return sb.toString();
		});
	}

	private String gear(ClientGameTestContext c) {
		return c.computeOnClient(mc -> {
			StringBuilder sb = new StringBuilder();
			for (var st : LibraryModel.PREVIEW_GEAR) sb.append(st.isEmpty() ? "-" : st.getItem().toString().replace("minecraft:", "")).append(',');
			return sb.toString();
		});
	}

	private void keyDirect(ClientGameTestContext c, int key, int mods) {
		c.runOnClient(mc -> mc.gui.screen().keyPressed(new net.minecraft.client.input.KeyEvent(key, 0, mods)));
		c.waitTicks(6);
	}

	private void lockChecks(ClientGameTestContext c) {
		boolean classic = this.style == ClientConfig.EditorStyle.CLASSIC;
		this.closeEditor(c);
		this.openEditor(c);
		if (classic) {
			Gt.clickLabel(c, "Stand");
			Gt.clickLabel(c, "Gear…");
			c.waitTicks(10);
			Gt.clickLabel(c, "Lock items");
			c.waitTicks(3);
			this.esc(c);
			this.ensureEditor(c);
			Gt.clickLabel(c, "Preview");
		} else {
			Mod.tab(c, "items");
			Mod.clickNode(c, "items", T("lock_items"));
		}
		c.waitTicks(6);
		log("LOCK locked=" + this.locked(c));
		this.shot(c, "lock", "editor-row");
		if (!classic) {
			double[] p = Mod.node(c, "items", T("modern.open_equipment"));
			Gt.hover(c, 264, 62);
			c.waitTicks(10);
			this.shot(c, "lock", "modern-slot-hover-a");
			Gt.hover(c, 345, 62);
			c.waitTicks(10);
			this.shot(c, "lock", "modern-slot-hover-b");
		}
		if (classic) {
			Gt.clickLabel(c, "Stand");
			Gt.clickLabel(c, "Gear…");
		} else {
			Mod.clickNode(c, "items", T("modern.open_equipment"));
		}
		c.waitTicks(25);
		log("LOCK menu screen=" + Gt.screenName(c));
		this.shot(c, "lock", "equipment-menu");
		this.esc(c);
		this.ensureEditor(c);
		if (classic) {
			Gt.clickLabel(c, "Stand");
			Gt.clickLabel(c, "Gear…");
			c.waitTicks(10);
			Gt.clickLabel(c, "Lock items");
			c.waitTicks(3);
			this.esc(c);
		} else {
			Mod.clickNode(c, "items", T("lock_items"));
		}
		this.ensureEditor(c);
		log("LOCK unlocked=" + !this.locked(c));
	}

	private double dy(Snap start) {
		return this.stand().y() - start.y();
	}

	private void ctrlKey(ClientGameTestContext c, int key, boolean shift) {
		c.getInput().holdControl();
		if (shift) c.getInput().holdShift();
		c.getInput().pressKey(key);
		if (shift) c.getInput().releaseShift();
		c.getInput().releaseControl();
		c.waitTicks(8);
	}

	private void undoChecks(ClientGameTestContext c) {
		boolean classic = this.style == ClientConfig.EditorStyle.CLASSIC;
		this.closeEditor(c);
		this.openEditor(c);
		if (classic) Gt.clickLabel(c, "Stand"); else Mod.tab(c, "move");
		c.waitTicks(3);
		Snap start = this.stand();
		int real = 0;
		c.getInput().holdShift();
		double prev = 0;
		for (int i = 0; i < 20; i++) {
			if (classic) Gt.clickLabel(c, "▲"); else this.modernUp(c);
			c.waitTicks(3);
			double d = this.dy(start);
			if (Math.abs(d - prev) > 1e-6) real++;
			prev = d;
		}
		c.waitTicks(8);
		c.getInput().releaseShift();
		log("UNDO20 dy after 20 ups=" + this.dy(start) + " real moves=" + real);
		this.shot(c, "undo20", "after-20-ups");
		int n = 0;
		for (int i = 0; i < 30 && this.dy(start) > 0.001; i++) {
			if (classic) Gt.clickLabel(c, "Undo"); else Mod.tool(c, "↶");
			n++;
			c.waitTicks(5);
			log("UNDO20 undo#" + n + " dy=" + this.dy(start));
		}
		log("UNDO20 undos to reach 0 = " + n + " (real moves " + real + ")");
		for (int i = 0; i < 3; i++) {
			if (classic) Gt.clickLabel(c, "▲"); else this.modernUp(c);
			c.waitTicks(5);
		}
		log("KEYS base dy=" + this.dy(start));
		this.ctrlKey(c, InputConstants.KEY_Z, false);
		log("KEYS A Ctrl+Z held dy=" + this.dy(start));
		this.ctrlKey(c, InputConstants.KEY_Y, false);
		log("KEYS A Ctrl+Y held dy=" + this.dy(start));
		this.ctrlKey(c, InputConstants.KEY_Z, false);
		double au = this.dy(start);
		this.ctrlKey(c, InputConstants.KEY_Z, true);
		log("KEYS A Ctrl+Shift+Z held: before=" + au + " after=" + this.dy(start));
		this.keyDirect(c, InputConstants.KEY_Z, 192);
		log("KEYS B direct Ctrl+Z dy=" + this.dy(start));
		this.keyDirect(c, InputConstants.KEY_Y, 192);
		log("KEYS B direct Ctrl+Y dy=" + this.dy(start));
		this.keyDirect(c, InputConstants.KEY_Z, 192);
		double b = this.dy(start);
		this.keyDirect(c, InputConstants.KEY_Z, 192 | 3);
		log("KEYS B direct Ctrl+Shift+Z before=" + b + " after=" + this.dy(start));
		double cc = this.dy(start);
		c.getInput().pressKey(InputConstants.KEY_Z);
		c.waitTicks(8);
		log("KEYS C plain Z before=" + cc + " after=" + this.dy(start));
		this.shot(c, "undo20", "after-keys");
	}

	private void pickerQuick(ClientGameTestContext c, String tag) {
		boolean classic = this.style == ClientConfig.EditorStyle.CLASSIC;
		String a = "pq-" + tag;
		this.closeEditor(c);
		this.openEditor(c);
		this.ensureEditor(c);
		if (classic) {
			Gt.clickLabel(c, "Pose");
			Gt.clickLabel(c, "Pose Library…");
		} else {
			Mod.tab(c, "library");
		}
		c.waitTicks(8);
		String libScreen = Gt.screenName(c);
		double[][] s = new double[6][];
		for (int i = 0; i < 6; i++) s[i] = this.previewSlotCenter(c, classic, i);
		double[] s0 = s[0];
		double gearX = s0[0] + (classic ? 110 : 112);
		log("PQ " + this.sty + " " + tag + " screen=" + libScreen + " slot0=" + s0[0] + "," + s0[1] + " gear=" + this.gear(c));
		for (int i = 0; i < 6; i++) { Gt.right(c, s[i][0], s[i][1]); c.waitTicks(1); }
		Gt.hover(c, s0[0], s0[1]);
		c.waitTicks(10);
		this.shot(c, a, "slot-tooltip");
		Gt.left(c, s0[0], s0[1]);
		c.waitTicks(5);
		this.shot(c, a, "picker-head");
		this.chk(a + " slot0 opens picker", Mod.hasPicker(c));
		log("PQ HEAD " + this.pickerItems(c));
		double[] cell = Mod.pickerCell(c, 1);
		Gt.hover(c, cell[0], cell[1]);
		c.waitTicks(3);
		Gt.left(c, cell[0], cell[1]);
		c.waitTicks(6);
		this.shot(c, a, "head-picked");
		this.chk(a + " pick closes picker + sets slot", !Mod.hasPicker(c) && !this.gear(c).startsWith("-"));
		log("PQ gear after pick " + this.gear(c));
		Gt.left(c, s[1][0], s[1][1]);
		c.waitTicks(5);
		this.shot(c, a, "picker-chest");
		this.chk(a + " slot1 opens picker", Mod.hasPicker(c));
		log("PQ CHEST " + this.pickerItems(c));
		cell = Mod.pickerCell(c, 1);
		Gt.right(c, cell[0], cell[1]);
		c.waitTicks(4);
		this.chk(a + " right-click in picker closes", !Mod.hasPicker(c));
		this.shot(c, a, "picker-right-closed");
		Gt.left(c, s0[0], s0[1]);
		c.waitTicks(4);
		boolean o1 = Mod.hasPicker(c);
		Gt.left(c, s0[0], s0[1]);
		c.waitTicks(4);
		this.chk(a + " same slot again closes", o1 && !Mod.hasPicker(c));
		this.shot(c, a, "picker-same-slot-closed");
		Gt.left(c, s[2][0], s[2][1]);
		c.waitTicks(5);
		this.shot(c, a, "picker-legs");
		log("PQ LEGS " + this.pickerItems(c));
		this.esc(c);
		c.waitTicks(4);
		this.chk(a + " escape closes only picker", !Mod.hasPicker(c) && Gt.screenName(c).equals(libScreen));
		log("PQ after esc screen=" + Gt.screenName(c));
		this.shot(c, a, "after-escape");
		Gt.right(c, s0[0], s0[1]);
		c.waitTicks(3);
		this.shot(c, a, "slot-cleared-toast");
		log("PQ toasts after clear: " + this.toasts(c) + " gear=" + this.gear(c));
		this.chk(a + " right-click clears slot0", this.gear(c).startsWith("-"));
		c.waitTicks(60);
		Gt.hover(c, gearX, s0[1]);
		c.waitTicks(8);
		this.shot(c, a, "gear-tooltip");
		Gt.left(c, gearX, s0[1]);
		c.waitTicks(4);
		this.shot(c, a, "gear-filled-toast");
		log("PQ toasts after gear: " + this.toasts(c) + " gear=" + this.gear(c));
		this.chk(a + " gear button fills", !this.gear(c).startsWith("-"));
		c.waitTicks(60);
		Gt.left(c, gearX, s0[1]);
		c.waitTicks(4);
		this.shot(c, a, "gear-cleared-toast");
		log("PQ toasts after 2nd gear: " + this.toasts(c) + " gear=" + this.gear(c));
		this.chk(a + " gear 2nd click clears", this.gear(c).equals("-,-,-,-,-,-,"));
	}

	private void library(ClientGameTestContext c) {
		this.ensureEditor(c);
		boolean classic = this.style == ClientConfig.EditorStyle.CLASSIC;
		if (classic) {
			Gt.clickLabel(c, "Pose");
			if (!Gt.clickLabel(c, "Pose Library…")) throw new RuntimeException("no Pose Library… button");
		} else {
			c.getInput().pressKey(InputConstants.KEY_L);
		}
		c.waitTicks(8);
		this.shot(c, "library", "open");
		log("LIB screen=" + Gt.screenName(c));
		if (classic) log("LIB DUMP " + Gt.dump(c));
		// Every tab.
		for (LibraryModel.Tab t : LibraryModel.visibleTabs()) {
			String label = t.label().getString();
			boolean ok;
			if (classic) {
				ok = Gt.clickLabel(c, label);
				if (!ok) {
					for (int g = 0; g < 8 && !this.libTabIs(c, t); g++) {
						Gt.clickLabel(c, "▶");
						c.waitTicks(3);
					}
					ok = this.libTabIs(c, t);
				}
			} else {
				List<double[]> chips = Mod.chips(c);
				int idx = t.ordinal();
				ok = false;
				var visible = LibraryModel.visibleTabs();
				int pos = visible.indexOf(t);
				if (pos >= 0 && pos < chips.size()) {
					double[] r = chips.get(pos);
					Gt.left(c, r[0] + r[2] / 2, r[1] + 6);
					ok = true;
				}
			}
			c.waitTicks(5);
			this.shot(c, "library", "tab-" + label.toLowerCase().replace(' ', '-'));
			if (!ok) log("LIB tab not clickable: " + label);
		}
		this.selectAllTab(c, classic);
		// Hover a card.
		List<AbstractWidget> cards = classic ? Gt.cardsOf(c) : Mod.cards(c);
		log("LIB cards=" + cards.size());
		if (!cards.isEmpty()) {
			double[] p = c.computeOnClient(mc -> {
				AbstractWidget w = classic ? Gt.cardsNow(mc).get(0) : Mod.cardsNow(mc).get(0);
				return new double[]{w.getX() + w.getWidth() / 2.0, w.getY() + w.getHeight() / 2.0};
			});
			Gt.hover(c, p[0], p[1]);
			c.waitTicks(10);
			this.shot(c, "library", "card-hover");
		}
		// Preview slots and picker.
		this.previewSlots(c, classic);
		// Back to the editor.
		this.ensureEditor(c);
	}

	private boolean libTabIs(ClientGameTestContext c, LibraryModel.Tab t) {
		return c.computeOnClient(mc -> Refl.get(mc.gui.screen(), "tab") == t);
	}

	private void selectAllTab(ClientGameTestContext c, boolean classic) {
		if (classic) {
			if (!Gt.clickLabel(c, T("library.tab.all"))) {
				for (int g = 0; g < 8 && !this.libTabIs(c, LibraryModel.Tab.ALL); g++) {
					Gt.clickLabel(c, "◀");
					c.waitTicks(3);
				}
			}
		} else {
			var visible = LibraryModel.visibleTabs();
			int pos = visible.indexOf(LibraryModel.Tab.ALL);
			List<double[]> chips = Mod.chips(c);
			double[] r = chips.get(pos);
			Gt.left(c, r[0] + r[2] / 2, r[1] + 6);
		}
		c.waitTicks(5);
	}

	private double[] previewSlotCenter(ClientGameTestContext c, boolean classic, int i) {
		if (classic) {
			return c.computeOnClient(mc -> {
				for (AbstractWidget w : Gt.widgets(mc.gui.screen())) {
					if (w.getClass().getSimpleName().equals("EquipmentRow") && w.visible) {
						return new double[]{w.getX() + i * 18 + 9, w.getY() + 9};
					}
				}
				return null;
			});
		}
		double[] n = Mod.customByWidth(c, "library", 6 * 18 + 4 + 18, 0);
		return n == null ? null : new double[]{n[0] + i * 18 + 9, n[1] + 9};
	}

	private void previewSlots(ClientGameTestContext c, boolean classic) {
		double[] s0 = this.previewSlotCenter(c, classic, 0);
		if (s0 == null) throw new RuntimeException("preview slots not found");
		Gt.hover(c, s0[0], s0[1]);
		this.shot(c, "library", "slots-hover");
		// Click slot 0 (head): picker opens.
		if (!classic) log("NODES before slot click:\n" + Mod.dumpNodes(c, "library", s0[0], s0[1]));
		log("SLOT0 click at " + s0[0] + "," + s0[1] + " scale=" + Gt.scale(c));
		Gt.left(c, s0[0], s0[1]);
		boolean open = Mod.hasPicker(c);
		log("PICKER right after click = " + open);
		c.waitTicks(4);
		open = Mod.hasPicker(c);
		log("PICKER open after slot click = " + open);
		this.shot(c, "library", "picker-open");
		int idx = 0;
		if (!open) {
			log("PREVIEW SLOT 0 DOES NOT OPEN THE PICKER on a click at its centre (" + this.sty + ")");
			// Probe the other slots and the slot's lower edge.
			for (int probe = 1; probe <= 5; probe++) {
				double[] p = this.previewSlotCenter(c, classic, probe);
				Gt.left(c, p[0], p[1]);
				c.waitTicks(3);
				boolean o = Mod.hasPicker(c);
				log("PREVIEW SLOT " + probe + " centre click opens picker = " + o);
				if (o) {
					if (idx == 0 || probe == 3) idx = probe;
					Gt.left(c, 5, 5);
					c.waitTicks(3);
				}
			}
			double[] low = this.previewSlotCenter(c, classic, 0);
			Gt.left(c, low[0], low[1] + 7);
			c.waitTicks(3);
			log("PREVIEW SLOT 0 lower-edge click opens picker = " + Mod.hasPicker(c));
			if (Mod.hasPicker(c)) { Gt.left(c, 5, 5); c.waitTicks(3); }
			if (idx > 0) {
				double[] p = this.previewSlotCenter(c, classic, idx);
				Gt.left(c, p[0], p[1]);
				c.waitTicks(3);
				open = Mod.hasPicker(c);
				this.shot(c, "library", "picker-open-slot" + idx);
			}
		}
		double[] s0b = this.previewSlotCenter(c, classic, idx);
		s0 = s0b;
		if (open) {
			double[] cell = Mod.pickerCell(c, 1);
			Gt.hover(c, cell[0], cell[1]);
			this.shot(c, "library", "picker-hover-item");
			Gt.left(c, cell[0], cell[1]);
			c.waitTicks(5);
			log("PICKER open after pick = " + Mod.hasPicker(c));
			this.shot(c, "library", "picker-picked");
		}
		// Slot 4 (main hand) and 5, to try weapons.
		double[] s4 = this.previewSlotCenter(c, classic, 4);
		if (Mod.hasPicker(c)) { Gt.left(c, 5, 5); c.waitTicks(2); }
		Gt.left(c, s4[0], s4[1]);
		c.waitTicks(4);
		this.shot(c, "library", "picker-mainhand");
		if (Mod.hasPicker(c)) {
			double[] cell = Mod.pickerCell(c, 1);
			Gt.left(c, cell[0], cell[1]);
			c.waitTicks(5);
			this.shot(c, "library", "picker-mainhand-picked");
		}
		// Right-click clears a slot; a click outside closes the picker.
		Gt.left(c, s0[0], s0[1]);
		c.waitTicks(3);
		if (Mod.hasPicker(c)) {
			Gt.left(c, 5, 5);
			c.waitTicks(3);
			log("PICKER open after outside click = " + Mod.hasPicker(c));
			this.shot(c, "library", "picker-closed-outside");
		}
		Gt.right(c, s0[0], s0[1]);
		c.waitTicks(3);
		this.shot(c, "library", "slot-cleared");
		// Reopen the picker and pick again for the cards-with-gear shot.
		Gt.left(c, s0[0], s0[1]);
		c.waitTicks(3);
		if (Mod.hasPicker(c)) {
			double[] cell = Mod.pickerCell(c, 1);
			Gt.left(c, cell[0], cell[1]);
			c.waitTicks(5);
		}
		this.shot(c, "library", "cards-with-gear");
		if (Mod.hasPicker(c)) { Gt.left(c, 5, 5); c.waitTicks(3); }
	}

	// ------------------------------------------------------------------ main + library only (scales, small window)

	private void mainAndLibrary(ClientGameTestContext c, String area) {
		String w = c.computeOnClient(mc -> mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight());
		this.step(c, area + " main " + this.sty + " gs" + this.gs + " " + w, () -> {
			this.closeEditor(c);
			this.openEditor(c);
			this.shot(c, area, "main");
			if (this.style == ClientConfig.EditorStyle.CLASSIC) {
				Gt.clickLabel(c, "Stand");
				c.waitTicks(3);
				this.shot(c, area, "stand-tab");
				Gt.clickLabel(c, "Pose");
			} else {
				Mod.tab(c, "stand");
				this.shot(c, area, "stand-tab");
				Mod.tab(c, "items");
				this.shot(c, area, "items-tab");
				Mod.tab(c, "move");
				this.shot(c, area, "move-tab");
				Mod.tab(c, "pose");
			}
		});
		this.step(c, area + " library " + this.sty + " gs" + this.gs + " " + w, () -> {
			this.ensureEditor(c);
			if (this.style == ClientConfig.EditorStyle.CLASSIC) {
				Gt.clickLabel(c, "Pose");
				Gt.clickLabel(c, "Pose Library…");
			} else {
				c.getInput().pressKey(InputConstants.KEY_L);
			}
			c.waitTicks(8);
			this.shot(c, area, "library");
			Gt.scrollMid(c, -5);
			c.waitTicks(3);
			this.shot(c, area, "library-scrolled");
			this.ensureEditor(c);
		});
	}

	// ------------------------------------------------------------------ behaviour with real state

	private void behaviour(ClientGameTestContext c) {
		boolean classic = this.style == ClientConfig.EditorStyle.CLASSIC;
		this.step(c, "behaviour-move-limit " + this.sty, () -> {
			this.closeEditor(c);
			this.openEditor(c);
			Snap start = this.stand();
			log("START " + start);
			if (classic) Gt.clickLabel(c, "Stand");
			else Mod.tab(c, "move");
			c.waitTicks(3);
			this.shot(c, "move", "before");
			// Shift-click up: 1/4 block each; 20 clicks would be 5 blocks.
			c.getInput().holdShift();
			for (int i = 0; i < 20; i++) {
				if (classic) Gt.clickLabel(c, "▲");
				else this.modernUp(c);
				c.waitTicks(3);
				if (i == 5) this.shot(c, "move", "up-6-clicks");
			}
			c.getInput().releaseShift();
			c.waitTicks(10);
			Snap top = this.stand();
			double dy = top.y() - start.y();
			log("MOVE offset after 20 shift-clicks: dy=" + dy + " dx=" + (top.x() - start.x()) + " dz=" + (top.z() - start.z()) + " noGravity=" + top.noGravity());
			this.shot(c, "move", "after-limit");
			if (dy > 3.0001) throw new RuntimeException("offset exceeded 3 blocks: " + dy);
			if (dy < 2.9) throw new RuntimeException("offset stopped early: " + dy);
			// Ctrl+Z.
			c.getInput().holdControl();
			c.getInput().pressKey(InputConstants.KEY_Z);
			c.getInput().releaseControl();
			c.waitTicks(10);
			Snap undone = this.stand();
			log("UNDO(Ctrl+Z) once: dy=" + (undone.y() - start.y()) + " noGravity=" + undone.noGravity() + " canUndo=" + c.computeOnClient(mc -> EditorSession.active() != null && EditorSession.active().canUndo()));
			if (undone.y() - start.y() > 2.99) {
				// Ctrl+Z did nothing: try the Undo button / toolbar.
				if (classic) { Gt.clickLabel(c, "Pose"); Gt.clickLabel(c, "Undo"); } else Mod.tool(c, "↶");
				c.waitTicks(10);
				undone = this.stand();
				log("UNDO(button) once: dy=" + (undone.y() - start.y()) + " noGravity=" + undone.noGravity());
			}
			this.shot(c, "move", "after-undo");
			int undosUsed = 0;
			for (int i = 0; i < 40 && undone.y() > start.y() + 0.001; i++) {
				if (classic) Gt.clickLabel(c, "Undo"); else Mod.tool(c, "↶");
				undosUsed++;
				c.waitTicks(4);
				undone = this.stand();
				if (i == 0 || i == 39) log("UNDO repeated " + (i + 1) + "x: dy=" + (undone.y() - start.y()) + " noGravity=" + undone.noGravity());
			}
			log("UNDO button presses until height restored: " + undosUsed + " (20 shift-clicks of 1/4 block = 12 effective + blocked ones)");
			log("UNDO final: dy=" + (undone.y() - start.y()) + " noGravity=" + undone.noGravity() + " (start noGravity=" + start.noGravity() + ")");
			c.waitTicks(10);
			this.shot(c, "move", "after-undo-all");
			if (undone.y() > start.y() + 0.001) throw new RuntimeException("undo did not restore height");
			if (undone.noGravity() != start.noGravity()) throw new RuntimeException("undo did not restore gravity: " + undone.noGravity());
		});
		this.step(c, "behaviour-preset " + this.sty, () -> {
			this.ensureEditor(c);
			Snap before = this.stand();
			String invBefore = this.inventory();
			if (classic) {
				Gt.clickLabel(c, "Pose");
				Gt.clickLabel(c, "Pose Library…");
			} else {
				c.getInput().pressKey(InputConstants.KEY_L);
			}
			c.waitTicks(8);
			this.selectAllTab(c, classic);
			String wave = Component.translatable("gui.aeternum-armoreditor.preset.wave").getString();
			double[] p = classic ? c.computeOnClient(mc -> {
				for (AbstractWidget w : Gt.cardsNow(mc)) {
					if (w.getMessage().getString().equals(wave)) {
						return new double[]{w.getX() + w.getWidth() / 2.0, w.getY() + w.getHeight() / 2.0};
					}
				}
				return null;
			}) : Mod.cardAbs(c, wave);
			if (p == null) throw new RuntimeException("Wave card not found");
			this.shot(c, "preset", "before-apply");
			Gt.left(c, p[0], p[1]);
			c.waitTicks(15);
			Snap after = this.stand();
			String invAfter = this.inventory();
			log("PRESET screen after apply = " + Gt.screenName(c));
			log("PRESET poses before=" + before.poses());
			log("PRESET poses after =" + after.poses());
			this.shot(c, "preset", "after-apply");
			if (before.poses().equals(after.poses())) throw new RuntimeException("pose did not change");
			if (!before.items().equals(after.items())) throw new RuntimeException("stand items changed: " + before.items() + " -> " + after.items());
			if (!invBefore.equals(invAfter)) throw new RuntimeException("player inventory changed: " + invBefore + " -> " + invAfter);
			this.ensureEditor(c);
		});
		this.step(c, "behaviour-lock-padlocks " + this.sty, () -> {
			this.ensureEditor(c);
			// Gear on every slot is set up by the summon command; lock and look.
			if (classic) {
				Gt.clickLabel(c, "Stand");
				Gt.clickLabel(c, "Gear…");
				c.waitTicks(10);
				Gt.clickLabel(c, "Lock items");
				c.waitTicks(3);
				this.esc(c);
				this.ensureEditor(c);
				Gt.clickLabel(c, "Preview");
				c.waitTicks(4);
			} else {
				Mod.tab(c, "items");
				Mod.clickNode(c, "items", T("lock_items"));
				c.waitTicks(4);
			}
			this.shot(c, "locked", "padlocks-check");
			log("LOCKED(client)=" + this.locked(c));
			// Unlock.
			if (classic) {
				Gt.clickLabel(c, "Stand");
				Gt.clickLabel(c, "Gear…");
				c.waitTicks(10);
				Gt.clickLabel(c, "Lock items");
				c.waitTicks(3);
				this.esc(c);
				this.ensureEditor(c);
			} else {
				Mod.clickNode(c, "items", T("lock_items"));
				c.waitTicks(4);
			}
			log("LOCKED after(client)=" + this.locked(c));
		});
	}

	private void undoSingle(ClientGameTestContext c) {
		boolean classic = this.style == ClientConfig.EditorStyle.CLASSIC;
		this.step(c, "behaviour-undo-single " + this.sty, () -> {
			this.closeEditor(c);
			this.openEditor(c);
			if (classic) Gt.clickLabel(c, "Stand");
			else Mod.tab(c, "move");
			c.waitTicks(3);
			Snap start = this.stand();
			for (int i = 0; i < 2; i++) {
				if (classic) Gt.clickLabel(c, "▲"); else this.modernUp(c);
				c.waitTicks(8);
				Snap s = this.stand();
				log("UNDO-SINGLE after up click " + (i + 1) + ": dy=" + (s.y() - start.y()) + " noGravity=" + s.noGravity() + " canUndo=" + c.computeOnClient(mc -> EditorSession.active().canUndo()));
			}
			Snap moved = this.stand();
			for (int k = 1; k <= 3; k++) {
				c.getInput().holdControl();
				c.getInput().pressKey(InputConstants.KEY_Z);
				c.getInput().releaseControl();
				c.waitTicks(8);
				Snap s = this.stand();
				log("UNDO-SINGLE after Ctrl+Z #" + k + ": dy=" + (s.y() - start.y()) + " noGravity=" + s.noGravity() + " canUndo=" + c.computeOnClient(mc -> EditorSession.active().canUndo()) + " canRedo=" + c.computeOnClient(mc -> EditorSession.active().canRedo()));
			}
			this.shot(c, "move", "undo-single-after");
			for (int k = 1; k <= 3; k++) {
				if (classic) { Gt.clickLabel(c, "Undo"); } else { Mod.tool(c, "↶"); }
				c.waitTicks(8);
				Snap s = this.stand();
				log("UNDO-SINGLE after Undo BUTTON #" + k + ": dy=" + (s.y() - start.y()) + " noGravity=" + s.noGravity() + " canUndo=" + c.computeOnClient(mc -> EditorSession.active().canUndo()) + " canRedo=" + c.computeOnClient(mc -> EditorSession.active().canRedo()));
			}
			this.shot(c, "move", "undo-single-after-button");
			Snap end = this.stand();
			if (end.y() > start.y() + 0.001 || end.noGravity() != start.noGravity()) throw new RuntimeException("single undo did not restore height/gravity: dy=" + (end.y() - start.y()) + " noGravity=" + end.noGravity());
		});
	}

	// ------------------------------------------------------------------ quick checks

	private int undoN(ClientGameTestContext c) {
		return c.computeOnClient(mc -> ((java.util.Collection<?>) Refl.get(EditorSession.active(), "undo")).size());
	}

	private int redoN(ClientGameTestContext c) {
		return c.computeOnClient(mc -> ((java.util.Collection<?>) Refl.get(EditorSession.active(), "redo")).size());
	}

	private String ur(ClientGameTestContext c) {
		return "U" + this.undoN(c) + "/R" + this.redoN(c);
	}

	private void qchk(String name, boolean ok, String detail) {
		log((ok ? "CHECK-PASS " : "CHECK-FAIL ") + this.sty + " " + name + " :: " + detail);
		if (!ok) this.failed++;
	}

	private void keyEv(ClientGameTestContext c, int key, int keycode, int mods) {
		c.runOnClient(mc -> mc.gui.screen().keyPressed(new net.minecraft.client.input.KeyEvent(key, keycode, mods)));
		c.waitTicks(5);
	}

	private void q1Keys(ClientGameTestContext c) {
		boolean classic = this.style == ClientConfig.EditorStyle.CLASSIC;
		this.closeEditor(c);
		this.openEditor(c);
		if (classic) Gt.clickLabel(c, "Stand"); else Mod.tab(c, "move");
		c.waitTicks(3);
		for (int i = 0; i < 3; i++) {
			if (classic) Gt.clickLabel(c, "▲"); else this.modernUp(c);
			c.waitTicks(5);
		}
		String base = this.ur(c);
		this.qchk("keys base", base.equals("U3/R0"), base);
		int Z = InputConstants.KEY_Z, Y = InputConstants.KEY_Y, CZ = 'z', CY = 'y', CTRL = 192, SH = 3;
		this.keyEv(c, Z, CZ, CTRL);
		this.qchk("Ctrl+Z undoes", this.ur(c).equals("U2/R1"), this.ur(c));
		this.keyEv(c, Y, CY, CTRL);
		this.qchk("Ctrl+Y redoes", this.ur(c).equals("U3/R0"), this.ur(c));
		this.keyEv(c, Z, CZ, CTRL);
		this.keyEv(c, Z, CZ, CTRL | SH);
		this.qchk("Ctrl+Shift+Z redoes", this.ur(c).equals("U3/R0"), this.ur(c));
		// QWERTZ: layout keycode 'z' on the physical Y scancode.
		this.keyEv(c, Y, CZ, CTRL);
		this.qchk("QWERTZ Ctrl+Z (scancode Y, keycode z) undoes", this.ur(c).equals("U2/R1"), this.ur(c));
		this.keyEv(c, Z, CY, CTRL);
		this.qchk("QWERTZ Ctrl+Y (scancode Z, keycode y) redoes", this.ur(c).equals("U3/R0"), this.ur(c));
		this.keyEv(c, Y, CZ, CTRL);
		this.keyEv(c, Y, CZ, CTRL | SH);
		this.qchk("QWERTZ Ctrl+Shift+Z redoes", this.ur(c).equals("U3/R0"), this.ur(c));
	}

	/** {knobX, y, trackLeft, width} of the first slider in the pose tab, in GUI units. */
	private double[] sliderPos(ClientGameTestContext c, boolean classic) {
		return c.computeOnClient(mc -> {
			Screen s = mc.gui.screen();
			if (classic) {
				for (AbstractWidget w : Gt.widgets(s)) {
					if (w.getClass().getSimpleName().equals("AngleSlider") && w.visible) {
						double v = ((Number) Refl.get(w, "value")).doubleValue();
						return new double[]{w.getX() + 4 + v * (w.getWidth() - 8), w.getY() + w.getHeight() / 2.0, w.getX(), w.getWidth()};
					}
				}
				return null;
			}
			Object sec = Mod.section(s, "pose");
			int cy = Refl.i(s, "cy");
			int cx = Refl.i(s, "cx");
			float scroll = ((Number) Refl.get(sec, "scroll")).floatValue();
			for (Object n : (List<?>) Refl.get(sec, "nodes")) {
				if (n.getClass().getSimpleName().equals("Slider")) {
					float v = ((Number) Refl.call(n, "value")).floatValue();
					float min = ((Number) Refl.get(n, "min")).floatValue();
					float max = ((Number) Refl.get(n, "max")).floatValue();
					int w = Refl.i(n, "w");
					double ax = cx + Refl.i(n, "x");
					double ay = cy + Refl.i(n, "y") - scroll;
					return new double[]{ax + 4 + (v - min) / (max - min) * (w - 8), ay + 18.5, ax, w};
				}
			}
			return null;
		});
	}

	private void q23Sliders(ClientGameTestContext c) {
		boolean classic = this.style == ClientConfig.EditorStyle.CLASSIC;
		this.closeEditor(c);
		this.openEditor(c);
		if (classic) Gt.clickLabel(c, "Pose"); else Mod.tab(c, "pose");
		c.waitTicks(4);
		double[] p = this.sliderPos(c, classic);
		if (p == null) throw new RuntimeException("no slider found");
		this.shot(c, "slider", "before");
		String s0 = this.stand().poses();
		Gt.left(c, p[0], p[1]);
		c.waitTicks(4);
		this.qchk("click slider w/o move: undo count unchanged", this.ur(c).equals("U0/R0"), this.ur(c));
		p = this.sliderPos(c, classic);
		int sc = Gt.scale(c);
		c.getInput().setCursorPos(p[0] * sc, p[1] * sc);
		c.waitTick();
		c.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
		c.waitTick();
		for (int i = 1; i <= 8; i++) {
			c.getInput().setCursorPos((p[0] + i * 6) * sc, p[1] * sc);
			c.waitTick();
		}
		this.shot(c, "slider", "dragging");
		c.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
		c.waitTicks(6);
		this.qchk("drag slider: exactly one undo step", this.ur(c).equals("U1/R0"), this.ur(c));
		this.qchk("drag changed stand pose", !this.stand().poses().equals(s0), "");
		this.shot(c, "slider", "after-drag");
		this.keyEv(c, InputConstants.KEY_Z, 'z', 192);
		this.qchk("undo after drag", this.ur(c).equals("U0/R1"), this.ur(c));
		p = this.sliderPos(c, classic);
		Gt.left(c, p[0], p[1]);
		c.waitTicks(4);
		this.qchk("click slider w/o move after undo: redo kept", this.ur(c).equals("U0/R1"), this.ur(c));
		this.keyEv(c, InputConstants.KEY_Y, 'y', 192);
		this.qchk("redo still works", this.ur(c).equals("U1/R0"), this.ur(c));
	}

	private void q4Labels(ClientGameTestContext c) {
		boolean classic = this.style == ClientConfig.EditorStyle.CLASSIC;
		this.closeEditor(c);
		this.openEditor(c);
		if (classic) {
			for (String t : new String[]{"Preview", "Stand", "Pose"}) {
				Gt.clickLabel(c, t);
				c.waitTicks(3);
				String r = c.computeOnClient(mc -> {
					StringBuilder sb = new StringBuilder();
					for (AbstractWidget w : Gt.widgets(mc.gui.screen())) {
						String m = w.getMessage().getString();
						int tw = mc.font.width(m);
						if (w.visible && !m.isEmpty() && tw > w.getWidth() - 6) sb.append("'" + m + "' tw=" + tw + " w=" + w.getWidth() + "; ");
					}
					return sb.toString();
				});
				this.qchk("tab " + t + " tight/truncated labels", r.isEmpty(), r);
				this.shot(c, "labels", t.toLowerCase());
			}
			return;
		}
		for (String t : new String[]{"stand", "move", "items", "pose", "library"}) {
			Mod.tab(c, t);
			c.waitTicks(3);
			String r = c.computeOnClient(mc -> {
				StringBuilder sb = new StringBuilder();
				Object sec = Mod.section(mc.gui.screen(), t);
				for (Object n : (List<?>) Refl.get(sec, "nodes")) {
					String m = Mod.nodeLabel(n);
					if (m.isEmpty()) continue;
					int tw = mc.font.width(m);
					int w = Refl.i(n, "w");
					sb.append("'" + m + "' tw=" + tw + " w=" + w + (tw > w - 6 ? " TIGHT" : "") + "; ");
				}
				return sb.toString();
			});
			log("LABELS " + t + " " + r);
			this.shot(c, "labels", t);
		}
	}

	private void q5Equipment(ClientGameTestContext c) {
		boolean classic = this.style == ClientConfig.EditorStyle.CLASSIC;
		this.closeEditor(c);
		this.openEditor(c);
		if (classic) {
			Gt.clickLabel(c, "Stand");
			Gt.clickLabel(c, "Gear…");
		} else {
			Mod.tab(c, "items");
			Mod.clickNode(c, "items", T("modern.open_equipment"));
		}
		c.waitTicks(25);
		if (!Gt.screenName(c).equals("StandEquipmentScreen")) throw new RuntimeException("equipment not open: " + Gt.screenName(c));
		this.shot(c, "equip", "menu");
		String geo = c.computeOnClient(mc -> {
			Screen s = mc.gui.screen();
			var font = mc.font;
			int lx = Refl.i(s, "leftPos"), ty = Refl.i(s, "topPos");
			int ilx = lx + Refl.i(s, "inventoryLabelX"), ily = ty + Refl.i(s, "inventoryLabelY");
			int iw = font.width(Component.translatable("container.inventory"));
			StringBuilder sb = new StringBuilder("invLabel=" + ilx + "," + ily + " " + iw + "x9; ");
			var menu = ((net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) s).getMenu();
			int n = 0;
			for (var slot : menu.slots) {
				int sx = lx + slot.x - 1, sy = ty + slot.y - 1;
				boolean ov = ilx < sx + 18 && ilx + iw > sx && ily < sy + 18 && ily + 9 > sy;
				if (ov) sb.append("OVERLAP slot#" + n + " at " + sx + "," + sy + "; ");
				n++;
			}
			for (AbstractWidget w : Gt.widgets(s)) {
				String m = w.getMessage().getString();
				boolean ov = ilx < w.getX() + w.getWidth() && ilx + iw > w.getX() && ily < w.getY() + w.getHeight() && ily + 9 > w.getY();
				sb.append("w'" + m + "' tw=" + font.width(m) + " w=" + w.getWidth() + (ov ? " OVERLAPS-LABEL" : "") + "; ");
			}
			return sb.toString();
		});
		this.qchk("inventory label no overlap", !geo.contains("OVERLAP"), geo);
		double[] inv = this.slotPos(c, "golden_helmet");
		double[] head = this.slotPosIdx(c, 0);
		if (inv == null) throw new RuntimeException("no golden helmet slot");
		Gt.left(c, inv[0], inv[1]);
		c.waitTicks(4);
		String carried = c.computeOnClient(mc -> ((net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) mc.gui.screen()).getMenu().getCarried().getItem().toString());
		this.qchk("click inventory slot picks golden_helmet", carried.contains("golden_helmet"), carried);
		this.shot(c, "equip", "carrying");
		Gt.left(c, head[0], head[1]);
		c.waitTicks(8);
		String items = this.stand().items();
		this.qchk("stand head slot received golden_helmet", items.contains("head=1 minecraft:golden_helmet"), items);
		Gt.left(c, inv[0], inv[1]);
		c.waitTicks(6);
		String invs = this.inventory();
		this.qchk("old iron_helmet returned to the clicked inventory slot", invs.contains("iron_helmet"), invs);
		this.shot(c, "equip", "swapped");
		Gt.left(c, inv[0], inv[1]);
		c.waitTicks(4);
		Gt.left(c, head[0], head[1]);
		c.waitTicks(6);
		Gt.left(c, inv[0], inv[1]);
		c.waitTicks(6);
		this.qchk("restored", this.stand().items().contains("head=1 minecraft:iron_helmet") && this.inventory().contains("golden_helmet"), this.stand().items());
	}

	private double[] slotPos(ClientGameTestContext c, String item) {
		return c.computeOnClient(mc -> {
			Screen s = mc.gui.screen();
			int lx = Refl.i(s, "leftPos"), ty = Refl.i(s, "topPos");
			var menu = ((net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) s).getMenu();
			for (var slot : menu.slots) {
				if (slot.container instanceof net.minecraft.world.entity.player.Inventory && slot.getItem().getItem().toString().contains(item)) {
					return new double[]{lx + slot.x + 8, ty + slot.y + 8};
				}
			}
			return null;
		});
	}

	private double[] slotPosIdx(ClientGameTestContext c, int idx) {
		return c.computeOnClient(mc -> {
			Screen s = mc.gui.screen();
			var slot = ((net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) s).getMenu().slots.get(idx);
			return new double[]{Refl.i(s, "leftPos") + slot.x + 8, Refl.i(s, "topPos") + slot.y + 8};
		});
	}

	private void q6Limit(ClientGameTestContext c) {
		boolean classic = this.style == ClientConfig.EditorStyle.CLASSIC;
		this.closeEditor(c);
		this.openEditor(c);
		if (classic) Gt.clickLabel(c, "Stand"); else Mod.tab(c, "move");
		c.waitTicks(3);
		Snap start = this.stand();
		c.getInput().holdShift();
		double prev = -1;
		for (int i = 0; i < 40; i++) {
			if (classic) Gt.clickLabel(c, "▲"); else this.modernUp(c);
			c.waitTicks(2);
			double d = this.dy(start);
			if (i > 0 && Math.abs(d - prev) < 1e-6 && d > 1) {
				c.takeScreenshot(this.shotName("limit", "message"));
				log("LIMIT reached at click " + i + " dy=" + d);
				break;
			}
			prev = d;
		}
		c.getInput().releaseShift();
		c.waitTicks(3);
		this.shot(c, "limit", "after");
	}

	private void q7Offsets(ClientGameTestContext c) {
		boolean classic = this.style == ClientConfig.EditorStyle.CLASSIC;
		this.closeEditor(c);
		this.openEditor(c);
		if (classic) Gt.clickLabel(c, "Stand"); else Mod.tab(c, "move");
		c.waitTicks(3);
		Snap start = this.stand();
		c.getInput().holdShift();
		for (int i = 0; i < 14 && this.dy(start) < 2.99; i++) {
			if (classic) Gt.clickLabel(c, "▲"); else this.modernUp(c);
			c.waitTicks(3);
		}
		log("OFFSET up dy=" + this.dy(start));
		this.shot(c, "offset", "plus3");
		for (int i = 0; i < 30 && this.dy(start) > -2.99; i++) {
			if (classic) Gt.clickLabel(c, "▼");
			else { double[] p = Mod.node(c, "move", ArmorEditorClientGameTest.T("modern.down")); Gt.left(c, p[0], p[1]); }
			c.waitTicks(3);
		}
		log("OFFSET down dy=" + this.dy(start));
		c.getInput().releaseShift();
		this.shot(c, "offset", "minus3");
	}

	private void q8Small(ClientGameTestContext c, String tag) {
		boolean classic = this.style == ClientConfig.EditorStyle.CLASSIC;
		this.closeEditor(c);
		this.openEditor(c);
		this.shot(c, "small" + tag, "main");
		if (classic) {
			Gt.clickLabel(c, "Stand");
			c.waitTicks(3);
			Snap st0 = this.stand();
			c.getInput().holdShift();
			double pv = -99;
			for (int i = 0; i < 30; i++) {
				Gt.clickLabel(c, "▲");
				c.waitTicks(2);
				double d = this.dy(st0);
				if (i > 0 && Math.abs(d - pv) < 1e-6) break;
				pv = d;
			}
			c.getInput().releaseShift();
			this.shot(c, "small" + tag, "limit-notice");
			Gt.clickLabel(c, "Pose");
			c.waitTicks(3);
			double[] sp = this.sliderPos(c, true);
			Gt.left(c, sp[0], sp[1]);
			Gt.left(c, sp[0], sp[1]);
			c.waitTicks(2);
			this.shot(c, "small" + tag, "slider-edit-tip");
			c.getInput().pressKey(InputConstants.KEY_ESCAPE);
			c.waitTicks(3);
		} else {
			Object[] info = c.computeOnClient(mc -> {
				java.util.List<?> ch = (java.util.List<?>) Refl.get(mc.gui.screen(), "chrome");
				StringBuilder sb = new StringBuilder();
				double[] last = null;
				int maxY = -1;
				for (Object b : ch) {
					int y = Refl.i(b, "y");
					sb.append(Refl.get(b, "glyph")).append('@').append(Refl.i(b, "x")).append(',').append(y).append(' ');
					if (y >= maxY) { maxY = y; last = new double[]{Refl.i(b, "x") + Refl.i(b, "w") / 2.0, y + Refl.i(b, "h") / 2.0}; }
				}
				return new Object[]{sb.toString(), last};
			});
			log("TOOLBAR " + tag + " " + info[0]);
			double[] l = (double[]) info[1];
			Gt.left(c, l[0], l[1]);
			c.waitTicks(4);
			log("TOOLBAR click 2nd-row last -> screen=" + Gt.screenName(c));
			this.shot(c, "small" + tag, "toolbar-row2-click");
			this.ensureEditor(c);
		}
		if (classic) {
			Gt.clickLabel(c, "Pose");
			Gt.clickLabel(c, "Pose Library…");
			c.waitTicks(8);
			this.shot(c, "small" + tag, "library");
			boolean ok = Gt.clickLabel(c, "All ▾") || Gt.clickLabel(c, "All");
			log("DROPDOWN clicked=" + ok);
			c.waitTicks(4);
			this.shot(c, "small" + tag, "dropdown");
		} else {
			c.getInput().pressKey(InputConstants.KEY_L);
			c.waitTicks(8);
			this.shot(c, "small" + tag, "library");
		}
		this.ensureEditor(c);
	}

	private void typeDirect(ClientGameTestContext c, String s) {
		for (char ch : s.toCharArray()) {
			c.runOnClient(mc -> mc.gui.screen().charTyped(new net.minecraft.client.input.CharacterEvent(ch)));
		}
		c.waitTicks(2);
	}

	private void q9Dbl(ClientGameTestContext c) {
		this.closeEditor(c);
		this.openEditor(c);
		Gt.clickLabel(c, "Pose");
		c.waitTicks(4);
		double[] p = this.sliderPos(c, true);
		String s0 = this.stand().poses();
		int u0 = this.undoN(c);
		// 1. dbl-click, type 45, Enter (direct charTyped)
		Gt.left(c, p[0], p[1]);
		Gt.left(c, p[0], p[1]);
		c.waitTicks(2);
		this.shot(c, "dbl", "editing");
		this.typeDirect(c, "45");
		this.shot(c, "dbl", "typed");
		this.keyDirect(c, InputConstants.KEY_RETURN, 0);
		c.waitTicks(4);
		this.qchk("dblclick 45 Enter: one undo step, pose changed", this.undoN(c) == u0 + 1 && !this.stand().poses().equals(s0), "U" + this.undoN(c) + " u0=" + u0 + " " + this.stand().poses());
		this.shot(c, "dbl", "after-enter");
		// 2. undo so a redo exists, then dbl-click + Esc
		this.keyEv(c, InputConstants.KEY_Z, 'z', 192);
		String s1 = this.stand().poses();
		String ur1 = this.ur(c);
		p = this.sliderPos(c, true);
		Gt.left(c, p[0], p[1]);
		Gt.left(c, p[0], p[1]);
		c.waitTicks(2);
		this.typeDirect(c, "99");
		c.getInput().pressKey(InputConstants.KEY_ESCAPE);
		c.waitTicks(4);
		this.qchk("dblclick+Esc: value reverted, undo same, redo kept", this.stand().poses().equals(s1) && this.ur(c).equals(ur1) && ur1.endsWith("R1") && Gt.screenName(c).equals("ArmorStandEditorScreen"), ur1 + " -> " + this.ur(c) + " screen=" + Gt.screenName(c));
		this.shot(c, "dbl", "after-esc");
	}

	private void modernUp(ClientGameTestContext c) {
		double[] p = Mod.node(c, "move", ArmorEditorClientGameTest.T("modern.up"));
		Gt.left(c, p[0], p[1]);
	}
}
