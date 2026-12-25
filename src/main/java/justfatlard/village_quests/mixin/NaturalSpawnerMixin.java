package justfatlard.village_quests.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import justfatlard.village_quests.gathering.NightOut;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Nothing hostile appears round a village out under the full moon, an outpost's ground included. */
@Mixin(NaturalSpawner.class)
public abstract class NaturalSpawnerMixin {
	@ModifyReturnValue(method = "mobsAt", at = @At("RETURN"))
	private static WeightedList<SpawnerData> villageQuests$quietNight(WeightedList<SpawnerData> mobs, ServerLevel level,
			StructureManager structures, ChunkGenerator generator, MobCategory category, BlockPos pos) {
		return category == MobCategory.MONSTER && NightOut.isQuiet(level, pos) ? WeightedList.of() : mobs;
	}
}
