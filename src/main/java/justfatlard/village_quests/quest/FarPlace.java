package justfatlard.village_quests.quest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;

/** Somewhere on dry land out from a village, chosen before anyone has been there. */
final class FarPlace {
   private FarPlace() {}

   /** A column that many blocks out along one of these directions, or null when every one of them ends in water. */
   static BlockPos pick(ServerLevel world, BlockPos village, List<Direction> ways, int nearest, int furthest) {
      var biomes = world.getChunkSource().getGenerator().getBiomeSource().createUncachedResolver(world.getChunkSource().randomState());
      List<Direction> shuffled = new ArrayList<>(ways);
      Collections.shuffle(shuffled);
      for (Direction way : shuffled) {
         int out = ThreadLocalRandom.current().nextInt(nearest, furthest + 1);
         for (int tried = 0; tried < 4; tried++) {
            BlockPos there = village.relative(way, nearest + (out - nearest + tried * 40) % (furthest - nearest + 1));
            Holder<Biome> biome = biomes.getNoiseBiome(there.getX() >> 2, world.getSeaLevel() >> 2, there.getZ() >> 2);
            if (!biome.is(BiomeTags.IS_OCEAN) && !biome.is(BiomeTags.IS_RIVER)) return there;
         }
      }
      return null;
   }

   /** The ground there, or null until its chunk is loaded: an unloaded one has no height to give. */
   static BlockPos ground(ServerLevel world, BlockPos column) {
      if (world.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(column.getX()), SectionPos.blockToSectionCoord(column.getZ())) == null) return null;
      return world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
   }
}
