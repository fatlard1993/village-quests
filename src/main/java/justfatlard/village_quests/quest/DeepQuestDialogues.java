package justfatlard.village_quests.quest;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import justfatlard.village_quests.util.VillagerVoice;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.lore.ContextualLoreManager;
import justfatlard.village_quests.manager.DialogueManager;
import justfatlard.village_quests.manager.QuestImpactTracker;
import justfatlard.village_quests.manager.RecentActionsMemory;
import justfatlard.village_quests.util.InventoryHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Plane;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;

public class DeepQuestDialogues {
   private static String pickVariant(String... variants) {
      return variants[ThreadLocalRandom.current().nextInt(variants.length)];
   }

   /** Lines said in one breath, held for the manager to show a screen at a time. */
   private static void tell(DeepQuest quest, ServerPlayer player, String... lines) {
      VillagerVoice.queueBeats(player, quest.villagerUuid, quest.requesterName, List.of(lines));
   }

   public static boolean isContrarian(Villager villager) {
      if (villager.level() instanceof ServerLevel sw) {
         Village village = VillageQuests.getVillageManager().findNearestVillage(sw, villager.blockPosition());
         return village == null ? false : ContextualLoreManager.isContrarianVillager(villager, village.getCenter());
      } else {
         return false;
      }
   }

   public static DeepQuest getRandomDeepQuest(String villagerName, UUID villagerUuid, Villager villager) {
      if (villager == null) {
         return getRandomDeepQuest(villagerName, villagerUuid);
      } else if (isContrarian(villager)) {
         return new DeepQuestDialogues.ContrarianDoubtQuest(villagerName, villagerUuid);
      } else if (villager.getVillagerData().profession().is(VillagerProfession.NITWIT)) {
         return new DeepQuestDialogues.NitwitQuest(villagerName, villagerUuid);
      } else {
         if (villager.level() instanceof ServerLevel lastWordsSw) {
            Village lastWordsVillage = VillageQuests.getVillageManager().findNearestVillage(lastWordsSw, villager.blockPosition());
            if (lastWordsVillage != null) {
               for (ServerPlayer onlinePlayer : lastWordsSw.getServer().getPlayerList().getPlayers()) {
                  QuestChainSeeds.ChainSeed lastWordsSeed = QuestChainSeeds.checkForLastWordsBloom(
                     lastWordsVillage.getId(), onlinePlayer.getUUID(), villagerUuid
                  );
                  if (lastWordsSeed != null
                     && QuestChainSeeds.generateLastWordsQuest(lastWordsSeed, villager, villagerName, lastWordsVillage) instanceof DeepQuest dq) {
                     return dq;
                  }
               }
            }
         }

         if (villager.level() instanceof ServerLevel sw) {
            AABB searchBox = new AABB(villager.blockPosition()).inflate(32.0);
            boolean golemNearby = !sw.getEntities(EntityTypeTest.forClass(IronGolem.class), searchBox, g -> true).isEmpty();
            if (golemNearby && ThreadLocalRandom.current().nextFloat() < 0.3F) {
               return new DeepQuestDialogues.IronGolemQuest(villagerName, villagerUuid);
            }
         }

         return rollGeneralPool(villagerName, villagerUuid, villager);
      }
   }

   public static DeepQuest getRandomDeepQuest(String villagerName, UUID villagerUuid) {
      return rollGeneralPool(villagerName, villagerUuid, null);
   }

   private static DeepQuest rollGeneralPool(String villagerName, UUID villagerUuid, Villager villager) {
      boolean collectorBlocked = false;
      if (villager != null) {
         boolean selfIsCollector = VillagerMemory.hasStrongMemory(villagerUuid, VillagerMemory.MemoryType.ROCK_STAGE_1)
            || VillagerMemory.hasStrongMemory(villagerUuid, VillagerMemory.MemoryType.ROCK_STAGE_2)
            || VillagerMemory.hasStrongMemory(villagerUuid, VillagerMemory.MemoryType.ROCK_STAGE_3)
            || VillagerMemory.hasStrongMemory(villagerUuid, VillagerMemory.MemoryType.FLOWER_STAGE_1)
            || VillagerMemory.hasStrongMemory(villagerUuid, VillagerMemory.MemoryType.FLOWER_STAGE_2)
            || VillagerMemory.hasStrongMemory(villagerUuid, VillagerMemory.MemoryType.FLOWER_STAGE_3);
         if (!selfIsCollector) {
            collectorBlocked = hasCollectorInVillage(villager);
         }
      }

      int totalSlots = 22;

      for (int attempt = 0; attempt < 4; attempt++) {
         int roll = ThreadLocalRandom.current().nextInt(totalSlots);
         boolean isCollectorRoll = roll == 18 || roll == 19;
         if (!isCollectorRoll || !collectorBlocked || attempt >= 3) {
            if (isCollectorRoll && collectorBlocked) {
               roll = 0;
            }
            return (DeepQuest)(switch (roll) {
               case 0 -> new DeepQuestDialogues.RaidTraumaQuest(villagerName, villagerUuid);
               case 1 -> new DeepQuestDialogues.ExistentialQuest(villagerName, villagerUuid);
               case 2 -> new DeepQuestDialogues.ZombificationFearQuest(villagerName, villagerUuid);
               case 3 -> new DeepQuestDialogues.CreeperTraumaQuest(villagerName, villagerUuid);
               case 4 -> new DeepQuestDialogues.EndCuriosityQuestV2(villagerName, villagerUuid);
               case 5 -> new DeepQuestDialogues.NetherFearQuest(villagerName, villagerUuid);
               case 6 -> new DeepQuestDialogues.RespawnPhilosophyQuest(villagerName, villagerUuid);
               case 7 -> new DeepQuestDialogues.PhantomNightmareQuest(villagerName, villagerUuid);
               case 8 -> new DeepQuestDialogues.WitchTransformationQuest(villagerName, villagerUuid);
               case 9 -> new DeepQuestDialogues.ZombieCureQuest(villagerName, villagerUuid);
               case 10 -> new DeepQuestDialogues.WanderingTraderQuest(villagerName, villagerUuid);
               case 11 -> new DeepQuestDialogues.ChildGrowthQuest(villagerName, villagerUuid);
               case 12 -> new DeepQuestDialogues.MusicDiscQuestV2(villagerName, villagerUuid);
               case 13 -> new DeepQuestDialogues.BedDisputeQuest(villagerName, villagerUuid);
               case 14 -> new DeepQuestDialogues.SilentGriefQuest(villagerName, villagerUuid);
               case 15 -> new DeepQuestDialogues.RestlessPrideQuest(villagerName, villagerUuid);
               case 16 -> new DeepQuestDialogues.SunsetWatchQuest(villagerName, villagerUuid);
               case 17 -> new DeepQuestDialogues.MemorialTreeQuest(villagerName, villagerUuid);
               case 18 -> new DeepQuestDialogues.RockCollectorQuest(villagerName, villagerUuid, 1);
               case 19 -> new DeepQuestDialogues.FlowerCollectorQuest(villagerName, villagerUuid, 1);
               case 20 -> new DeepQuestDialogues.CollectorDebateQuest(villagerName, villagerUuid);
               default -> new DeepQuestDialogues.ChickenCountQuest(villagerName, villagerUuid);
            });
         }
      }

      return new DeepQuestDialogues.RaidTraumaQuest(villagerName, villagerUuid);
   }

