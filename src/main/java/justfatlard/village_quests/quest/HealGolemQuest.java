package justfatlard.village_quests.quest;

import java.util.Comparator;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.reputation.ReputationEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;

class HealGolemQuest extends CreationQuest {
   private static final float MENDED = 0.75F;
   private final UUID golem;

   public HealGolemQuest(String requesterName, UUID villagerUuid, UUID golem) {
      super(CreationQuest.CreationType.HEAL_GOLEM, requesterName, villagerUuid, 12);
      this.golem = golem;
   }

   @Override
   public String getDescription() {
      String[] descriptions = new String[]{
         "Our golem is hurt. It won't let me near it, but it might let you. Would you use some iron ingots on it?",
         "The golem has cracks all over it. Iron ingots will fix them. Would you do it? I'm scared of it.",
         "The golem is badly hurt, and it keeps us safe. Would you take it some iron ingots?"
      };
      return this.requesterName + ": \"" + descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)] + "\"";
   }

   @Override
   public String getObjective() {
      return "the village golem is cracked and hurting: use iron ingots on it until the cracks close, four at most";
   }

   /** The village's most hurt golem, or null when none is hurt enough to need help. */
   static IronGolem hurtNear(ServerLevel world, BlockPos villageCenter) {
      return world.getEntities(EntityTypeTest.forClass(IronGolem.class), new AABB(villageCenter).inflate(48.0), g -> !isMended(g))
         .stream().min(Comparator.comparingDouble(IronGolem::getHealth)).orElse(null);
   }

   static boolean isMended(IronGolem golem) {
      return golem.getHealth() > golem.getMaxHealth() * MENDED;
   }

   static boolean isMended(ServerLevel world, UUID golem) {
      return world.getEntity(golem) instanceof IronGolem found && found.isAlive() && isMended(found);
   }

   static String howItLooks(ServerLevel world, UUID golem) {
      if (!(world.getEntity(golem) instanceof IronGolem found) || !found.isAlive()) return "I can't see it from here. Is it still out there?";
      return found.getHealth() > found.getMaxHealth() * 0.5F
         ? "It's looking better. One more ingot should do it."
         : "The cracks haven't closed yet. It needs more iron. Go right up and press the ingots in.";
   }

   @Override
   public boolean checkCompletion(ServerPlayer player) {
      return isMended(player.level(), this.golem);
   }

   @Override
   public String getProgressHint(ServerPlayer player) {
      return howItLooks(player.level(), this.golem);
   }

   @Override
   public String getAnticipationLine() {
      String[] lines = new String[]{
            "I'll keep an eye on it. Come back and see how it's doing.",
            "Come by again. It gives out flowers when it's feeling well."
         };
      return lines[ThreadLocalRandom.current().nextInt(lines.length)];
   }

   @Override
   public void onComplete(ServerPlayer player) {
      if (ThreadLocalRandom.current().nextFloat() < 0.15F) {
         this.gracefulFailure = true;
         VillagerQuest.recordGracefulFailure(this.villagerUuid, CreationQuest.CreationType.HEAL_GOLEM);
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName + ": \"The cracks came back overnight. Thank you for trying, though.\"");
      } else {
         String[] responses = new String[]{
            "The cracks are gone! Thank you.",
            "It looks so much better. We're all safer now.",
            "The children ran up to it this morning, and it let them. It must be feeling better."
         };
         String response = responses[ThreadLocalRandom.current().nextInt(responses.length)];
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, response);
         String anticipation = this.getAnticipationLine();
         if (anticipation != null) {
            VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName + ": " + anticipation);
         }
      }

      VillagerMemory.recordMemory(this.villagerUuid, VillagerMemory.MemoryType.GOLEM_HEALED);
      ServerLevel var5 = player.level();
      if (var5 instanceof ServerLevel) {
         Village village = VillageQuests.getVillageManager().findNearestVillage(var5, player.blockPosition());
         if (village != null) {
            VillageQuests.getReputationManager().applyReputationEvent(player, village, ReputationEvent.NOTABLE_ACTION);
         }
      }

      if (!this.gracefulFailure) {
         this.scheduleAftermathLetter(
            player,
            new String[]{
            "The golem gave a flower to one of the children today. It must be feeling better.",
            "I walked past the golem last night and it's still doing well. Thank you."
         }
         );
      }

      this.completed = true;
   }


}
