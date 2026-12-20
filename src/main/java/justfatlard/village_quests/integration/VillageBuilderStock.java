package justfatlard.village_quests.integration;

import java.lang.reflect.Method;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Hands materials to Village Builder's stockpile for the village at a place, through its API by reflection. */
public final class VillageBuilderStock {
   private static final Logger LOGGER = LoggerFactory.getLogger("village-quests");
   private static Method donate;
   private static boolean resolved;

   private VillageBuilderStock() {}

   /** Gives the stack to the stockpile of the village at pos and returns how many it took: 0 when there is no village there or no Village Builder. */
   public static int give(ServerLevel level, BlockPos pos, ItemStack stack) {
      Method method = method();
      if (method == null) return 0;
      try {
         Object result = method.invoke(null, level, pos, List.of(stack.copy()));
         @SuppressWarnings("unchecked")
         List<ItemStack> accepted = (List<ItemStack>) result.getClass().getMethod("accepted").invoke(result);
         return accepted.stream().mapToInt(ItemStack::getCount).sum();
      } catch (ReflectiveOperationException | RuntimeException e) {
         LOGGER.error("Could not hand materials to Village Builder", e);
         return 0;
      }
   }

   private static synchronized Method method() {
      if (resolved) return donate;
      resolved = true;
      if (!FabricLoader.getInstance().isModLoaded("village-builder")) return null;
      try {
         donate = Class.forName("justfatlard.village_builder.api.VillageBuilderAPI")
            .getMethod("processDonatedMaterials", ServerLevel.class, BlockPos.class, List.class);
      } catch (ReflectiveOperationException e) {
         LOGGER.error("Village Builder's processDonatedMaterials not found (wrong version?)", e);
      }
      return donate;
   }
}
