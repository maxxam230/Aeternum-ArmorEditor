package io.github.maxxam230.aeternum_armoreditor.network;

import io.github.maxxam230.aeternum_armoreditor.AeternumArmorEditor;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * Server → client: the player may edit this armor stand, open the editor.
 *
 * @param home       where the stand was placed; position offsets are measured from here
 * @param features   {@link io.github.maxxam230.aeternum_armoreditor.ServerConfig} feature bits
 * @param nudgeRange how far (blocks, per axis) the stand may move from home
 * @param protectedStand whether the stand is invulnerable ("Protected"); not synced by vanilla
 * @param itemsLocked    whether the editor's "Lock items" is on; not synced by vanilla
 * @param protectedBy    the name of the player who protected the stand, or "" when unknown
 */
public record OpenEditorPayload(int entityId, Vec3 home, int features, float nudgeRange, boolean protectedStand,
								 boolean itemsLocked, String protectedBy) implements CustomPacketPayload {
	public static final Type<OpenEditorPayload> TYPE = new Type<>(AeternumArmorEditor.id("open_editor"));
	public static final StreamCodec<RegistryFriendlyByteBuf, OpenEditorPayload> CODEC = StreamCodec.of(
			(buf, payload) -> {
				buf.writeVarInt(payload.entityId);
				buf.writeDouble(payload.home.x);
				buf.writeDouble(payload.home.y);
				buf.writeDouble(payload.home.z);
				buf.writeVarInt(payload.features);
				buf.writeFloat(payload.nudgeRange);
				buf.writeBoolean(payload.protectedStand);
				buf.writeBoolean(payload.itemsLocked);
				buf.writeUtf(payload.protectedBy, 64);
			},
			buf -> new OpenEditorPayload(
					buf.readVarInt(),
					new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
					buf.readVarInt(),
					buf.readFloat(),
					buf.readBoolean(),
					buf.readBoolean(),
					buf.readUtf(64))
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
