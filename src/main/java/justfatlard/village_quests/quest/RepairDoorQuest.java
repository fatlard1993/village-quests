package justfatlard.village_quests.quest;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.DoorBlock;

class RepairDoorQuest extends CreationQuest {
   private final BlockPos doorLocation;
   private final String where;

   public RepairDoorQuest(String requesterName, UUID villagerUuid, BlockPos villageCenter, BlockPos doorLocation) {
      super(CreationQuest.CreationType.REPAIR_DOOR, requesterName, villagerUuid, 8);
      this.doorLocation = doorLocation;
      this.where = Bearing.from(villageCenter, doorLocation) + " of the village bell";
   }

   @Override
   public String getDescription() {
      return this.requesterName + ": \"Zombies broke a door down. It's " + this.where + ". Would you put a new one in?\"";
   }

   @Override
   public String getObjective() {
      return "put a new door where zombies broke one down, " + this.where
         + ", at x " + this.doorLocation.getX() + ", y " + this.doorLocation.getY() + ", z " + this.doorLocation.getZ();
   }

   @Override
   public boolean checkCompletion(ServerPlayer player) {
      return hangs(player.level(), this.doorLocation);
   }

   @Override
   public String getProgressHint(ServerPlayer player) {
      return "There's no door there yet. It's " + this.where + ".";
   }

   static boolean hangs(ServerLevel world, BlockPos doorway) {
      return BlockPos.betweenClosedStream(doorway.offset(-1, -1, -1), doorway.offset(1, 1, 1))
         .anyMatch(pos -> world.getBlockState(pos).getBlock() instanceof DoorBlock);
   }

   @Override
   public void onComplete(ServerPlayer player) {
      String[] responses = new String[]{
         "That's a good strong door. Thank you!",
         "Now the zombies can't get in. Thank you.",
         "I keep opening and closing it. It's lovely!"
      };
      String response = responses[ThreadLocalRandom.current().nextInt(responses.length)];
      VillagerVoice.queue(player, this.villagerUuid, this.requesterName, response);
      this.scheduleAftermathLetter(
         player,
         new String[]{
            "The new door is still holding. Thank you.",
            "A zombie knocked on the new door last night, and it couldn't get in!"
         }
      );
      this.completed = true;
   }
}
