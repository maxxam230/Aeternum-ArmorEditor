package io.github.maxxam230.aeternum_armoreditor.network;

import io.github.maxxam230.aeternum_armoreditor.AeternumArmorEditor;
import io.github.maxxam230.aeternum_armoreditor.StandState;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client → server: the full desired state of the armor stand being edited. */
public record UpdateStandPayload(int entityId, StandState state) implements CustomPacketPayload {
	public static final Type<UpdateStandPayload> TYPE = new Type<>(AeternumArmorEditor.id("update_stand"));
	public static final StreamCodec<RegistryFriendlyByteBuf, UpdateStandPayload> CODEC = StreamCodec.of(
			(buf, payload) -> {
				buf.writeVarInt(payload.entityId);
				payload.state.write(buf);
			},
			buf -> new UpdateStandPayload(buf.readVarInt(), StandState.read(buf))
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
