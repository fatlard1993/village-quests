package justfatlard.village_quests.quest;

import justfatlard.village_quests.util.VillagerVoice;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public class MemorialQuest extends VillagerQuest {
   private static final Map<UUID, List<MemorialQuest.MemorialSite>> VILLAGE_MEMORIALS = new ConcurrentHashMap<>();
   private final String deceasedName;
   private final BlockPos memorialLocation;
   private final MemorialQuest.MemorialType memorialType;
   private static final int REACH = 16;
   private BlockPos marked;

   public static List<MemorialQuest.MemorialSite> getMemorials(UUID villageId) {
      return villageId == null ? null : VILLAGE_MEMORIALS.get(villageId);
   }

   public static void registerMemorial(UUID villageId, MemorialQuest.MemorialSite site) {
      if (villageId != null && site != null) {
         VILLAGE_MEMORIALS.computeIfAbsent(villageId, k -> new CopyOnWriteArrayList<>()).add(site);
      }
   }

   public static void clearMemorials() {
      VILLAGE_MEMORIALS.clear();
   }

   public MemorialQuest(String requesterName, UUID villagerUuid, String deceasedName, BlockPos memorialLocation, MemorialQuest.MemorialType memorialType) {
      super(VillagerQuest.QuestType.CREATION, requesterName, villagerUuid, 8);
      this.deceasedName = deceasedName;
      this.memorialLocation = memorialLocation;
      this.memorialType = memorialType;
   }

   @Override
   public String getDescription() {
      return switch (this.memorialType) {
         case FLOWERS -> this.pickFlowerDescription();
         case CAIRN -> this.pickCairnDescription();
         case CANDLE -> this.pickCandleDescription();
         default -> this.deceasedName + " has died. Would you help me remember them?";
      };
   }

   private String pickFlowerDescription() {
      String[] variants = new String[]{
         this.requesterName + ": \"" + this.deceasedName + " has died, and I miss them. Would you plant a flower near the bell to remember them by?\"",
         this.requesterName + ": \"" + this.deceasedName + " loved flowers. Now that they're gone, I'd like one growing near the bell. Would you plant it for me?\""
      };
      return variants[ThreadLocalRandom.current().nextInt(variants.length)];
   }

   private String pickCairnDescription() {
      String[] variants = new String[]{
         this.requesterName + ": \"" + this.deceasedName + " has died. Would you put a stone down near the bell, so that people remember them? Cobblestone will do.\"",
         this.requesterName + ": \"I want something that will last, to remember " + this.deceasedName + " by. Would you put a stone near the bell? Cobblestone will do.\""
      };
      return variants[ThreadLocalRandom.current().nextInt(variants.length)];
   }

   private String pickCandleDescription() {
      String[] variants = new String[]{
         this.requesterName + ": \"" + this.deceasedName + " has died. Would you light a candle or a lantern near the bell, to remember them by?\"",
         this.requesterName + ": \"" + this.deceasedName + " was scared of the dark. Would you put a candle or a lantern near the bell for them?\""
      };
      return variants[ThreadLocalRandom.current().nextInt(variants.length)];
   }

   @Override
   public long patienceMs() {
      return A_WEEK;
   }

   @Override
   public String getObjective() {
      if (this.marked != null) return "You've marked the place for " + this.deceasedName + ". Go back and tell " + this.requesterName + "";
      String what = switch (this.memorialType) {
         case FLOWERS -> "plant a flower";
         case CAIRN -> "put down a block of stone or cobblestone";
         case CANDLE -> "put down a candle, lantern or torch";
      };
      return what + " within " + REACH + " blocks of the village bell, to remember " + this.deceasedName + "";
   }

   @Override
   public boolean checkCompletion(ServerPlayer player) {
      return this.completed || this.marked != null;
   }

   /** Only what is put down for it: there is nearly always a torch or some cobblestone by the bell already. */
   @Override
   public boolean onPlaced(ServerPlayer player, BlockPos pos, BlockState placed) {
      if (this.marked != null || !Bearing.within(this.memorialLocation, pos, REACH) || !this.matchesMemorialType(placed.getBlock())) return false;
      this.marked = pos.immutable();
      return true;
   }

   private boolean matchesMemorialType(Block block) {
      switch (this.memorialType) {
         case FLOWERS:
            return isFlowerBlock(block);
         case CAIRN:
            return block == Blocks.COBBLESTONE || block == Blocks.STONE || block == Blocks.MOSSY_COBBLESTONE;
         case CANDLE:
            return isCandleOrLight(block);
         default:
            return false;
      }
   }

   private static boolean isFlowerBlock(Block block) {
      return block == Blocks.POPPY
         || block == Blocks.DANDELION
         || block == Blocks.BLUE_ORCHID
         || block == Blocks.ALLIUM
         || block == Blocks.AZURE_BLUET
         || block == Blocks.RED_TULIP
         || block == Blocks.ORANGE_TULIP
         || block == Blocks.WHITE_TULIP
         || block == Blocks.PINK_TULIP
         || block == Blocks.OXEYE_DAISY
         || block == Blocks.CORNFLOWER
         || block == Blocks.LILY_OF_THE_VALLEY
         || block == Blocks.WITHER_ROSE
         || block == Blocks.TORCHFLOWER
         || block == Blocks.SUNFLOWER
         || block == Blocks.LILAC
         || block == Blocks.ROSE_BUSH
         || block == Blocks.PEONY;
   }

   private static boolean isCandleOrLight(Block block) {
      return block == Blocks.CANDLE
         || block == Blocks.DYED_CANDLE.pick(DyeColor.WHITE)
         || block == Blocks.DYED_CANDLE.pick(DyeColor.ORANGE)
         || block == Blocks.DYED_CANDLE.pick(DyeColor.MAGENTA)
         || block == Blocks.DYED_CANDLE.pick(DyeColor.LIGHT_BLUE)
         || block == Blocks.DYED_CANDLE.pick(DyeColor.YELLOW)
         || block == Blocks.DYED_CANDLE.pick(DyeColor.LIME)
         || block == Blocks.DYED_CANDLE.pick(DyeColor.PINK)
         || block == Blocks.DYED_CANDLE.pick(DyeColor.GRAY)
         || block == Blocks.DYED_CANDLE.pick(DyeColor.LIGHT_GRAY)
         || block == Blocks.DYED_CANDLE.pick(DyeColor.CYAN)
         || block == Blocks.DYED_CANDLE.pick(DyeColor.PURPLE)
         || block == Blocks.DYED_CANDLE.pick(DyeColor.BLUE)
         || block == Blocks.DYED_CANDLE.pick(DyeColor.BROWN)
         || block == Blocks.DYED_CANDLE.pick(DyeColor.GREEN)
         || block == Blocks.DYED_CANDLE.pick(DyeColor.RED)
         || block == Blocks.DYED_CANDLE.pick(DyeColor.BLACK)
         || block == Blocks.TORCH
         || block == Blocks.WALL_TORCH
         || block == Blocks.LANTERN
         || block == Blocks.SOUL_LANTERN
         || block == Blocks.SOUL_TORCH
         || block == Blocks.SOUL_WALL_TORCH;
   }

   @Override
   public void onComplete(ServerPlayer player) {
      String memorialWord = switch (this.memorialType) {
         case FLOWERS -> "flowers";
         case CAIRN -> "stone";
         case CANDLE -> "light";
         default -> "memorial";
      };
      String[] responses = new String[]{
            "I went to look at it, and it helped.",
            "They'd have told us not to make a fuss.",
            "I'll stop there every morning."
         };
      String response = responses[ThreadLocalRandom.current().nextInt(responses.length)];
      VillagerVoice.queueBeats(player, this.villagerUuid, this.requesterName, java.util.List.of(
         response,
         "Thank you. I couldn't have done it by myself."
      ));
      VillagerMemory.recordMemory(this.villagerUuid, VillagerMemory.MemoryType.HOME_REBUILT);
      ServerLevel village = player.level();
      if (village instanceof ServerLevel) {
         Village villagex = VillageQuests.getVillageManager().findNearestVillage(village, this.memorialLocation);
         if (villagex != null) {
            registerMemorial(
               villagex.getId(), new MemorialQuest.MemorialSite(this.marked == null ? this.memorialLocation : this.marked, this.deceasedName, this.memorialType, village.getGameTime())
            );
         }
      }

      this.scheduleAftermathMail(player, memorialWord);
      this.completed = true;
   }

   private void scheduleAftermathMail(ServerPlayer player, String memorialWord) {
      String[] variants = switch (this.memorialType) {
         case FLOWERS -> new String[]{
            "Somebody has planted more flowers next to the one you planted for " + this.deceasedName + ". It looks lovely.",
            "There was a bee on the flower you planted for " + this.deceasedName + " this morning. I watched it for a while."
         };
         case CAIRN -> new String[]{
            "I visited the stone you put down for " + this.deceasedName + " this morning. It helps to have somewhere to go.",
            "Somebody left a poppy on the stone for " + this.deceasedName + ". I don't know who it was, but it was kind of them."
         };
         case CANDLE -> new String[]{
            "I sat by the light you put up for " + this.deceasedName + " last night. Thank you for doing that.",
            "Everybody can see the light you put up for " + this.deceasedName + ". People stop there to talk about them."
         };
         default -> new String[]{"I visited it again today. Thank you for your help."};
      };
      String content = variants[ThreadLocalRandom.current().nextInt(variants.length)] + "\n\n" + this.requesterName;
      QuestCompletionMailSystem.scheduleCreationAftermathLetter(player, this.requesterName, this.villagerUuid, content);
   }

   public static MemorialQuest tryGenerateMemorial(Villager villager, String villagerName, UUID villagerUuid, ServerLevel world, Village village) {
      if (!WitnessedDeathTracker.isGrieving(villagerUuid)) {
         return null;
      } else if (VillagerMemory.hasMemory(villagerUuid, VillagerMemory.MemoryType.HOME_REBUILT)) {
         return null;
      } else if (ThreadLocalRandom.current().nextFloat() >= 0.12F) {
         return null;
      } else {
         String deceasedName = WitnessedDeathTracker.getVillageGriefName();
         if (deceasedName == null || "the fire".equals(deceasedName)) return null;

         BlockPos center = village.getCenter();
         int offsetX = ThreadLocalRandom.current().nextInt(-5, 6);
         int offsetZ = ThreadLocalRandom.current().nextInt(-5, 6);
         BlockPos memorialLocation = center.offset(offsetX, 0, offsetZ);
         MemorialQuest.MemorialType[] types = MemorialQuest.MemorialType.values();
         MemorialQuest.MemorialType memorialType = types[ThreadLocalRandom.current().nextInt(types.length)];
         return new MemorialQuest(villagerName, villagerUuid, deceasedName, memorialLocation, memorialType);
      }
   }

   public record MemorialSite(BlockPos location, String deceasedName, MemorialQuest.MemorialType type, long placedTime) {
   }

   public static enum MemorialType {
      FLOWERS,
      CAIRN,
      CANDLE;
   }
}
