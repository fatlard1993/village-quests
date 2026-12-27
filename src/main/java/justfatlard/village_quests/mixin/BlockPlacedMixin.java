package justfatlard.village_quests.mixin;

import justfatlard.village_quests.manager.ActiveQuestManager;
import justfatlard.village_quests.reputation.PutBack;
import justfatlard.village_quests.reputation.VillageProperty;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
public class BlockPlacedMixin {
   @Inject(method = "placeBlock", at = @At("RETURN"))
   private void onPlaced(BlockPlaceContext context, BlockState placed, CallbackInfoReturnable<Boolean> cir) {
      if (cir.getReturnValueZ() && context.getPlayer() instanceof ServerPlayer player) {
         ActiveQuestManager.onPlaced(player, context.getClickedPos(), placed);
      }
   }

   /** Here and not in placeBlock, which beds have their own of. */
   @Inject(method = "place", at = @At("RETURN"))
   private void onStanding(BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> cir) {
      if (cir.getReturnValue().consumesAction() && context.getPlayer() instanceof ServerPlayer player) {
         Block block = ((BlockItem)(Object)this).getBlock();
         if (!PutBack.onPlaced(player, context.getClickedPos(), block)) VillageProperty.placed(player, context.getClickedPos(), block);
      }
   }
}
