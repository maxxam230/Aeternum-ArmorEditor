package io.github.maxxam230.aeternum_armoreditor;

import io.github.maxxam230.aeternum_armoreditor.mixin.ArmorStandAccessor;
import io.github.maxxam230.aeternum_armoreditor.network.OpenEditorPayload;
import io.github.maxxam230.aeternum_armoreditor.network.StandActionPayload;
import io.github.maxxam230.aeternum_armoreditor.network.UpdateStandPayload;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import io.github.maxxam230.aeternum_armoreditor.menu.StandEquipmentMenu;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class AeternumArmorEditor implements ModInitializer {
	public static final String MOD_ID = "aeternum-armoreditor";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	/** Extra reach (blocks) allowed while editing, so small player movement does not cut the session. */
	private static final double EDIT_REACH_BUFFER = 3.0;

	/**
	 * Where a stand was placed. Position nudges are limited to a small box around it, and it survives
	 * restarts so repeated editing sessions can't walk a stand away bit by bit.
	 */
	public static final AttachmentType<Vec3> HOME = AttachmentRegistry.createPersistent(id("home"), Vec3.CODEC);

	/**
	 * Set on stands made invulnerable ("Protected") through the editor. Such stands stay editable; stands
	 * made invulnerable any other way (commands, map makers) are treated as locked.
	 */
	public static final AttachmentType<Boolean> PROTECTED_BY_EDITOR = AttachmentRegistry.createPersistent(id("protected"), Codec.BOOL);

	/** Who turned "Protected" on. With {@link ServerConfig#protectedOwnerOnly} only they (or operators) may edit the stand. */
	public record Owner(UUID id, String name) {
		public static final Codec<Owner> CODEC = RecordCodecBuilder.create(i -> i.group(
				UUIDUtil.CODEC.fieldOf("id").forGetter(Owner::id),
				Codec.STRING.fieldOf("name").forGetter(Owner::name)
		).apply(i, Owner::new));
	}

	public static final AttachmentType<Owner> PROTECTED_OWNER = AttachmentRegistry.createPersistent(id("protected_owner"), Owner.CODEC);

	/** Set when "Lock items" was turned on through the editor, so such stands stay editable (unlike map-maker locks). */
	public static final AttachmentType<Boolean> ITEMS_LOCKED_BY_EDITOR = AttachmentRegistry.createPersistent(id("items_locked"), Codec.BOOL);

	/**
	 * Vanilla's DisabledSlots bits for "Lock items": for all six slots (ids 0-5) block every interaction
	 * (bits 0-5), taking (bits 8-13) and placing (bits 16-21). Vanilla then refuses right-click swaps and
	 * dispensers by itself.
	 */
	public static final int LOCK_ALL_SLOTS = 0x3F | 0x3F << 8 | 0x3F << 16;

	/** How far (blocks) a player may walk from the stand before the editing session ends. */
	public static final double SESSION_MAX_DISTANCE = 16.0;

	public static final ExtendedMenuType<StandEquipmentMenu, StandEquipmentMenu.OpenData> EQUIPMENT_MENU = Registry.register(
			BuiltInRegistries.MENU, id("stand_equipment"),
			new ExtendedMenuType<>(StandEquipmentMenu::new, StandEquipmentMenu.OpenData.CODEC));

	/** The editing session each player has open. Updates for any other stand are rejected. */
	private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();

	private static final class Session {
		final int entityId;
		final ResourceKey<Level> dimension;
		final Vec3 home;
		Vec3 lastOffset;
		double tokens;
		long lastRefill = System.nanoTime();

		Session(int entityId, ResourceKey<Level> dimension, Vec3 home, Vec3 currentOffset) {
			this.entityId = entityId;
			this.dimension = dimension;
			this.home = home;
			this.lastOffset = currentOffset;
			this.tokens = ServerConfig.get().maxUpdatesPerSecond;
		}

		/** Token bucket: at most maxUpdatesPerSecond packets per second, with a one-second burst. */
		boolean tryConsume() {
			int rate = ServerConfig.get().maxUpdatesPerSecond;
			long now = System.nanoTime();
			this.tokens = Math.min(rate, this.tokens + (now - this.lastRefill) / 1.0E9 * rate);
			this.lastRefill = now;
			if (this.tokens < 1.0) {
				return false;
			}
			this.tokens -= 1.0;
			return true;
		}
	}

	@Override
	public void onInitialize() {
		ServerConfig.load();
		ServerLifecycleEvents.SERVER_STARTING.register(server -> ServerConfig.load());

		PayloadTypeRegistry.clientboundPlay().register(OpenEditorPayload.TYPE, OpenEditorPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(UpdateStandPayload.TYPE, UpdateStandPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(StandActionPayload.TYPE, StandActionPayload.CODEC);

		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide()) {
				return InteractionResult.PASS;
			}
			if (!isEditGesture(player, hand, entity)) {
				// Vanilla refuses item swaps on locked stands by itself; just say why.
				if (hit != null && hand == InteractionHand.MAIN_HAND && entity instanceof ArmorStand stand && isLockedByEditor(stand)
						&& !player.isSpectator() && !player.getMainHandItem().is(Items.NAME_TAG)
						&& (!player.getMainHandItem().isEmpty() || hasAnyItem(stand))) {
					player.sendOverlayMessage(Component.translatable("message.aeternum-armoreditor.items_locked"));
				}
				return InteractionResult.PASS;
			}
			if (!(player instanceof ServerPlayer serverPlayer) || !ServerPlayNetworking.canSend(serverPlayer, OpenEditorPayload.TYPE)) {
				return InteractionResult.PASS; // client without the mod: keep vanilla behaviour
			}
			ArmorStand stand = (ArmorStand) entity;
			Component denial = checkCanEdit(serverPlayer, stand);
			if (denial != null) {
				serverPlayer.sendOverlayMessage(denial);
				return InteractionResult.FAIL;
			}
			openEditor(serverPlayer, stand);
			return InteractionResult.SUCCESS;
		});

		ServerPlayNetworking.registerGlobalReceiver(UpdateStandPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			Session session = SESSIONS.get(player.getUUID());
			if (session == null || session.entityId != payload.entityId() || !session.tryConsume()) {
				return;
			}
			if (!(player.level().getEntity(payload.entityId()) instanceof ArmorStand stand) || !stand.isAlive()
					|| player.level().dimension() != session.dimension || player.distanceTo(stand) > SESSION_MAX_DISTANCE) {
				SESSIONS.remove(player.getUUID());
			} else if (checkCanEdit(player, stand) == null) {
				// Out of reach (e.g. walking around in walk mode) just ignores the update; the session stays.
				applyUpdate(player, stand, session, payload.state().sanitize());
			}
		});

		ServerPlayNetworking.registerGlobalReceiver(StandActionPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			Session session = SESSIONS.get(player.getUUID());
			if (session == null || session.entityId != payload.entityId() || !session.tryConsume()
					|| !ServerConfig.get().allowEquipment) {
				return;
			}
			if (player.level().getEntity(payload.entityId()) instanceof ArmorStand stand && checkCanEdit(player, stand) == null) {
				handleAction(player, stand, payload);
			}
		});

		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> SESSIONS.remove(handler.player.getUUID()));
		ServerTickEvents.END_SERVER_TICK.register(AeternumArmorEditor::sweepSessions);
	}

	/** Once a second, end sessions whose player walked away (walk mode), changed dimension or whose stand is gone. */
	private static void sweepSessions(MinecraftServer server) {
		if (SESSIONS.isEmpty() || server.getTickCount() % 20 != 0) {
			return;
		}
		SESSIONS.entrySet().removeIf(e -> {
			ServerPlayer player = server.getPlayerList().getPlayer(e.getKey());
			if (player == null || player.level().dimension() != e.getValue().dimension) {
				return true;
			}
			return !(player.level().getEntity(e.getValue().entityId) instanceof ArmorStand stand) || !stand.isAlive()
					|| player.distanceTo(stand) > SESSION_MAX_DISTANCE;
		});
	}

	public static boolean isLockedByEditor(ArmorStand stand) {
		return Boolean.TRUE.equals(stand.getAttached(ITEMS_LOCKED_BY_EDITOR));
	}

	private static boolean hasAnyItem(ArmorStand stand) {
		for (EquipmentSlot slot : StandEquipmentMenu.SLOTS) {
			if (!stand.getItemBySlot(slot).isEmpty()) {
				return true;
			}
		}
		return false;
	}

	private static void openEditor(ServerPlayer player, ArmorStand stand) {
		ServerConfig config = ServerConfig.get();
		Vec3 home = stand.getAttached(HOME);
		Vec3 pos = stand.position();
		// A stand pushed away by pistons, water etc. gets a fresh home where it is now.
		if (home == null || Math.abs(pos.x - home.x) > config.nudgeRange + 0.01
				|| Math.abs(pos.y - home.y) > config.nudgeRange + 0.01
				|| Math.abs(pos.z - home.z) > config.nudgeRange + 0.01) {
			home = pos;
			stand.setAttached(HOME, home);
		}
		SESSIONS.put(player.getUUID(), new Session(stand.getId(), player.level().dimension(), home, pos.subtract(home)));
		Owner owner = stand.getAttached(PROTECTED_OWNER);
		ServerPlayNetworking.send(player, new OpenEditorPayload(stand.getId(), home, config.featureFlags(), (float) config.nudgeRange,
				stand.isPermanentlyInvulnerable(), isLockedByEditor(stand),
				owner != null && stand.isPermanentlyInvulnerable() ? owner.name() : ""));
	}

	private static void applyUpdate(ServerPlayer player, ArmorStand stand, Session session, StandState state) {
		ServerConfig config = ServerConfig.get();
		// Features the server disabled keep whatever the stand already has.
		if (!config.allowInvisible) {
			state.invisible = stand.isInvisible();
		}
		if (!config.allowGravity) {
			state.noGravity = stand.isNoGravity();
		}
		if (!config.allowInvulnerable) {
			state.invulnerable = stand.isPermanentlyInvulnerable();
		}
		if (!config.allowItemLock) {
			state.itemsLocked = isLockedByEditor(stand);
		}

		state.clampOffset(config.nudgeRange);
		Vec3 offset = new Vec3(state.offsetX, state.offsetY, state.offsetZ);
		// Only move when the requested offset changed, so a stand with gravity can still settle on the floor.
		if (config.allowNudge && offset.distanceToSqr(session.lastOffset) > 1.0E-8) {
			Vec3 target = state.targetPosition(session.home);
			AABB moved = stand.getBoundingBox().move(target.subtract(stand.position()));
			// The target must be in reach, or the step small (so stepping at the edge of reach still works),
			// and the player must be allowed to build where the stand ends up.
			boolean inReach = player.isWithinEntityInteractionRange(moved, EDIT_REACH_BUFFER)
					|| stand.position().distanceTo(target) <= 1.0;
			boolean mayBuild = !config.requireBuildPermission || player.level().mayInteract(player, BlockPos.containing(target));
			if (inReach && mayBuild) {
				session.lastOffset = offset;
				if (state.applyPosition(stand, session.home)) {
					stand.level().playSound(null, stand, SoundEvents.ARMOR_STAND_PLACE, SoundSource.BLOCKS, 0.35F, 1.6F);
				}
			} else {
				LOGGER.debug("Refused to move armor stand {} for {}: {} (requested {}, now {})",
						stand.getId(), player.getName().getString(), inReach ? "no build permission at target" : "out of reach",
						target, stand.position());
			}
		}
		boolean wasProtected = stand.isPermanentlyInvulnerable();
		state.applyTo(stand);
		if (state.invulnerable && !wasProtected) {
			stand.setAttached(PROTECTED_BY_EDITOR, true);
			stand.setAttached(PROTECTED_OWNER, new Owner(player.getUUID(), player.getName().getString()));
		} else if (!state.invulnerable) {
			stand.removeAttached(PROTECTED_BY_EDITOR);
			stand.removeAttached(PROTECTED_OWNER);
		}

		// Lock items: vanilla's DisabledSlots does the actual refusing.
		if (state.itemsLocked != isLockedByEditor(stand)) {
			((ArmorStandAccessor) stand).aeternum$setDisabledSlots(state.itemsLocked ? LOCK_ALL_SLOTS : 0);
			if (state.itemsLocked) {
				stand.setAttached(ITEMS_LOCKED_BY_EDITOR, true);
			} else {
				stand.removeAttached(ITEMS_LOCKED_BY_EDITOR);
			}
		}
	}

	private static void handleAction(ServerPlayer player, ArmorStand stand, StandActionPayload payload) {
		switch (payload.action()) {
			case SWAP_HANDS -> {
				ItemStack main = stand.getItemBySlot(EquipmentSlot.MAINHAND);
				ItemStack off = stand.getItemBySlot(EquipmentSlot.OFFHAND);
				stand.setItemSlot(EquipmentSlot.MAINHAND, off);
				stand.setItemSlot(EquipmentSlot.OFFHAND, main);
			}
			case OPEN_EQUIPMENT -> openEquipment(player, stand);
		}
	}

	private static void openEquipment(ServerPlayer player, ArmorStand stand) {
		StandEquipmentMenu.OpenData data = new StandEquipmentMenu.OpenData(stand.getId(), ServerConfig.get().allowAnyBlockOnHead);
		player.openMenu(new ExtendedMenuProvider<StandEquipmentMenu.OpenData>() {
			@Override
			public StandEquipmentMenu.OpenData getScreenOpeningData(ServerPlayer p) {
				return data;
			}

			@Override
			public Component getDisplayName() {
				return Component.translatable("gui.aeternum-armoreditor.equipment.title");
			}

			@Override
			public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player p) {
				return new StandEquipmentMenu(containerId, inventory, stand, data.anyBlockOnHead());
			}
		});
	}

	/** Sneak + right-click an armor stand with an empty main hand. Shared with the client so both sides agree. */
	public static boolean isEditGesture(Player player, InteractionHand hand, Entity entity) {
		return hand == InteractionHand.MAIN_HAND
				&& entity instanceof ArmorStand stand
				&& !stand.isMarker()
				&& player.isShiftKeyDown()
				&& player.getMainHandItem().isEmpty()
				&& !player.isSpectator();
	}

	/**
	 * Survival-friendly permission check: no operator status needed, but the player must be allowed
	 * to build at the stand's position (adventure mode, spawn protection and claim mods that hook
	 * mayInteract are respected), be within reach, and the stand must not be locked by a map maker.
	 *
	 * @return null when allowed, otherwise the reason shown to the player
	 */
	public static Component checkCanEdit(ServerPlayer player, ArmorStand stand) {
		if (!stand.isAlive() || stand.isMarker() || player.isSpectator()) {
			return Component.translatable("message.aeternum-armoreditor.gone");
		}
		if (!player.isWithinEntityInteractionRange(stand, EDIT_REACH_BUFFER)) {
			return Component.translatable("message.aeternum-armoreditor.too_far");
		}
		if (ServerConfig.get().requireBuildPermission
				&& (!player.mayBuild() || !player.level().mayInteract(player, stand.blockPosition()))) {
			return Component.translatable("message.aeternum-armoreditor.no_permission");
		}
		boolean lockedInvulnerable = stand.isPermanentlyInvulnerable() && !Boolean.TRUE.equals(stand.getAttached(PROTECTED_BY_EDITOR));
		int disabledSlots = ((ArmorStandAccessor) stand).aeternum$getDisabledSlots();
		// Slots locked by a map maker lock the whole stand; our own "Lock items" doesn't.
		boolean mapMakerSlots = disabledSlots != 0 && !(isLockedByEditor(stand) && disabledSlots == LOCK_ALL_SLOTS);
		if (lockedInvulnerable || mapMakerSlots) {
			return Component.translatable("message.aeternum-armoreditor.locked");
		}
		Owner owner = stand.getAttached(PROTECTED_OWNER);
		if (ServerConfig.get().protectedOwnerOnly && owner != null && stand.isPermanentlyInvulnerable()
				&& !owner.id().equals(player.getUUID()) && !player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) {
			return Component.translatable("message.aeternum-armoreditor.protected_by", owner.name());
		}
		return null;
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
