package justfatlard.village_quests.quest;

import justfatlard.village_quests.util.Skies;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.lore.LoreFragment;
import justfatlard.village_quests.lore.LoreRepository;
import justfatlard.village_quests.reputation.ReputationEvent;
import net.minecraft.server.level.ServerLevel;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;

class ProfessionFetchQuest extends FetchItemQuest {
   private final String professionId;

   ProfessionFetchQuest(String requesterName, UUID villagerUuid, Item requiredItem, int amount, int reputationShift, String flavor, String professionId) {
      super(requesterName, villagerUuid, requiredItem, amount, reputationShift, flavor);
      this.professionId = professionId;
   }

   @Override
   public boolean checkCompletion(ServerPlayer player) {
      if (!super.checkCompletion(player)) {
         return false;
      } else {
         return this.professionId.equals("cleric") ? this.checkClericProximity(player) : true;
      }
   }

   @Override
   public void onComplete(ServerPlayer player) {
      String var2 = this.professionId;
      switch (var2) {
         case "farmer":
            this.completeFarmer(player);
            break;
         case "cleric":
            if (this.requiredItem != Items.NETHER_WART
               && this.requiredItem != Items.SPIDER_EYE
               && this.requiredItem != Items.BLAZE_POWDER
               && this.requiredItem != Items.GHAST_TEAR) {
               super.onComplete(player);
            } else {
               VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName + ": \"Thank you! Now I can finish my potion.\"");
               this.takeAsked(player);
               this.completed = true;
               this.plantFollowUps(player);
            }
            break;
         case "fisherman":
            this.completeFisherman(player);
            break;
         case "librarian":
            this.completeLibrarian(player);
            break;
         case "toolsmith":
         case "weaponsmith":
         case "armorer":
            this.completeSmith(player);
            break;
         default:
            super.onComplete(player);
      }
   }

   private boolean checkClericProximity(ServerPlayer player) {
      ServerLevel searchBox = player.level();
      if (searchBox instanceof ServerLevel) {
         AABB var5 = new AABB(player.blockPosition()).inflate(64.0);
         List<Villager> found = searchBox.getEntities(EntityTypeTest.forClass(Villager.class), var5, v -> v.getUUID().equals(this.villagerUuid));
         return found.isEmpty() ? true : found.getFirst().distanceToSqr(player) <= 256.0;
      } else {
         return true;
      }
   }

   private void completeFarmer(ServerPlayer player) {
      ServerLevel time = player.level();
      String line;
      if (time instanceof ServerLevel) {
         long timex = time.getOverworldClockTime() % 24000L;
         if (timex < 6000L) {
            String[] early = new String[]{
            "You're early! Thank you.",
            "That was quick. I can get to work this morning.",
            "Thank you. That's my morning sorted."
         };
            line = this.requesterName + ": " + early[ThreadLocalRandom.current().nextInt(early.length)];
         } else if (timex > 12000L) {
            String[] late = new String[]{
            "Thank you for coming so late.",
            "I thought you'd come tomorrow! Thank you.",
            "Thank you. I'll use it first thing in the morning."
         };
            line = this.requesterName + ": " + late[ThreadLocalRandom.current().nextInt(late.length)];
         } else {
            String[] mid = new String[]{
            "Thank you! I can use this straight away.",
            "That's just what I needed.",
            "Thank you. I'll get to work."
         };
            line = this.requesterName + ": " + mid[ThreadLocalRandom.current().nextInt(mid.length)];
         }
      } else {
         line = this.requesterName + ": Thank you! I can use this straight away.";
      }

      VillagerVoice.queue(player, this.villagerUuid, this.requesterName, line);
      this.takeAsked(player);
      this.completed = true;
      this.plantFollowUps(player);
   }

   private void completeFisherman(ServerPlayer player) {
      ServerLevel world = player.level();
      boolean raining = Skies.isRaining(world, player.blockPosition());
      if (raining) {
         String[] rainLines = new String[]{
            "You came out in the rain for this? Thank you!",
            "You're soaked! Thank you for bringing it.",
            "The fishing's good in the rain. Thank you for this."
         };
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName + ": " + rainLines[ThreadLocalRandom.current().nextInt(rainLines.length)]);
         ServerLevel village = player.level();
         if (village instanceof ServerLevel) {
            Village villagex = VillageQuests.getVillageManager().findNearestVillage(village, player.blockPosition());
            if (villagex != null) {
               VillageQuests.getReputationManager().applyReputationEvent(player, villagex, ReputationEvent.HELPFUL_ACTION);
            }
         }
      } else {
         String[] dryLines = new String[]{
            "Thank you! That looks good.",
            "I hadn't caught a thing all morning. Thank you!",
            "That's a big help. Thank you."
         };
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName + ": " + dryLines[ThreadLocalRandom.current().nextInt(dryLines.length)]);
      }

      this.takeAsked(player);
      this.completed = true;
      this.plantFollowUps(player);
   }

   private void completeLibrarian(ServerPlayer player) {
      String[] lines = new String[]{
            "Thank you! I can get on with my work now.",
            "I've been waiting for this. Thank you!",
            "Thank you. Put it down anywhere you can find a space."
         };
      VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName + ": " + lines[ThreadLocalRandom.current().nextInt(lines.length)]);
      if (ThreadLocalRandom.current().nextDouble() < 0.4) {
         String loreText = this.pickRandomLibrarianLore();
         if (loreText != null) {
            VillagerVoice.queueBeats(player, this.villagerUuid, this.requesterName, java.util.List.of("Here's something I read about.", loreText));
         }
      }

      this.takeAsked(player);
      this.completed = true;
      this.plantFollowUps(player);
   }

   private void completeSmith(ServerPlayer player) {
      String[] lines = new String[]{
            "Thank you. This is good quality.",
            "Now I can light the forge again. Thank you!",
            "Just in time! I have a lot of orders."
         };
      VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName + ": " + lines[ThreadLocalRandom.current().nextInt(lines.length)]);
      ItemStack mainHand = player.getMainHandItem();
      if (!mainHand.isEmpty() && mainHand.isDamageableItem()) {
         int maxDamage = mainHand.getMaxDamage();
         int remaining = maxDamage - mainHand.getDamageValue();
         float durabilityPercent = (float)remaining / maxDamage;
         if (durabilityPercent < 0.25F) {
            String toolName = mainHand.getHoverName().getString().toLowerCase();
            VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName + ": Your " + toolName + " is nearly broken. You should repair it soon.");
         }
      }

      this.takeAsked(player);
      this.completed = true;
      this.plantFollowUps(player);
   }

   private String pickRandomLibrarianLore() {
      Set<LoreFragment.Topic> topics = LoreRepository.getKnownTopics("librarian");
      if (topics.isEmpty()) {
         return null;
      } else {
         LoreFragment.Topic[] topicArray = topics.toArray(new LoreFragment.Topic[0]);
         LoreFragment.Topic picked = topicArray[ThreadLocalRandom.current().nextInt(topicArray.length)];
         LoreFragment fragment = LoreRepository.getRelevantLore("librarian", picked);
         return fragment == null ? null : fragment.getLoreForReputation(30, this.requesterName, RandomSource.create());
      }
   }


}
