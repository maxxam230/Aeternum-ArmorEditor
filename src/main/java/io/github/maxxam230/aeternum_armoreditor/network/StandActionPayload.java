package io.github.maxxam230.aeternum_armoreditor.network;

import io.github.maxxam230.aeternum_armoreditor.AeternumArmorEditor;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client → server: a one-off action on the stand being edited. Items are only ever moved by the server. */
public record StandActionPayload(int entityId, Action action) implements CustomPacketPayload {
	public static final Type<StandActionPayload> TYPE = new Type<>(AeternumArmorEditor.id("stand_action"));
	public static final StreamCodec<RegistryFriendlyByteBuf, StandActionPayload> CODEC = StreamCodec.of(
			(buf, payload) -> {
				buf.writeVarInt(payload.entityId);
				buf.writeByte(payload.action.ordinal());
			},
			buf -> {
				int entityId = buf.readVarInt();
				int action = buf.readByte();
				Action[] actions = Action.values();
				return new StandActionPayload(entityId, actions[Math.floorMod(action, actions.length)]);
			}
	);

	public enum Action {
		/** Swap the stand's main-hand and off-hand items. */
		SWAP_HANDS,
		/** Open the chest-like equipment menu for the stand. */
		OPEN_EQUIPMENT
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
