package justfatlard.village_quests.util;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome.Precipitation;

/** Weather is one flag for the whole world: in a desert it "rains" with nothing falling, and up in the snow it is never rain. */
public final class Skies {
   private Skies() {}

   /** Whether bad weather here is rain, whatever the sky is doing now. */
   public static boolean canRain(Level world, BlockPos pos) {
      return falls(world, pos) == Precipitation.RAIN;
   }

   public static boolean isRaining(Level world, BlockPos pos) {
      return world.isRaining() && canRain(world, pos);
   }

   /** Rain or snow, coming down here now. */
   public static boolean isWet(Level world, BlockPos pos) {
      return world.isRaining() && falls(world, pos) != Precipitation.NONE;
   }

   public static boolean snowsAt(Level world, BlockPos pos) {
      return falls(world, pos) == Precipitation.SNOW;
   }

   private static Precipitation falls(Level world, BlockPos pos) {
      return world.getBiome(pos).value().getPrecipitationAt(pos, world.getSeaLevel());
   }
}
