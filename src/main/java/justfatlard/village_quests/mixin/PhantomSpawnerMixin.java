package justfatlard.village_quests.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import justfatlard.village_quests.gathering.NightOut;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.PhantomSpawner;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Phantoms are spawned by a player and not by a chunk, so the quiet of a full moon night is asked for here too. */
@Mixin(PhantomSpawner.class)
public abstract class PhantomSpawnerMixin {
	@WrapOperation(method = "tick", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/level/NaturalSpawner;isValidEmptySpawnBlock(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;Lnet/minecraft/world/entity/EntityType;)Z"))
	private boolean villageQuests$quietNight(BlockGetter level, BlockPos pos, BlockState state, FluidState fluid, EntityType<?> type,
			Operation<Boolean> original) {
		return original.call(level, pos, state, fluid, type) && !(level instanceof ServerLevel server && NightOut.isQuiet(server, pos));
	}
}