   public static boolean hasCollectorInVillage(Villager villager) {
      if (!(villager.level() instanceof ServerLevel sw)) {
         return false;
      } else {
         Village village = VillageQuests.getVillageManager().findNearestVillage(sw, villager.blockPosition());
         if (village == null) {
            return false;
         } else {
            UUID selfUuid = villager.getUUID();
            AABB searchBox = new AABB(village.getCenter()).inflate(64.0);

            for (Villager v : sw.getEntities(EntityTypeTest.forClass(Villager.class), searchBox, vx -> !vx.getUUID().equals(selfUuid))) {
               UUID uuid = v.getUUID();
               if (VillagerMemory.hasStrongMemory(uuid, VillagerMemory.MemoryType.ROCK_STAGE_1)
                  || VillagerMemory.hasStrongMemory(uuid, VillagerMemory.MemoryType.ROCK_STAGE_2)
                  || VillagerMemory.hasStrongMemory(uuid, VillagerMemory.MemoryType.ROCK_STAGE_3)
                  || VillagerMemory.hasStrongMemory(uuid, VillagerMemory.MemoryType.FLOWER_STAGE_1)
                  || VillagerMemory.hasStrongMemory(uuid, VillagerMemory.MemoryType.FLOWER_STAGE_2)
                  || VillagerMemory.hasStrongMemory(uuid, VillagerMemory.MemoryType.FLOWER_STAGE_3)) {
                  return true;
               }
            }

            return false;
         }
      }
   }

   public static MemorialQuest tryGenerateMemorialQuest(Villager villager, String villagerName, UUID villagerUuid, ServerLevel world, Village village) {
      return MemorialQuest.tryGenerateMemorial(villager, villagerName, villagerUuid, world, village);
   }

   public static String getNitwitObservation(ServerLevel world, Village village, Villager nitwit, ServerPlayer player) {
      if (world != null && village != null) {
         ThreadLocalRandom rng = ThreadLocalRandom.current();
         List<String> candidates = new ArrayList<>();
         String secretSubject = DialogueManager.getSecretSubjectInVillage(world, village);
         if (secretSubject != null) {
            String obs = getNitwitSecretHint(secretSubject, rng);
            if (obs != null) {
               candidates.add(obs);
            }
         }

         String questRef = getNitwitQuestReference(player, village, rng);
         if (questRef != null) {
            candidates.add(questRef);
         }

         String ambientObs = getNitwitAmbientObservation(village, rng);
         if (ambientObs != null) {
            candidates.add(ambientObs);
         }

         String memorialObs = getMemorialDialogueObservation(village.getId(), rng);
         if (memorialObs != null) {
            candidates.add(memorialObs);
         }

         candidates.add(getGeneralNitwitObservation(rng));
         List<String> contextual = candidates.subList(0, Math.max(0, candidates.size() - 1));
         String general = candidates.get(candidates.size() - 1);
         return !contextual.isEmpty() && rng.nextDouble() < 0.7 ? contextual.get(rng.nextInt(contextual.size())) : general;
      } else {
         return null;
      }
   }

   private static String getNitwitSecretHint(String subjectName, ThreadLocalRandom rng) {
      String[] hints = new String[]{
            "I saw " + subjectName + " sneaking about last night. I think they have a secret.",
            subjectName + " keeps going out late at night. I don't know why.",
            "I think " + subjectName + " is hiding something. I haven't asked what it is.",
            subjectName + " keeps looking over their shoulder. I've seen them do it three times!"
         };
      return hints[rng.nextInt(hints.length)];
   }

   private static String getNitwitQuestReference(ServerPlayer player, Village village, ThreadLocalRandom rng) {
      for (RecentActionsMemory.PlayerAction action : RecentActionsMemory.getRecentActions(player)) {
         if (action.type == RecentActionsMemory.ActionType.QUEST_COMPLETED) {
            String detail = action.details;
            if (detail != null && !detail.isEmpty()) {
               String[] refs = new String[]{
            "I saw you help " + detail + ". That was nice of you.",
            "You helped " + detail + "! I was watching.",
            "I waved at you when you were helping " + detail + ". You were too busy to see me."
         };
               return refs[rng.nextInt(refs.length)];
            }
         }

         if (action.type == RecentActionsMemory.ActionType.HELPED_BUILD) {
            String[] refs = new String[]{
            "I saw you building! I wanted to help, but I always hit my thumb.",
            "You're good at building things. I like to watch."
         };
            return refs[rng.nextInt(refs.length)];
         }
      }

      if (village != null && QuestImpactTracker.getEligibleImpactDialogue(village.getId()) != null) {
         String[] refs = new String[]{
            "The village looks better since you came. I've walked all round it to check.",
            "Things are nicer here now. You did that!"
         };
         return refs[rng.nextInt(refs.length)];
      } else {
         return null;
      }
   }

   private static String getNitwitAmbientObservation(Village village, ThreadLocalRandom rng) {
      if (village == null) {
         return null;
      } else {
         Set<String> observations = DialogueManager.getVillageObservations(village.getId());
         if (observations != null && !observations.isEmpty()) {
            List<String> problems = new ArrayList<>(observations);
            String problem = problems.get(rng.nextInt(problems.size()));

            return switch (problem) {
               case DialogueManager.OBS_DARK_PATHS -> pickVariant(
            "It's dark along the path at night. Somebody should put some torches up.",
            "I counted the dark patches on the path last night. There are seven!",
            "I tripped over on the path again. It's too dark there."
         );
               case DialogueManager.OBS_BROKEN_FENCES -> pickVariant(
            "The fence is broken! I tried to mend it, and now it's more broken.",
            "Something got in through the gap in the fence last night. I heard it.",
            "The animals keep getting out through the gap in the fence. I tried standing in it, but they went round me."
         );
               case DialogueManager.OBS_UNLIT_HOUSES -> pickVariant(
            "One of the houses has no light inside. It must be very dark in there.",
            "Somebody's house has no torches in it. I'd be scared to sleep there."
         );
               default -> null;
            };
         } else {
            return null;
         }
      }
   }

   private static String getGeneralNitwitObservation(ThreadLocalRandom rng) {
      String[] observations = new String[]{
            "The iron golem looked at me yesterday. I think we're friends now.",
            "I counted the stars last night. I got to forty-seven, and then I lost my place.",
            "I think the cats know something we don't. They won't tell me what.",
            "I tried to make friends with a spider once. It didn't want to.",
            "I found a flower that nobody planted!",
            "The chickens take turns at the water. I've been watching them.",
            "I watched a bee for an hour today. It was very busy.",
            "Somebody dropped a carrot yesterday and it's still there. I check on it every morning.",
            "I waved at the wandering trader. He didn't wave back, but his llama looked at me.",
            "The moon was bigger last night. I'm sure it was!",
            "I followed a pig all morning. It didn't go anywhere.",
            "I asked a sheep its name. It said 'baa'."
         };
      return observations[rng.nextInt(observations.length)];
   }

   public static String getQuestCrossReference(ServerPlayer player, Village village) {
      if (player != null && village != null) {
         ThreadLocalRandom rng = ThreadLocalRandom.current();
         if (rng.nextDouble() >= 0.2) {
            return null;
         } else {
            List<RecentActionsMemory.PlayerAction> recent = RecentActionsMemory.getRecentActions(player);
            boolean hasQuestCompletion = false;
            boolean hasHelpedBuild = false;

            for (RecentActionsMemory.PlayerAction action : recent) {
               if (action.type == RecentActionsMemory.ActionType.HELPED_BUILD) {
                  hasHelpedBuild = true;
               }

               if (action.type == RecentActionsMemory.ActionType.QUEST_COMPLETED) {
                  hasQuestCompletion = true;
               }
            }

            if (hasHelpedBuild) {
               return pickVariant(
            "That house you built is lovely. There's something else you could help with. ",
            "The village looks better thanks to you. Could I ask you for something? ",
            "You've been good to us. Could you help again? "
         );
            } else {
               return hasQuestCompletion
                  ? pickVariant(
            "You helped us before, so I thought I'd ask you. ",
            "You were a big help last time. Could you help again? ",
            "People say you do what you promise. ",
            "Things have been better since you helped us last time. "
         )
                  : null;
            }
         }
      } else {
         return null;
      }
   }

