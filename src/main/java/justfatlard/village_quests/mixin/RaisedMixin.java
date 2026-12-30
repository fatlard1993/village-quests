package justfatlard.village_quests.mixin;

import justfatlard.village_quests.reputation.Deeds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.animal.Animal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Animal.class)
public class RaisedMixin {
	@Inject(method = "finalizeSpawnChildFromBreeding", at = @At("HEAD"))
	private void onRaised(ServerLevel level, Animal partner, AgeableMob child, CallbackInfo ci) {
		boolean bornLater = child == null;
		if (!bornLater) child.addTag(Deeds.RAISED);
	}
}
