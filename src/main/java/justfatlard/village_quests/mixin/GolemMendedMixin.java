package justfatlard.village_quests.mixin;

import justfatlard.village_quests.reputation.GolemCare;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(IronGolem.class)
public class GolemMendedMixin {
	/** Vanilla acts on nothing but an ingot that healed it. */
	@Inject(method = "mobInteract", at = @At("RETURN"))
	private void onMended(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
		if (cir.getReturnValue().consumesAction() && player instanceof ServerPlayer mender) GolemCare.mended(mender, (IronGolem) (Object) this);
	}
}
