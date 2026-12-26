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
         "The golem's hurt. You can see the cracks from here. It won't let me close enough to help. It lets you close.",
         "It's been limping since the last raid. I tried to bring iron but it swung at me. I don't think it meant to. It's in pain.",
         "There's rust in the cracks now. Every morning more. It still patrols but slower. Much slower. It trusts you more than us."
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
         "I'll keep an eye on it. Check back sometime. Want to make sure it holds.", "Come by again. I want to see if it starts giving flowers out again."
      };
      return lines[ThreadLocalRandom.current().nextInt(lines.length)];
   }

   @Override
   public void onComplete(ServerPlayer player) {
      if (ThreadLocalRandom.current().nextFloat() < 0.15F) {
         this.gracefulFailure = true;
         VillagerQuest.recordGracefulFailure(this.villagerUuid, CreationQuest.CreationType.HEAL_GOLEM);
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName + ": \"You tried. We both did. ...It's not holding. The cracks came back overnight.\"");
      } else {
         String[] responses = new String[]{
            "It's standing straighter. I can see it from here. The cracks are closed.",
            "*watching from a distance* It turned its head toward me just now. First time in days.",
            "The children ran up to it this morning. It let them. *voice catches* It let them."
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
               "It gave a flower to the baker's kid today. First time since the raid. I watched from my window.",
               "I walked past it last night. It turned to look at me. Not a flinch. Just a look. That's enough."
            }
         );
      }

      this.completed = true;
   }


}