   public static String getMemorialDialogueObservation(UUID villageId, ThreadLocalRandom rng) {
      List<MemorialQuest.MemorialSite> memorials = MemorialQuest.getMemorials(villageId);
      if (memorials != null && !memorials.isEmpty()) {
         MemorialQuest.MemorialSite site = memorials.get(rng.nextInt(memorials.size()));
         String name = site.deceasedName();

         String typeWord = switch (site.type()) {
            case FLOWERS -> "flowers";
            case CAIRN -> "stone marker";
            case CANDLE -> "candle";
            default -> "memorial";
         };
         String[] observations = new String[]{
            "I visit the " + typeWord + " for " + name + " sometimes. I think " + name + " would like that.",
            "The " + typeWord + " for " + name + " is still there. I check every morning.",
            "There was a cat sitting by the " + typeWord + " for " + name + " this morning. I sat with it for a while.",
            "I miss " + name + ". They were nice to me."
         };
         return observations[rng.nextInt(observations.length)];
      } else {
         return null;
      }
   }

   public static String getMemorialGossip(UUID villageId) {
      List<MemorialQuest.MemorialSite> memorials = MemorialQuest.getMemorials(villageId);
      if (memorials != null && !memorials.isEmpty()) {
         ThreadLocalRandom rng = ThreadLocalRandom.current();
         if (rng.nextDouble() >= 0.08) {
            return null;
         } else {
            MemorialQuest.MemorialSite site = memorials.get(rng.nextInt(memorials.size()));
            String name = site.deceasedName();
            String[] gossip = new String[]{
            "I walked past the place where we remember " + name + " today. I stopped for a minute.",
            "One of the children asked me about " + name + " today. I told them what I could.",
            "I still miss " + name + ". It's good to have somewhere to go and remember them."
         };
            return gossip[rng.nextInt(gossip.length)];
         }
      } else {
         return null;
      }
   }

   private static Set<VillagerMemory.MemoryType> collectNearbyMemories(List<Villager> villagers) {
      Set<VillagerMemory.MemoryType> all = new HashSet<>();

      for (Villager v : villagers) {
         all.addAll(VillagerMemory.getMemories(v.getUUID()));
      }

      return all;
   }

   public static class BedDisputeQuest extends DeepQuest {
      private Standing beds;

      public BedDisputeQuest(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
      }

      @Override
      public void onAccept(ServerPlayer player) {
         ServerLevel village = player.level();
         if (village instanceof ServerLevel) {
            Village villagex = VillageQuests.getVillageManager().findNearestVillage(village, player.blockPosition());
            if (villagex != null) {
               this.beds = new Standing(villagex.getCenter(), Standing.BEDS);
               this.beds.startFrom(village);
            }
         }
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + DeepQuestDialogues.pickVariant(
            "Somebody has taken my bed, and I'm too shy to ask for it back. Would you put a new one near the bell for me?",
            "I've slept on the floor for three nights because somebody else is in my bed. Would you put another bed near the bell?",
            "A new villager took my bed. They need one too, so I don't want to argue. Could you put a new bed near the bell?"
         ) + "\"";
      }

      @Override
      public String getObjective() {
         return "put a new bed near the village bell, so " + this.requesterName + " has somewhere to sleep";
      }

      @Override
      public boolean checkCompletion(ServerPlayer player) {
         return this.completed || this.beds != null && this.beds.added(player.level()) >= 1;
      }

      @Override
      public String getProgressHint(ServerPlayer player) {
         return "I haven't seen a new bed yet. Anywhere near the bell will do.";
      }

      @Override
      public void onComplete(ServerPlayer player) {
         this.deliverDialogue(player);
         this.completed = true;
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         DeepQuestDialogues.tell(this, player,
            "Thank you! You didn't have to do that.",
            "I wanted to ask for my old bed back, but they looked so comfortable in it.",
            "I'm going to sleep all night tonight."
         );
      }
   }

   public static class ChickenCountQuest extends DeepQuest {
      public ChickenCountQuest(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
         this.requiredItem = Items.EGG;
         this.requiredAmount = 1;
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + "I had seven chickens. Then I counted eight, and then six. I can't tell which one is which. Would you bring me an egg, so I can see which hen sits on it?" + "\"";
      }

      @Override
      public String getObjective() {
         return "bring an egg to " + this.requesterName + ", who is trying to count their chickens";
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         DeepQuestDialogues.tell(this, player,
            "Thank you. I'll put it down and see who sits on it.",
            "My wife used to count them. She knew every one of them by sight.",
            "She died last year. I don't really mind how many chickens there are. I just miss her."
         );
      }
   }

   public static class ChildGrowthQuest extends DeepQuest {
      public ChildGrowthQuest(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
         this.requiredItem = Items.COOKIE;
         this.requiredAmount = 2;
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + "My daughter has grown up and has a trade of her own now. Would you bring me 2 cookies? They were her favorite when she was small, and I want to surprise her." + "\"";
      }

      @Override
      public String getObjective() {
         return "bring 2 cookies to " + this.requesterName + ", for their daughter";
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         DeepQuestDialogues.tell(this, player,
            "Thank you! She'll love these.",
            DeepQuestDialogues.pickVariant(
               "She's taller than me now.",
               "She was busy with her own customers this morning.",
               "She doesn't need me to show her anything any more."
            ),
            "I'm very proud of her. I miss her being little, though."
         );
      }
   }

   public static class CollectorDebateQuest extends DeepQuest {
      private final String otherName = DeepQuestDialogues.pickVariant("Grim", "Maren", "Thatch", "Elara", "Pip");

      public CollectorDebateQuest(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
         this.requiredItem = Items.PUMPKIN;
         this.requiredAmount = 1;
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + "My neighbor says a pumpkin is a vegetable, and I say it's a fruit because it has seeds in it. Would you bring me one so I can prove it?" + "\"";
      }

      @Override
      public String getObjective() {
         return "bring a pumpkin to " + this.requesterName + ", to settle an argument";
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         DeepQuestDialogues.tell(this, player,
            "Look, seeds! So it's a fruit. I knew it!",
            "I told my neighbor, and they said they don't care. We've been arguing about this for three weeks!",
            "It doesn't matter, really. I just like having somebody to argue with."
         );
      }
   }

   public static class ContrarianDoubtQuest extends DeepQuest {
      public ContrarianDoubtQuest(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
         this.requiredItem = Items.SPYGLASS;
         this.requiredAmount = 1;
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + DeepQuestDialogues.pickVariant(
            "Everybody says I'm wrong about everything. Would you bring me a spyglass? I want to look for myself.",
            "Do you think I'm wrong all the time? Bring me a spyglass, and I'll check.",
            "I said something today and everybody laughed at me. Would you bring me a spyglass, so I can see who's right?"
         ) + "\"";
      }

      @Override
      public String getObjective() {
         return "bring a spyglass to " + this.requesterName;
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         DeepQuestDialogues.tell(this, player,
            "Thank you. I've been looking at everything I argue about.",
            "I think I've been wrong about some of it. Quite a lot of it.",
            "Please don't tell the others I said so."
         );
      }
   }

   public static class CreeperTraumaQuest extends DeepQuest {
      private static final int DIRT = 16;

      public CreeperTraumaQuest(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
         this.requiredItem = Items.DIRT;
         this.requiredAmount = DIRT;
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + "A creeper blew up next to my house, and I'm scared of it happening again. Would you bring me " + DIRT + " dirt? If I keep some by my bed, I can fill the hole." + "\"";
      }

