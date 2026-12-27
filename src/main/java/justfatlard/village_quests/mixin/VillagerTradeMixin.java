package justfatlard.village_quests.mixin;

import justfatlard.village_quests.reputation.Deeds;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.trading.MerchantOffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractVillager.class)
public class VillagerTradeMixin {
	@Inject(method = "notifyTrade", at = @At("TAIL"))
	private void onTraded(MerchantOffer offer, CallbackInfo ci) {
		if ((Object) this instanceof Villager villager && villager.getTradingPlayer() instanceof ServerPlayer player) Deeds.traded(player, villager.blockPosition());
	}
}
