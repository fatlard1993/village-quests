package justfatlard.village_quests.mixin;

import java.util.List;
import justfatlard.village_quests.reputation.VillageProperty;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerExplosion.class)
public class BlastMixin {
	/** Before anything is gone, so that the bell the village is found by still hangs. */
	@Inject(method = "interactWithBlocks", at = @At("HEAD"))
	private void onBlast(List<BlockPos> blocks, CallbackInfo ci) {
		ServerExplosion blast = (ServerExplosion) (Object) this;
		if (blast.getBlockInteraction() != Explosion.BlockInteraction.TRIGGER_BLOCK && blast.getIndirectSourceEntity() instanceof ServerPlayer player)
			VillageProperty.blasted(player, blast.level(), blocks);
	}
}