      @Override
      public String getObjective() {
         return "bring " + DIRT + " dirt to " + this.requesterName;
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         DeepQuestDialogues.tell(this, player,
            "Thank you for the dirt, and for not laughing at me.",
            DeepQuestDialogues.pickVariant(
               "I've had to rebuild my workshop twice.",
               "I hear hissing sometimes, and it's only the wind.",
               "I jump every time I see something green."
            ),
            "It was standing behind my house in the rain, and I didn't see it until it hissed.",
            "I filled that hole in a year ago, and I still don't like walking over it."
         );
      }
   }

   public static class EndCuriosityQuestV2 extends DeepQuest {
      private BlockPos villageCenter;

      public EndCuriosityQuestV2(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
      }

      @Override
      public void onAccept(ServerPlayer player) {
         ServerLevel village = player.level();
         if (village instanceof ServerLevel) {
            Village villagex = VillageQuests.getVillageManager().findNearestVillage(village, player.blockPosition());
            if (villagex != null) {
               this.villageCenter = villagex.getCenter();
            }
         }

         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName
                     + ": \"Don't hand it to me, or I'll only lose it. Hang up an item frame near the bell and put the pearl in that.\"");
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + "You've been to the End, haven't you? I'd love to see an ender pearl. Would you hang one up in an item frame near the bell, where I can look at it?" + "\"";
      }

      @Override
      public String getObjective() {
         return "Hang an item frame near the village bell and put an ender pearl in it, for " + this.requesterName;
      }

      @Override
      public boolean checkCompletion(ServerPlayer player) {
         return this.completed || this.villageCenter != null && !player.level().getEntities(EntityTypeTest.forClass(ItemFrame.class),
            new AABB(this.villageCenter).inflate(Standing.REACH), frame -> frame.getItem().is(Items.ENDER_PEARL)).isEmpty();
      }

      @Override
      public String getProgressHint(ServerPlayer player) {
         return "I haven't seen the pearl yet. It goes in an item frame, anywhere near the bell.";
      }

