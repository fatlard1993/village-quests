package justfatlard.village_quests.api;

import java.util.UUID;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.presence.PresenceTracker;
import justfatlard.village_quests.util.VillageChestSkins;
import justfatlard.village_quests.util.VillageLootChests;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;

public class VillageQuestsAPI {
   /**
    * Tell the village a chest is its own.
    *
    * <p>For anything that builds village property after worldgen. The chunk scan that normally
    * finds these only runs as a chunk loads, which a chest built into a town somebody is standing
    * in never does again - see {@link VillageLootChests#remember}.
    */
   public static void claimVillageChest(ServerLevel world, BlockPos pos) {
      if (VillageLootChests.remember(world, pos)) {
         VillageChestSkins.onDiscovered(world, java.util.List.of(pos));
      }
   }

   public static String getVillageName(BlockPos villageCenter) {
      if (villageCenter == null) {
         return null;
      } else {
         try {
            Village village = VillageQuests.getVillageManager().getVillageAtPosition(villageCenter);
            return village != null ? village.getName() : null;
         } catch (Exception var2) {
            return null;
         }
      }
   }

   /**
    * What the village calls this villager, naming it from the village's pool first if it has no
    * name yet. Server thread.
    */
   public static String villagerName(Villager villager) {
      VillageQuests.getNameManager().assignNameIfNeeded(villager);
      return VillageQuests.getNameManager().getName(villager);
   }

   /** Give a villager a new name, shown over its head and used in every conversation and quest. */
   public static void renameVillager(Villager villager, String name) {
      VillageQuests.getNameManager().setName(villager, name);
   }

   /**
    * Whether a player has been to the overworld village at a place, or has any standing there.
    * Always false from another dimension, where neither is recorded.
    */
   public static boolean knowsVillage(ServerPlayer player, BlockPos villageCenter) {
      ServerLevel overworld = player.level().getServer().overworld();
      Village village = VillageQuests.getVillageManager().getVillageAtPosition(overworld, villageCenter);
      if (village == null || player.level() != overworld) return false;
      return VillageQuests.getReputationManager().getReputation(player, village) != 0
         || PresenceTracker.getLastVisitTime(player, village) > 0;
   }

   public static int getPlayerReputation(ServerPlayer player, BlockPos villageCenter) {
      if (player != null && villageCenter != null) {
         try {
            return VillageQuests.getReputationManager().getReputation(player, villageCenter);
         } catch (Exception var3) {
            return 0;
         }
      } else {
         return 0;
      }
   }

   /** Thanks a player who may not be on, such as whoever paid for something that is only now finished. */
   public static boolean thankPlayer(ServerLevel world, UUID player, BlockPos villageCenter, int points) {
      Village village = world == null || player == null ? null : VillageQuests.getVillageManager().findNearestVillage(world, villageCenter);
      if (village == null) return false;
      VillageQuests.getReputationManager().modifyReputation(world, player, village, points);
      return true;
   }

   public static boolean modifyPlayerReputation(ServerPlayer player, BlockPos villageCenter, int amount, String reason) {
      if (player != null && villageCenter != null) {
         try {
            VillageQuests.getReputationManager().modifyReputation(player, villageCenter, amount);
            return true;
         } catch (Exception var5) {
            return false;
         }
      } else {
         return false;
      }
   }

   /**
    * Charge a player for things taken out of a village's stores. It uses up the goodwill they have
    * there and never more: the rest is owed, and what they give goes to that first.
    *
    * @return false if there is no village at that place
    */
   public static boolean takeSupplies(ServerPlayer player, BlockPos villageCenter, int points) {
      Village village = VillageQuests.getVillageManager().getVillageAtPosition(villageCenter);
      VillageQuests.getReputationManager().takeSupplies(player, village, points);
      return village != null;
   }

   /**
    * Thank a player for things given to a village's stores, or put back in them. Pays what they owe,
    * then returns the goodwill that taking cost them, then earns up to {@code most} as a gift.
    *
    * @return whether the village took any notice
    */
   public static boolean giveSupplies(ServerPlayer player, BlockPos villageCenter, int points, int most) {
      return VillageQuests.getReputationManager().giveSupplies(player, VillageQuests.getVillageManager().getVillageAtPosition(villageCenter), points, most);
   }

   /** What a player still owes a village for things taken out of its stores, in points. */
   public static int suppliesOwed(ServerPlayer player, BlockPos villageCenter) {
      return VillageQuests.getReputationManager().getOwed(player, VillageQuests.getVillageManager().getVillageAtPosition(villageCenter));
   }
}
