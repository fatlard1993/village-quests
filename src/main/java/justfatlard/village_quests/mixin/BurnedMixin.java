package justfatlard.village_quests.mixin;

import justfatlard.village_quests.reputation.FiresLit;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FireBlock.class)
public class BurnedMixin {
	@Unique
	private BlockState village_quests$standing;

	@Inject(method = "checkBurnOut", at = @At("HEAD"))
	private void beforeBurning(Level level, BlockPos pos, int chance, RandomSource random, int age, CallbackInfo ci) {
		this.village_quests$standing = FiresLit.any() ? level.getBlockState(pos) : null;
	}

	@Inject(method = "checkBurnOut", at = @At("RETURN"))
	private void afterBurning(Level level, BlockPos pos, int chance, RandomSource random, int age, CallbackInfo ci) {
		BlockState was = this.village_quests$standing;
		this.village_quests$standing = null;
		if (was != null && level instanceof ServerLevel here && !level.getBlockState(pos).is(was.getBlock())) FiresLit.burned(here, pos, was);
	}
}
