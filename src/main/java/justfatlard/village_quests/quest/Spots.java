package justfatlard.village_quests.quest;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;

/** Places in a village to put things: out on open ground, or in its water. */
final class Spots {
   private static final int INDOORS = 6;

   private Spots() {}

   /** On the ground, not a roof, a treetop or water; the lowest of what was tried when nowhere near is any of those. */
   static BlockPos onGround(ServerLevel world, BlockPos center, int minDist, int maxDist) {
      ThreadLocalRandom rng = ThreadLocalRandom.current();
      BlockPos lowest = null;
      for (int attempt = 0; attempt < 40; attempt++) {
         int dx = rng.nextInt(minDist, maxDist + 1) * (rng.nextBoolean() ? 1 : -1);
         int dz = rng.nextInt(minDist, maxDist + 1) * (rng.nextBoolean() ? 1 : -1);
         BlockPos pos = world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, center.offset(dx, 0, dz));
         if (isGround(world, pos)) return pos;
         if (lowest == null || pos.getY() < lowest.getY()) lowest = pos;
      }
      return lowest;
   }

   /** Solid underfoot and solid all the way down as far as a room is deep. */
   static boolean isGround(ServerLevel world, BlockPos pos) {
      for (int down = 1; down <= INDOORS; down++) {
         if (!world.getBlockState(pos.below(down)).isSolidRender()) return down > 1 && !isRoom(world, pos.below(down));
      }
      return true;
   }

   private static boolean isRoom(ServerLevel world, BlockPos pos) {
      return world.getBlockState(pos).getCollisionShape(world, pos).isEmpty();
   }

   /** Open water at the surface, within this many blocks. */
   static List<BlockPos> water(ServerLevel world, BlockPos center, int within) {
      List<BlockPos> found = new ArrayList<>();
      for (int x = -within; x <= within; x += 2) {
         for (int z = -within; z <= within; z += 2) {
            BlockPos top = world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, center.offset(x, 0, z)).below();
            if (world.getFluidState(top).isSourceOfType(Fluids.WATER) && world.getBlockState(top.above()).isAir()) found.add(top);
         }
      }
      return found;
   }
}
