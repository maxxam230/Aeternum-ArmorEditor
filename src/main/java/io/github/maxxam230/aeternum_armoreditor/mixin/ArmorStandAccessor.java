package io.github.maxxam230.aeternum_armoreditor.mixin;

import net.minecraft.world.entity.decoration.ArmorStand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ArmorStand.class)
public interface ArmorStandAccessor {
	/** Non-zero when slots are locked: by a map maker, or by the editor's "Lock items". */
	@Accessor("disabledSlots")
	int aeternum$getDisabledSlots();

	@Accessor("disabledSlots")
	void aeternum$setDisabledSlots(int disabledSlots);
}