      @Override
      public void onComplete(ServerPlayer player) {
         this.deliverDialogue(player);
         this.completed = true;
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         DeepQuestDialogues.tell(this, player,
            "I looked at it for an hour this morning!",
            "Endermen come from the same place, don't they? I see them in the fields at night.",
            "I'd like to go to the End one day, but I'm too scared. Looking at the pearl is enough for now. Thank you."
         );
      }
   }

   public static class ExistentialQuest extends DeepQuest {
      public ExistentialQuest(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
         this.requiredItem = Items.CLOCK;
         this.requiredAmount = 1;
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + "Do you ever feel like every day is the same day? Would you bring me a clock? I want to be sure that time is moving." + "\"";
      }

      @Override
      public String getObjective() {
         return "bring a clock to " + this.requesterName;
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         DeepQuestDialogues.tell(this, player,
            "It's moving! Good. That makes me feel better.",
            DeepQuestDialogues.pickVariant(
               "I tried to count the days with marks on my wall, and I lost count.",
               "I planted a sapling yesterday, and today it's a full tree!",
               "I do the same things every day, in the same order."
            ),
            "I get up, I work, I go to the bell, and I go to bed. Then it all starts again.",
            "You don't have to explain it. I wanted to tell somebody, that's all. Thank you for listening."
         );
      }
   }

   public static class FalseAccusationQuest extends DeepQuest {
      private boolean choseApology = false;
      private boolean choseAmends = false;

      public FalseAccusationQuest(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + DeepQuestDialogues.pickVariant(
            "You told people I did it, and I didn't! I've lost friends because of you. Bring me a poppy if you're sorry, or a golden apple if you want to make it up to me.",
            "Nobody trusts me any more, because of what you said about me. A poppy would say you're sorry. A golden apple would make up for it."
         ) + "\"";
      }

      @Override
      public String getObjective() {
         return "you blamed " + this.requesterName + " for something they didn't do: bring them a poppy to say sorry, or a golden apple to make it up to them";
      }

      @Override
      public boolean checkCompletion(ServerPlayer player) {
         if (this.completed) {
            return true;
         } else if (InventoryHelper.countItem(player.getInventory(), Items.GOLDEN_APPLE) >= 1) {
            this.choseAmends = true;
            return true;
         } else if (InventoryHelper.countItem(player.getInventory(), Items.POPPY) >= 1) {
            this.choseApology = true;
            return true;
         } else {
            return false;
         }
      }

      @Override
      public void onComplete(ServerPlayer player) {
         if (this.choseAmends) {
            InventoryHelper.removeItem(player.getInventory(), Items.GOLDEN_APPLE, 1);
         } else if (this.choseApology) {
            InventoryHelper.removeItem(player.getInventory(), Items.POPPY, 1);
         }

         this.deliverDialogue(player);
         ServerLevel village = player.level();
         if (village instanceof ServerLevel) {
            Village villagex = VillageQuests.getVillageManager().findNearestVillage(village, player.blockPosition());
            if (villagex != null) {
               int repGain = this.choseAmends ? 5 : 3;
               VillageQuests.getReputationManager().modifyReputation(player, villagex, repGain);
            }
         }

         this.completed = true;
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         if (this.choseApology) {
            DeepQuestDialogues.tell(this, player,
               "People still don't trust me, you know. I had friends here before you blamed me.",
               "But you came and said sorry, and most people wouldn't. Thank you."
            );
         } else {
            DeepQuestDialogues.tell(this, player,
               "A golden apple? You really do mean it, then.",
               "Please tell people you were wrong about me.",
               "I'm still upset, but I forgive you."
            );
         }
      }
   }

   public static class FlowerCollectorQuest extends DeepQuest {
      private final int stage;

      public FlowerCollectorQuest(String requesterName, UUID villagerUuid, int stage) {
         super(requesterName, villagerUuid);
         this.stage = stage;
         switch (stage) {
            case 1:
               this.requiredItem = Items.POPPY;
               this.requiredAmount = 1;
               break;
            case 2:
               this.requiredItem = Items.BLUE_ORCHID;
               this.requiredAmount = 1;
               break;
            case 3:
               this.requiredItem = Items.WITHER_ROSE;
               this.requiredAmount = 1;
               break;
            default:
               this.requiredItem = Items.POPPY;
               this.requiredAmount = 1;
         }
      }

      @Override
      public String getDescription() {
         return switch (this.stage) {
            case 1 -> this.requesterName
               + ": \"I want to start a flower collection. Would you bring me a poppy? They're my favorite.\"";
            case 2 -> this.requesterName
               + ": \"I've heard there's a blue flower called a blue orchid. It grows in swamps. Would you find me one for my collection?\"";
            case 3 -> this.requesterName
               + ": \"I want one more flower, and it's a hard one to get. A wither rose grows when the wither kills something. Would you bring me one? Please be careful.\"";
            default -> this.requesterName + ": \"Got any interesting flowers?\"";
         };
      }

      @Override
      public String getObjective() {
         return switch (this.stage) {
            case 1 -> this.requesterName + " wants a poppy for their collection";
            case 2 -> this.requesterName + " wants a blue orchid for their collection: they grow in swamps";
            case 3 -> this.requesterName + " wants a wither rose for their collection: one grows when the wither kills a creature";
            default -> this.requesterName + " wants flowers";
         };
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         switch (this.stage) {
            case 1:
               VillagerMemory.recordMemory(this.villagerUuid, VillagerMemory.MemoryType.FLOWER_STAGE_1);
               DeepQuestDialogues.tell(this, player,
                  "Look at how red it is! It's lovely.",
                  "People walk past these every day and never look at them.",
                  "I'm going to keep this one by my window. Thank you!"
               );
               break;
            case 2:
               VillagerMemory.recordMemory(this.villagerUuid, VillagerMemory.MemoryType.FLOWER_STAGE_2);
               DeepQuestDialogues.tell(this, player,
                  "It really is blue! I thought people were making it up.",
                  "I'll put it next to the poppy.",
                  "I want one more flower, and then I'll have a proper collection."
               );
               break;
            case 3:
               VillagerMemory.recordMemory(this.villagerUuid, VillagerMemory.MemoryType.FLOWER_STAGE_3);
               ServerLevel var3 = player.level();
               if (var3 instanceof ServerLevel) {
                  this.placeFlowerDisplay(var3, player.blockPosition());
               }

               DeepQuestDialogues.tell(this, player,
                  "It's black! It's beautiful, and a bit frightening.",
                  "A poppy, a blue orchid and a wither rose. That's my whole collection!",
                  "I'm going to put them on the wall where everybody can see them. Thank you for finding them all."
               );
         }
      }

      private void placeFlowerDisplay(ServerLevel world, BlockPos nearPos) {
         ThreadLocalRandom rng = ThreadLocalRandom.current();
         BlockPos displayPos = null;

         for (int attempt = 0; attempt < 30; attempt++) {
            int dx = rng.nextInt(20) - 10;
            int dz = rng.nextInt(20) - 10;
            int surfaceY = world.getHeight(Types.MOTION_BLOCKING, nearPos.getX() + dx, nearPos.getZ() + dz);

            for (int dy = -3; dy <= 5; dy++) {
               BlockPos check = new BlockPos(nearPos.getX() + dx, surfaceY + dy, nearPos.getZ() + dz);
               int skyLight = world.getMaxLocalRawBrightness(check);
               if (skyLight < 10
                  && world.getBlockState(check).canBeReplaced()
                  && world.getBlockState(check.below()).isSolidRender()) {
                  displayPos = check;
                  break;
               }
            }

            if (displayPos != null) {
               break;
            }
         }

         if (displayPos != null) {
            ItemStack[] displayItems = new ItemStack[]{new ItemStack(Items.POPPY), new ItemStack(Items.BLUE_ORCHID), new ItemStack(Items.WITHER_ROSE)};
            Direction facing = Direction.NORTH;

            for (Direction dir : Plane.HORIZONTAL) {
               if (world.getBlockState(displayPos.relative(dir)).isSolidRender()) {
                  facing = dir.getOpposite();
                  break;
               }
            }

            for (int i = 0; i < 3; i++) {
               BlockPos framePos = displayPos.relative(facing.getClockWise(), i - 1);
               if (world.getBlockState(framePos).canBeReplaced()) {
                  ItemFrame frame = new ItemFrame(world, framePos, facing);
                  frame.setItem(displayItems[i]);
                  world.addFreshEntity(frame);
               }
            }
         }
      }

      public static int getCurrentStage(UUID villagerUuid) {
         if (VillagerMemory.hasStrongMemory(villagerUuid, VillagerMemory.MemoryType.FLOWER_STAGE_3)) {
            return 4;
         } else if (VillagerMemory.hasStrongMemory(villagerUuid, VillagerMemory.MemoryType.FLOWER_STAGE_2)) {
            return 3;
         } else {
            return VillagerMemory.hasStrongMemory(villagerUuid, VillagerMemory.MemoryType.FLOWER_STAGE_1) ? 2 : 1;
         }
      }
   }

   public static class IronGolemQuest extends DeepQuest {
      public IronGolemQuest(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
         this.requiredItem = Items.POPPY;
         this.requiredAmount = 1;
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + "The iron golem gave a flower to one of the children this morning. I'd like to give it one back. Would you bring me a poppy?" + "\"";
      }

      @Override
      public String getObjective() {
         return "bring a poppy to " + this.requesterName + ", for the iron golem";
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         DeepQuestDialogues.tell(this, player,
            "Thank you. I'll give it to the golem tonight.",
            DeepQuestDialogues.pickVariant(
               "It walks round the village every night to keep us safe.",
               "It gives poppies to the children, and nobody ever taught it to.",
               "I feel better when I hear it walking past my house at night."
            ),
            "I talk to it sometimes. It can't answer, but it turns its head to look at me.",
            "It got hurt in a raid once, protecting us. I want it to know we're grateful."
         );
      }
   }

   public static class MemorialTreeQuest extends DeepQuest {
      private BlockPos villageCenter;
      private boolean planted = false;
      private final String deceasedName = DeepQuestDialogues.pickVariant("Maren", "Grim", "Elara", "Thatch", "Pip", "Wren");

      public MemorialTreeQuest(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
      }

      @Override
      public void onAccept(ServerPlayer player) {
         Village village = VillageQuests.getVillageManager().findNearestVillage(player.level(), player.blockPosition());
         this.villageCenter = village != null ? village.getCenter() : player.blockPosition();
         ItemStack sapling = new ItemStack(Items.OAK_SAPLING);
         sapling.set(
            DataComponents.CUSTOM_NAME,
            Component.literal(this.deceasedName + "'s Tree").withStyle(new ChatFormatting[]{ChatFormatting.GREEN, ChatFormatting.ITALIC})
         );
         InventoryHelper.give(player, sapling);
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName,
            "Here's the sapling. Plant it near the bell, where it can see the sky.");
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + "I have a sapling I want to plant for " + this.deceasedName + ", who died. It makes me too sad to do it myself. Would you plant it near the bell, somewhere under the open sky?" + "\"";
      }

      @Override
      public String getObjective() {
         return this.planted
            ? "You planted " + this.deceasedName + "'s tree. Go back and tell " + this.requesterName
            : "Plant " + this.deceasedName + "'s tree under open sky, within " + Standing.REACH + " blocks of the village bell";
      }

      @Override
      public Item getGiveItem() {
         return Items.OAK_SAPLING;
      }

      /** Any sapling, so a lost one can be made good. */
      @Override
      public boolean onPlaced(ServerPlayer player, BlockPos pos, BlockState placed) {
         if (this.planted || !placed.is(BlockTags.SAPLINGS)) return false;
         this.planted = Bearing.within(this.villageCenter, pos, Standing.REACH) && player.level().canSeeSky(pos);
         return this.planted;
      }

      @Override
      public boolean checkCompletion(ServerPlayer player) {
         return this.completed || this.planted;
      }

      @Override
      public String getProgressHint(ServerPlayer player) {
         return "There's no hurry. If you've lost the sapling, any other sapling will do.";
      }

      @Override
      public void onComplete(ServerPlayer player) {
         this.deliverDialogue(player);
         ServerLevel village = player.level();
         if (village instanceof ServerLevel) {
            Village villagex = VillageQuests.getVillageManager().findNearestVillage(village, player.blockPosition());
            if (villagex != null) {
               VillageQuests.getReputationManager().modifyReputation(player, villagex, 4);
            }
         }

         this.completed = true;
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         DeepQuestDialogues.tell(this, player,
            "Thank you. It looks right there.",
            DeepQuestDialogues.pickVariant(
               "It's small now, but it'll grow.",
               "I didn't think I'd cry, but I did.",
               "It'll get plenty of sun."
            ),
            this.deceasedName + " would have told us we'd planted it crooked.",
            "I'll visit it every day."
         );
      }
   }

   public static class MusicDiscQuestV2 extends DeepQuest {
      private BlockPos villageCenter;

      public MusicDiscQuestV2(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
      }

      @Override
      public void onAccept(ServerPlayer player) {
         ServerLevel village = player.level();
         if (village instanceof ServerLevel) {
            Village villagex = VillageQuests.getVillageManager().findNearestVillage(village, player.blockPosition());
            if (villagex != null) {
               this.villageCenter = villagex.getCenter();
            }
         }
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + "My daughter used to hum all day, and she stopped after the last raid. I think music might help her. Would you put a jukebox near the bell and leave a disc playing in it?" + "\"";
      }

      @Override
      public String getObjective() {
         return "Put a jukebox near the village bell with a music disc in it, any disc, and leave it there for " + this.requesterName + "'s daughter";
      }

      @Override
      public boolean checkCompletion(ServerPlayer player) {
         return this.completed || this.villageCenter != null && this.musicIn(player.level());
      }

      private boolean musicIn(ServerLevel world) {
         int reach = Standing.REACH;
         for (int chunkX = (this.villageCenter.getX() - reach) >> 4; chunkX <= (this.villageCenter.getX() + reach) >> 4; chunkX++) {
            for (int chunkZ = (this.villageCenter.getZ() - reach) >> 4; chunkZ <= (this.villageCenter.getZ() + reach) >> 4; chunkZ++) {
               LevelChunk chunk = world.getChunkSource().getChunkNow(chunkX, chunkZ);
               if (chunk == null) continue;
               for (BlockEntity at : chunk.getBlockEntities().values()) {
                  if (at instanceof JukeboxBlockEntity jukebox && !jukebox.getTheItem().isEmpty()
                     && Bearing.within(this.villageCenter, at.getBlockPos(), reach)) return true;
               }
            }
         }
         return false;
      }

      @Override
      public String getProgressHint(ServerPlayer player) {
         return "I can't hear any music yet. It needs a jukebox with a disc in it, anywhere near the bell. Any disc will do.";
      }

      @Override
      public void onComplete(ServerPlayer player) {
         this.deliverDialogue(player);
         this.completed = true;
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         DeepQuestDialogues.tell(this, player,
            "I heard music coming from near the bell this morning!",
            "My daughter stopped walking and listened to it.",
            "She isn't humming yet, but it's the first time she's smiled since the raid. Thank you."
         );
      }
   }

   public static class NetherFearQuest extends DeepQuest {
      public NetherFearQuest(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
         this.requiredItem = Items.POPPY;
         this.requiredAmount = 1;
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + "I'm frightened of the Nether. I dream about it. Would you bring me a poppy? I want something by my bed that grew here." + "\"";
      }

      @Override
      public String getObjective() {
         return "bring a poppy to " + this.requesterName;
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         DeepQuestDialogues.tell(this, player,
            "Thank you. This makes me feel better already.",
            DeepQuestDialogues.pickVariant(
               "I heard that everything there is on fire.",
               "Somebody told me there are pigs there that walk about like people!",
               "They say the ground there is so hot it burns your feet."
            ),
            "You've been there, and you came back covered in ash. I don't know how you can stand it.",
            "I'm staying here, where there are flowers."
         );
      }
   }

   public static class NitwitQuest extends DeepQuest {
      public NitwitQuest(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
         this.requiredItem = Items.SUNFLOWER;
         this.requiredAmount = 1;
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + "People call me a nitwit when they think I can't hear. Would you bring me a sunflower? Nobody ever brings me anything." + "\"";
      }

      @Override
      public String getObjective() {
         return "bring a sunflower to " + this.requesterName;
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         DeepQuestDialogues.tell(this, player,
            "For me? Thank you! It's so big!",
            DeepQuestDialogues.pickVariant(
               "Everybody else has a trade. I've tried, but I'm no good at any of them.",
               "I tried to be a librarian, but the words got muddled up.",
               "The children like me. The grown-ups don't talk to me much."
            ),
            "I stood next to a composter for an hour once, so people would think I was a farmer.",
            "You're nice to me. I'm going to show everybody my sunflower!"
         );
      }
   }

   public static class PhantomNightmareQuest extends DeepQuest {
      public PhantomNightmareQuest(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
         this.requiredItem = Items.WOOL.pick(DyeColor.WHITE);
         this.requiredAmount = 3;
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + "I haven't slept for three nights, and I tore my blanket to bits. Would you bring me 3 white wool, so I can make a new one?" + "\"";
      }

      @Override
      public String getObjective() {
         return "bring 3 white wool to " + this.requesterName;
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         DeepQuestDialogues.tell(this, player,
            "Thank you. I'll make the blanket tonight.",
            DeepQuestDialogues.pickVariant(
               "Every time I shut my eyes, I think I hear wings.",
               "I hear phantoms over the roof every night.",
               "Everybody keeps telling me how tired I look."
            ),
            "I tried sleeping outside, and that was much worse!",
            "I'm so tired. I hope this helps."
         );
      }
   }

   public static class RaidTraumaQuest extends DeepQuest {
      public RaidTraumaQuest(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
         this.requiredItem = Items.BREAD;
         this.requiredAmount = 2;
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + "I keep thinking about the last raid, and I forget to eat. Would you bring me 2 bread, and stay for a talk?" + "\"";
      }

      @Override
      public String getObjective() {
         return "bring 2 bread to " + this.requesterName + ", and listen to them";
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         DeepQuestDialogues.tell(this, player,
            "Thank you. I haven't eaten all day.",
            DeepQuestDialogues.pickVariant(
               "I was standing right next to the bell when the pillagers came.",
               "I still look for their banners on the hills every morning.",
               "I hear the raid horn in my sleep."
            ),
            "My son tried to fight them with a wooden sword. They had crossbows, and he was killed.",
            "I miss him every day. Thank you for listening to me."
         );
      }
   }

   public static class RespawnPhilosophyQuest extends DeepQuest {
      public RespawnPhilosophyQuest(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
         this.requiredItem = Items.BONE;
         this.requiredAmount = 1;
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + "Is it true that when you die, you wake up again? Would you bring me a bone? I found one in the field, and I want to see if it's the same kind." + "\"";
      }

      @Override
      public String getObjective() {
         return "bring a bone to " + this.requesterName;
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         DeepQuestDialogues.tell(this, player,
            "Yes, it's the same kind. So that one came from a skeleton. That's a relief.",
            DeepQuestDialogues.pickVariant(
               "I heard that a creeper got you once, and you came back the next day.",
               "Somebody told me you fell off a roof and walked home afterwards!"
            ),
            "When we die, we don't come back. Sometimes we turn into zombies, and that's worse.",
            "You're lucky. Look after yourself anyway."
         );
      }
   }

   public static class RestlessPrideQuest extends DeepQuest {
      public RestlessPrideQuest(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
         this.requiredItem = Items.TORCH;
         this.requiredAmount = 1;
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + DeepQuestDialogues.pickVariant(
            "I've finished a carving in my house. It took me months! Would you bring me a torch, so we can see it properly?",
            "I made a carving, and I don't know if it's any good. Would you bring me a torch, and tell me what you think?",
            "I've carved a picture into my wall and I haven't shown it to anybody yet. It's dark in there. Would you bring me a torch?"
         ) + "\"";
      }

      @Override
      public String getObjective() {
         return "bring a torch to " + this.requesterName + ", who has a carving to show you";
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         DeepQuestDialogues.tell(this, player,
            DeepQuestDialogues.pickVariant(
               "It took me all autumn. I kept having to start again.",
               "The wood split twice, but I managed to hide it.",
               "My father used to carve. He taught me when I was small."
            ),
            "Now you can see it properly. Do you like it?",
            "Thank you for looking. I was nervous about showing anybody."
         );
      }
   }

   public static class RockCollectorQuest extends DeepQuest {
      private final int stage;

      public RockCollectorQuest(String requesterName, UUID villagerUuid, int stage) {
         super(requesterName, villagerUuid);
         this.stage = stage;
         switch (stage) {
            case 1:
               this.requiredItem = Items.LAPIS_LAZULI;
               this.requiredAmount = 1;
               break;
            case 2:
               this.requiredItem = Items.AMETHYST_SHARD;
               this.requiredAmount = 1;
               break;
            case 3:
               this.requiredItem = Items.DIAMOND;
               this.requiredAmount = 1;
               break;
            default:
               this.requiredItem = Items.LAPIS_LAZULI;
               this.requiredAmount = 1;
         }
      }

      @Override
      public String getDescription() {
         return switch (this.stage) {
            case 1 -> this.requesterName
               + ": \"I want to start a rock collection! Would you bring me a lapis lazuli? It's blue, and you find it deep underground.\"";
            case 2 -> this.requesterName
               + ": \"There are caves full of purple crystals, called geodes. Would you bring me an amethyst shard from one, for my collection?\"";
            case 3 -> this.requesterName
               + ": \"I only need one more rock for my collection, and it's a diamond! I know that's a lot to ask. Would you bring me one?\"";
            default -> this.requesterName + ": \"Got any interesting rocks?\"";
         };
      }

      @Override
      public String getObjective() {
         return switch (this.stage) {
            case 1 -> this.requesterName + " wants a lapis lazuli for their rock collection";
            case 2 -> this.requesterName + " wants an amethyst shard for their rock collection: they grow in geodes";
            case 3 -> this.requesterName + " wants a diamond, to finish their rock collection";
            default -> this.requesterName + " wants rocks";
         };
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         switch (this.stage) {
            case 1:
               VillagerMemory.recordMemory(this.villagerUuid, VillagerMemory.MemoryType.ROCK_STAGE_1);
               DeepQuestDialogues.tell(this, player,
                  "Look at it! It's blue all the way through!",
                  "I can't believe that comes out of the ground.",
                  "People think I'm odd for liking rocks. I don't mind. Thank you!"
               );
               break;
            case 2:
               VillagerMemory.recordMemory(this.villagerUuid, VillagerMemory.MemoryType.ROCK_STAGE_2);
               DeepQuestDialogues.tell(this, player,
                  "You found one! Thank you!",
                  "Did you know that it grows? A rock that grows, like a plant!",
                  "And it rings if you tap it. I'll put it next to the lapis. I want one more, and then I'll have a proper collection."
               );
               break;
            case 3:
               VillagerMemory.recordMemory(this.villagerUuid, VillagerMemory.MemoryType.ROCK_STAGE_3);
               ServerLevel var3 = player.level();
               if (var3 instanceof ServerLevel) {
                  this.placeRockDisplay(var3, player.blockPosition());
               }

               DeepQuestDialogues.tell(this, player,
                  "Is that a real diamond? For me?",
                  "Everybody else makes shovels out of these!",
                  "Lapis, amethyst and a diamond. That's my whole collection! I'm going to put them on the wall right now.",
                  "Thank you for helping me. Nobody else has ever cared about my rocks."
               );
         }
      }

      private void placeRockDisplay(ServerLevel world, BlockPos nearPos) {
         ThreadLocalRandom rng = ThreadLocalRandom.current();
         BlockPos displayPos = null;

         for (int attempt = 0; attempt < 30; attempt++) {
            int dx = rng.nextInt(20) - 10;
            int dz = rng.nextInt(20) - 10;
            int surfaceY = world.getHeight(Types.MOTION_BLOCKING, nearPos.getX() + dx, nearPos.getZ() + dz);

            for (int dy = -3; dy <= 5; dy++) {
               BlockPos check = new BlockPos(nearPos.getX() + dx, surfaceY + dy, nearPos.getZ() + dz);
               int skyLight = world.getMaxLocalRawBrightness(check);
               if (skyLight < 10
                  && world.getBlockState(check).canBeReplaced()
                  && world.getBlockState(check.below()).isSolidRender()) {
                  displayPos = check;
                  break;
               }
            }

            if (displayPos != null) {
               break;
            }
         }

         if (displayPos != null) {
            ItemStack[] displayItems = new ItemStack[]{new ItemStack(Items.LAPIS_LAZULI), new ItemStack(Items.AMETHYST_SHARD), new ItemStack(Items.DIAMOND)};
            Direction facing = Direction.NORTH;

            for (Direction dir : Plane.HORIZONTAL) {
               if (world.getBlockState(displayPos.relative(dir)).isSolidRender()) {
                  facing = dir.getOpposite();
                  break;
               }
            }

            for (int i = 0; i < 3; i++) {
               BlockPos framePos = displayPos.relative(facing.getClockWise(), i - 1);
               if (world.getBlockState(framePos).canBeReplaced()) {
                  ItemFrame frame = new ItemFrame(world, framePos, facing);
                  frame.setItem(displayItems[i]);
                  world.addFreshEntity(frame);
               }
            }
         }
      }

      public static int getCurrentStage(UUID villagerUuid) {
         if (VillagerMemory.hasStrongMemory(villagerUuid, VillagerMemory.MemoryType.ROCK_STAGE_3)) {
            return 4;
         } else if (VillagerMemory.hasStrongMemory(villagerUuid, VillagerMemory.MemoryType.ROCK_STAGE_2)) {
            return 3;
         } else {
            return VillagerMemory.hasStrongMemory(villagerUuid, VillagerMemory.MemoryType.ROCK_STAGE_1) ? 2 : 1;
         }
      }
   }

   public static class SilentGriefQuest extends DeepQuest {
      public SilentGriefQuest(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
         this.requiredItem = Items.BREAD;
         this.requiredAmount = 1;
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + "Somebody I loved died, and I don't want to eat on my own. Would you bring me a bread and sit with me? You don't have to say anything." + "\"";
      }

      @Override
      public String getObjective() {
         return "bring a bread to " + this.requesterName + ", who wants some company";
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, "Thank you. It's nice to have some company.");
      }
   }

   public static class SubstanceDignityQuest extends DeepQuest {
      public SubstanceDignityQuest(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
         this.requiredItem = Items.HONEY_BOTTLE;
         this.requiredAmount = 1;
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + "I want to talk about what you said to me when I asked you for glowstone. Would you bring me a honey bottle? It helps when I feel ill." + "\"";
      }

      @Override
      public String getObjective() {
         return "bring a honey bottle to " + this.requesterName;
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         DeepQuestDialogues.tell(this, player,
            "Thank you. This helps.",
            DeepQuestDialogues.pickVariant(
               "You were right to say no.",
               "I've stopped taking glowstone. I wanted you to know.",
               "I don't need glowstone now. Not on most days."
            ),
            "But you were cruel about it. I was ill, and you made me feel worse.",
            "I forgive you. I needed to tell you, that's all."
         );
      }
   }

   public static class SunsetWatchQuest extends DeepQuest {
      private BlockPos targetLocation;
      private Bearing bearing;
      private boolean watched = false;
      private final String lostPerson = DeepQuestDialogues.pickVariant("my brother", "my friend", "my wife", "my husband");

      public SunsetWatchQuest(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
      }

      @Override
      public void onAccept(ServerPlayer player) {
         ServerLevel rng = player.level();
         if (rng instanceof ServerLevel) {
            ServerLevel sw = rng;
            ThreadLocalRandom var17 = ThreadLocalRandom.current();
            BlockPos playerPos = player.blockPosition();
            BlockPos bestPos = null;
            int bestY = Integer.MIN_VALUE;

            for (int angle = 0; angle < 40; angle++) {
               int dist = 40 + var17.nextInt(21);
               double anglex = var17.nextDouble() * Math.PI * 2.0;
               int dx = (int)(Math.cos(anglex) * dist);
               int dz = (int)(Math.sin(anglex) * dist);
               int x = playerPos.getX() + dx;
               int z = playerPos.getZ() + dz;
               int surfaceY = sw.getHeight(Types.MOTION_BLOCKING, x, z);
               BlockPos candidate = new BlockPos(x, surfaceY, z);
               if (surfaceY > bestY && sw.canSeeSky(candidate)) {
                  bestY = surfaceY;
                  bestPos = candidate;
               }
            }

            if (bestPos == null) {
               double anglex = var17.nextDouble() * Math.PI * 2.0;
               int dx = (int)(Math.cos(anglex) * 40.0);
               int dz = (int)(Math.sin(anglex) * 40.0);
               int x = playerPos.getX() + dx;
               int z = playerPos.getZ() + dz;
               int surfaceY = sw.getHeight(Types.MOTION_BLOCKING, x, z);
               bestPos = new BlockPos(x, surfaceY, z);
            }

            this.targetLocation = bestPos;
            this.bearing = Bearing.from(playerPos, bestPos);
            VillagerVoice.queue(player, this.villagerUuid, this.requesterName, "It's that way, " + this.bearing.way() + ". Be there when the sun goes down.");
         }
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + "I used to watch the sun go down with " + this.lostPerson + ", who died. I'm not ready to go back there. Would you go to our spot at sunset and watch it for me?" + "\"";
      }

      @Override
      public String getObjective() {
         if (this.watched) return "You watched the sun go down. Go back and tell " + this.requesterName;
         return "Be at the spot at sunset" + (this.bearing == null ? "" : ", " + this.bearing + " of where " + this.requesterName
            + " asked, at x " + this.targetLocation.getX() + ", z " + this.targetLocation.getZ());
      }

      @Override
      public boolean whileCarried(ServerPlayer player) {
         if (this.watched || this.targetLocation == null) return false;
         long timeOfDay = player.level().getOverworldClockTime() % 24000L;
         this.watched = timeOfDay >= 11000L && timeOfDay <= 13500L && Bearing.within(player.blockPosition(), this.targetLocation, 8);
         return this.watched;
      }

      @Override
      public boolean checkCompletion(ServerPlayer player) {
         return this.completed || this.watched;
      }

      @Override
      public String getProgressHint(ServerPlayer player) {
         return "You haven't been yet? You need to be there when the sun goes down. It's " + this.bearing + " of here.";
      }

      @Override
      public void onComplete(ServerPlayer player) {
         this.deliverDialogue(player);
         ServerLevel village = player.level();
         if (village instanceof ServerLevel) {
            Village villagex = VillageQuests.getVillageManager().findNearestVillage(village, player.blockPosition());
            if (villagex != null) {
               VillageQuests.getReputationManager().modifyReputation(player, villagex, 5);
            }
         }

         this.completed = true;
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         DeepQuestDialogues.tell(this, player,
            "You went? Thank you.",
            DeepQuestDialogues.pickVariant(
               "We used to sit there and not say a word.",
               "It was a good spot, wasn't it? We found it together.",
               "The sky was bright red the last time we went."
            ),
            "I couldn't go by myself. I'm glad somebody did.",
            "Maybe I'll go with you next time."
         );
      }
   }

   public static class TheftDignityQuest extends DeepQuest {
      public TheftDignityQuest(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
         this.requiredItem = Items.BREAD;
         this.requiredAmount = 2;
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + "I want to talk about the time I asked you to steal for me. Would you bring 2 bread? One for me and one for my child." + "\"";
      }

      @Override
      public String getObjective() {
         return "bring 2 bread to " + this.requesterName;
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         DeepQuestDialogues.tell(this, player,
            "Thank you for the bread.",
            "I only asked you because my children were hungry.",
            "It was fine to say no, but you were cruel about it.",
            "I found work, and I never stole anything. I wanted you to know that."
         );
      }
   }

   public static class ViolenceDignityQuest extends DeepQuest {
      public ViolenceDignityQuest(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
         this.requiredItem = Items.BREAD;
         this.requiredAmount = 1;
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + "I want to talk about the time I asked you to hurt somebody. Would you bring me a bread? I haven't been eating well." + "\"";
      }

      @Override
      public String getObjective() {
         return "bring a bread to " + this.requesterName;
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         DeepQuestDialogues.tell(this, player,
            "I was angry that day, and I asked you for something terrible.",
            "I was upset, and you treated me like a monster.",
            "I'm glad you said no. I wish you'd been kinder about it, though."
         );
      }
   }

   public static class WanderingTraderQuest extends DeepQuest {
      public WanderingTraderQuest(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
         this.requiredItem = Items.STRING;
         this.requiredAmount = 2;
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + "The wandering trader has gone again, and I wish I could go too. Would you bring me 2 string? I want to make a bag, in case I ever do." + "\"";
      }

      @Override
      public String getObjective() {
         return "bring " + this.requiredAmount + " string to " + this.requesterName;
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         DeepQuestDialogues.tell(this, player,
            "Thank you! I'll start on the bag tonight.",
            DeepQuestDialogues.pickVariant(
               "He only owns what his two llamas can carry!",
               "I asked him where he sleeps, and he said it's wherever he stops.",
               "He doesn't have a house, and he doesn't mind at all."
            ),
            "I have a house, a bed and a door that locks, and I still envy him.",
            "I don't think I'll really leave. I like having the bag, though."
         );
      }
   }

   public static class WitchTransformationQuest extends DeepQuest {
      private final String otherName = DeepQuestDialogues.pickVariant("Elara", "Grim", "Maren", "Thatch");

      public WitchTransformationQuest(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
         this.requiredItem = Items.BREAD;
         this.requiredAmount = 1;
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + "My friend " + this.otherName + " was hit by lightning and turned into a witch. We used to share bread every evening. Would you bring me one? I miss them." + "\"";
      }

      @Override
      public String getObjective() {
         return "bring a bread to " + this.requesterName;
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         DeepQuestDialogues.tell(this, player,
            "Thank you. We used to share one just like this.",
            DeepQuestDialogues.pickVariant(
               "I saw the lightning hit " + this.otherName + ". It was horrible.",
               this.otherName + " went away to live in a swamp."
            ),
            "They were so kind before. They mended my fence without being asked.",
            "I went to visit, and they threw a potion at me. I don't think they know who I am any more."
         );
      }
   }

   public static class ZombieCureQuest extends DeepQuest {
      public ZombieCureQuest(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
         this.requiredItem = Items.GOLDEN_APPLE;
         this.requiredAmount = 1;
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + "I was a zombie once, and somebody cured me with a golden apple. Would you bring me another? I'd feel safer with one in the house." + "\"";
      }

      @Override
      public String getObjective() {
         return "bring a golden apple to " + this.requesterName;
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         DeepQuestDialogues.tell(this, player,
            "Thank you. Now I have one if it ever happens again.",
            DeepQuestDialogues.pickVariant(
               "I remember all of it. My hands were green.",
               "I was hungry the whole time, and not for bread.",
               "I could hear people talking about me, and I couldn't answer."
            ),
            "I wanted to bite my own family, and I couldn't stop myself wanting to.",
            "Somebody threw a potion at me and fed me a golden apple, and I slowly got better. I was very lucky."
         );
      }
   }

   public static class ZombificationFearQuest extends DeepQuest {
      public ZombificationFearQuest(String requesterName, UUID villagerUuid) {
         super(requesterName, villagerUuid);
         this.requiredItem = Items.GOLDEN_APPLE;
         this.requiredAmount = 1;
      }

      @Override
      public String getDescription() {
         return this.requesterName + ": \"" + "A zombie bit me three nights ago, and I haven't told anybody. Would you bring me a golden apple? If I turn into one, it's part of the cure." + "\"";
      }

      @Override
      public String getObjective() {
         return "bring a golden apple to " + this.requesterName;
      }

      @Override
      protected void deliverDialogue(ServerPlayer player) {
         DeepQuestDialogues.tell(this, player,
            "Thank you. I feel safer with this in the house.",
            DeepQuestDialogues.pickVariant(
               "It's only a small bite. I've been hiding it under my sleeve.",
               "My hands have been cold for days.",
               "You're the only person I've told."
            ),
            "If I do turn into a zombie, throw a splash potion of weakness at me and give me this apple.",
            "I'm probably worrying about nothing. Thank you, though."
         );
      }
   }


}
