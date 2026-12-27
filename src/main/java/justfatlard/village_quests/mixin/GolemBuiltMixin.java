package justfatlard.village_quests.mixin;

import justfatlard.village_quests.VillageQuests;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.golem.IronGolem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
public class GolemBuiltMixin {
	/** Only what is new to the world comes this way; one loaded with its chunk does not. */
	@Inject(method = "addFreshEntity", at = @At("RETURN"))
	private void onGolemBuilt(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValueZ() && entity instanceof IronGolem golem && golem.isPlayerCreated()) VillageQuests.onGolemBuilt((ServerLevel) (Object) this, golem);
	}
}
