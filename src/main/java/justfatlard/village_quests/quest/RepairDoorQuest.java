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
      return this.requesterName + ": \"Zombies broke a door down. It's been standing open ever since, " + this.where + ". Can you hang a new one?\"";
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
      return "It's still open to the night. The doorway's " + this.where + ".";
   }

   static boolean hangs(ServerLevel world, BlockPos doorway) {
      return BlockPos.betweenClosedStream(doorway.offset(-1, -1, -1), doorway.offset(1, 1, 1))
         .anyMatch(pos -> world.getBlockState(pos).getBlock() instanceof DoorBlock);
   }

   @Override
   public void onComplete(ServerPlayer player) {
      String[] responses = new String[]{
         "Somebody will sleep safely again.", "Door's solid. That'll hold.", "I keep opening and closing it. My wife thinks I've lost my mind."
      };
      String response = responses[ThreadLocalRandom.current().nextInt(responses.length)];
      VillagerVoice.queue(player, this.villagerUuid, this.requesterName, response);
      this.scheduleAftermathLetter(
         player,
         new String[]{"The door closes properly now. Funny how much that matters.", "I caught myself testing the latch three times. Just to hear it click."}
      );
      this.completed = true;
   }
}
