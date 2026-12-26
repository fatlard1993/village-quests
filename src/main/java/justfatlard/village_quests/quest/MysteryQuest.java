package justfatlard.village_quests.quest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.integration.MailSystemIntegration;
import justfatlard.village_quests.manager.DialogueManager;
import justfatlard.village_quests.util.ScheduledActions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Item;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Entity;
import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.core.Holder;
import com.mojang.datafixers.util.Pair;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;

public class MysteryQuest extends VillagerQuest {
   private final MysteryQuest.MysteryType mysteryType;
   private final String targetDescription;
   private final String culpritName;
   private final String reason;
   private final String backstory;
   private transient ServerLevel questWorld;
   private BlockPos villageCenter;
   private UUID culpritUuid;
   private UUID strayUuid;
   private boolean clueFound = false;
   private boolean mysteryConfronted = false;
   private boolean mysterySolved = false;
   private int cluesInvestigated = 0;
   private boolean inAccusationPhase = false;
   private String[] accusationOptions = null;
   private int correctAccusationIndex = -1;
   private boolean accusationMade = false;
   private boolean accusedCorrectly = false;
   private boolean hasSecretCollision = false;
   private UUID secretConfiderUuid;
   private boolean secretProtected = false;
   private static final String[][] MISSING_ITEM_BACKSTORIES = new String[][]{
      {"I had it yesterday.", "I need it for work tomorrow."},
      {"I left it on the table and went to shut the door.", "When I came back, the table was empty."},
      {"I lent it to somebody and I can't remember who.", "They haven't brought it back."},
      {"I put it down outside for a minute.", "Somebody must have picked it up."},
      {"I had it when I got home last night.", "I've searched the whole house."}
   };

   private static final String[][] MISSING_ITEM_MID_BACKSTORIES = new String[][]{
      {"I've been saving for years.", "It was meant to pay for my daughter's wedding."},
      {"I keep it in a chest at home.", "Nothing else was taken, so whoever it was knew where to look."},
      {"It was there when I went to bed.", "In the morning the chest was empty."},
      {"I showed it to a few people last week.", "I think one of them took it."}
   };

   private static final String[][] MISSING_ANIMAL_BACKSTORIES = new String[][]{
      {"I'm sure I shut the gate.", "Somebody must have let it out."},
      {"I fed it this morning.", "By noon it had gone."},
      {"It's three years old and it has never wandered off before.", "I'm worried about it."},
      {"I fed it last night, and this morning the pen was empty.", "The fence isn't broken."},
      {"My son saw it walking off, but he couldn't catch it.", "It should have come home by now."}
   };

   private static final String[][] VANDALISM_BACKSTORIES = new String[][]{
      {"I woke up this morning to a horrible mess.", "It's the third time this has happened!"},
      {"I was out last night, and I came home to a mess.", "Somebody must have known I was out."},
      {"I've been sweeping up all morning.", "The wind didn't do that. Somebody did!"},
      {"I'm so cross!", "I've mended it now, but I want to know who did it."}
   };

   private static final String[][] STRANGE_SOUNDS_BACKSTORIES = new String[][]{
      {"I haven't slept properly for a week.", "People are scared to go out after dark."},
      {"I hear it every night after I go to bed.", "It stops as soon as I get up to look."},
      {"My children are frightened.", "I told them it was nothing, but I don't know that."},
      {"It started after the last storm.", "I can't work out where it's coming from."}
   };

   private static final String[][] MISSING_VILLAGER_BACKSTORIES = new String[][]{
      {"I'm worried about a friend of mine.", "They always used to come."},
      {"I've got a friend who comes for dinner every week.", "I hope I haven't upset them."},
      {"I think a friend of mine is cross with me.", "I don't know what I did!"},
      {"I baked some bread for a friend, and they never came to get it.", "I've still got it here."}
   };

   /** What can go missing, and what it is. */
   private static final Map<String, EntityType<?>> ANIMALS = Map.of(
      "camel", EntityTypes.CAMEL, "rabbit", EntityTypes.RABBIT, "dog", EntityTypes.WOLF, "fox", EntityTypes.FOX, "goat", EntityTypes.GOAT,
      "sheep", EntityTypes.SHEEP, "frog", EntityTypes.FROG, "chicken", EntityTypes.CHICKEN, "parrot", EntityTypes.PARROT, "cat", EntityTypes.CAT);

   private static final Map<String, Item> THINGS = Map.of(
      "decorated pot", Items.DECORATED_POT, "golden hoe", Items.GOLDEN_HOE, "pair of leather boots", Items.LEATHER_BOOTS, "iron axe", Items.IRON_AXE,
      "clock", Items.CLOCK, "bundle", Items.BUNDLE, "fishing rod", Items.FISHING_ROD, "bag of cocoa beans", Items.COCOA_BEANS,
      "enchanted book", Items.ENCHANTED_BOOK, "bag of emeralds", Items.EMERALD);

   /** Heard at night, from wherever whoever is making it is. */
   private static final Map<String, Holder<SoundEvent>> NOISES = Map.of(
      "humming", SoundEvents.NOTE_BLOCK_DIDGERIDOO, "knocking", SoundEvents.NOTE_BLOCK_BASEDRUM, "ringing", SoundEvents.NOTE_BLOCK_CHIME,
      "drumming", SoundEvents.NOTE_BLOCK_SNARE, "whistling", SoundEvents.NOTE_BLOCK_FLUTE);
   private static final double HEARD_WITHIN = 64.0;

   public MysteryQuest(
      String requesterName,
      UUID villagerUuid,
      MysteryQuest.MysteryType type,
      String targetDescription,
      BlockPos hiddenLocation,
      String culpritName,
      String reason,
      String backstory,
      int reputationShift
   ) {
      super(VillagerQuest.QuestType.MYSTERY, requesterName, villagerUuid, reputationShift);
      this.mysteryType = type;
      this.targetDescription = targetDescription;
      this.culpritName = culpritName;
      this.reason = reason;
      this.backstory = backstory;
   }

   public void setVillageContext(ServerLevel world, BlockPos center) {
      this.questWorld = world;
      this.villageCenter = center;
   }

   @Override
   public String getDescription() {
      return switch (this.mysteryType) {
         case MISSING_ITEM -> this.requesterName
            + ": \""
            + this.backstory
            + " My "
            + this.targetDescription
            + " is gone. "
            + this.reason
            + " Would you ask around for me?\"";
         case MISSING_ANIMAL -> this.requesterName
            + ": \""
            + this.backstory
            + " My "
            + this.targetDescription
            + " has gone missing. "
            + this.reason
            + " Would you ask around for me?\"";
         case VANDALISM -> this.requesterName
            + ": \""
            + this.backstory
            + " Somebody broke my "
            + this.targetDescription
            + ". "
            + this.reason
            + " Would you ask around for me?\"";
         case STRANGE_SOUNDS -> this.requesterName
            + ": \""
            + this.backstory
            + " There's a strange "
            + this.targetDescription
            + " noise at night. "
            + this.reason
            + " Would you find out what it is?\"";
         case MISSING_VILLAGER -> this.requesterName
            + ": \""
            + this.backstory
            + " "
            + this.targetDescription
            + " hasn't come to see me for days. "
            + this.reason
            + " Would you ask around and find out why?\"";
      };
   }

   @Override
   public String getObjective() {
      if (this.cluesInvestigated < 3) {
         String about = this.mysteryType == MysteryQuest.MysteryType.MISSING_VILLAGER ? this.targetDescription
            : this.mysteryType == MysteryQuest.MysteryType.STRANGE_SOUNDS ? "the " + this.targetDescription + " noise at night"
            : this.requesterName + "'s " + this.targetDescription;
         return "ask other villagers about " + about + ": " + this.cluesInvestigated + " of 3 asked";
      }
      if (this.accusationMade) return "you've given " + this.requesterName + " your answer";
      return this.mysteryType == MysteryQuest.MysteryType.MISSING_VILLAGER || this.mysteryType == MysteryQuest.MysteryType.STRANGE_SOUNDS
         ? "go back and tell " + this.requesterName + " what you heard"
         : "go back and tell " + this.requesterName + " who you think did it";
   }

   /** What went missing is somewhere to be found: the animal beside whoever has it. */
   @Override
   public void onAccept(ServerPlayer player) {
      if (this.mysteryType != MysteryQuest.MysteryType.MISSING_ANIMAL || this.culprit(player) == null) return;
      Entity stray = ANIMALS.get(this.targetDescription).create(player.level(), EntitySpawnReason.MOB_SUMMONED);
      if (!(stray instanceof Mob mob)) return;
      BlockPos at = Spots.onGround(player.level(), this.culprit(player).blockPosition(), 1, 4);
      mob.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0.0F, 0.0F);
      mob.setCustomName(Component.literal(this.requesterName + "'s " + this.targetDescription));
      mob.setPersistenceRequired();
      player.level().addFreshEntity(mob);
      this.strayUuid = mob.getUUID();
   }

   @Override
   public boolean whileCarried(ServerPlayer player) {
      if (this.questWorld == null) this.questWorld = player.level();
      Villager culprit = this.culprit(player);
      if (culprit == null) return false;
      switch (this.mysteryType) {
         case MISSING_ANIMAL -> {
            if (this.strayUuid != null && player.level().getEntity(this.strayUuid) instanceof Mob stray && stray.distanceToSqr(culprit) > 36.0) {
               stray.getNavigation().moveTo(culprit, 1.0);
            }
         }
         case MISSING_ITEM -> this.showInHand(player, culprit, new ItemStack(THINGS.get(this.targetDescription)));
         case STRANGE_SOUNDS -> this.makeNoise(player, culprit);
         default -> {}
      }
      return false;
   }

   @Override
   public void migrateVillager(UUID oldUuid, UUID newUuid) {
      super.migrateVillager(oldUuid, newUuid);
      if (oldUuid.equals(this.culpritUuid)) this.culpritUuid = newUuid;
   }

   public UUID getStrayUuid() {
      return this.strayUuid;
   }

   private Villager culprit(ServerPlayer player) {
      return this.culpritUuid != null && player.level().getEntity(this.culpritUuid) instanceof Villager culprit ? culprit : null;
   }

   /** Shown to the one looking for it and never really given: a villager would be saved holding it. */
   private void showInHand(ServerPlayer player, Villager culprit, ItemStack held) {
      if (!culprit.getMainHandItem().isEmpty()) return;
      player.connection.send(new ClientboundSetEquipmentPacket(culprit.getId(), List.of(Pair.of(EquipmentSlot.MAINHAND, held))));
   }

   private void makeNoise(ServerPlayer player, Villager culprit) {
      ServerLevel world = player.level();
      long timeOfDay = world.getOverworldClockTime() % 24000L;
      boolean betweenTunes = world.getGameTime() / 20L % 12L >= 5L;
      if (timeOfDay < 13000L || timeOfDay > 23000L || betweenTunes || player.distanceToSqr(culprit) > HEARD_WITHIN * HEARD_WITHIN) return;
      Holder<SoundEvent> noise = NOISES.get(this.targetDescription);
      float pitch = (float) Math.pow(2.0, (world.getRandom().nextInt(13) - 6) / 12.0);
      player.connection.send(new ClientboundSoundPacket(noise, SoundSource.NEUTRAL, culprit.getX(), culprit.getY(), culprit.getZ(), 4.0F, pitch, world.getRandom().nextLong()));
   }

   /** The animal goes home, and the thing is out of their hands. */
   private void putBack(ServerPlayer player) {
      Villager culprit = this.culprit(player);
      if (culprit != null && this.mysteryType == MysteryQuest.MysteryType.MISSING_ITEM) this.showInHand(player, culprit, ItemStack.EMPTY);
      if (this.strayUuid == null || !(player.level().getEntity(this.strayUuid) instanceof Mob stray)) return;
      if (player.level().getEntity(this.villagerUuid) instanceof Villager owner) {
         BlockPos home = Spots.onGround(player.level(), owner.blockPosition(), 1, 4);
         stray.teleportTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5);
      }
   }

   @Override
   public void onDropped(ServerPlayer player) {
      this.putBack(player);
   }

   @Override
   public boolean checkCompletion(ServerPlayer player) {
      return this.mysterySolved;
   }

   @Override
   public void onComplete(ServerPlayer player) {
      ThreadLocalRandom rng = ThreadLocalRandom.current();

      String resolution = switch (this.mysteryType) {
         case MISSING_ITEM -> {
            String[] resolutions = new String[]{
               this.culpritName + " had it. They borrowed it and forgot to tell me.",
               this.culpritName + " was carrying it around! They were embarrassed, and gave it straight back.",
               this.culpritName + " picked it up because they thought nobody owned it. I have it back now.",
               this.culpritName + " says I lent it to them weeks ago. They're right. I forgot.",
               this.culpritName + " took it, but they've said sorry and brought it back."
            };
            yield resolutions[rng.nextInt(resolutions.length)];
         }
         case MISSING_ANIMAL -> {
            String[] resolutions = new String[]{
               "It was with " + this.culpritName + ". They had been feeding it.",
               this.culpritName + " found it wandering about, and looked after it.",
               this.culpritName + " left my gate open by accident. We caught it together.",
               "It followed " + this.culpritName + " home. It's back now, and it isn't hurt.",
               this.culpritName + "'s child had been playing with it. It's back home now."
            };
            yield resolutions[rng.nextInt(resolutions.length)];
         }
         case VANDALISM -> {
            String[] resolutions = new String[]{
               this.culpritName + " did it. It was an accident, and they were afraid to tell me.",
               "It was " + this.culpritName + "'s child, playing. " + this.culpritName + " is going to help me repair it.",
               this.culpritName + " was angry with me and took it out on that. We've talked, and they said sorry.",
               this.culpritName + " walked right through it in the dark. They're helping me fix it."
            };
            yield resolutions[rng.nextInt(resolutions.length)];
         }
         case STRANGE_SOUNDS -> {
            String[] resolutions = new String[]{
               "It was " + this.culpritName + ", practising a tune! They didn't know anybody could hear.",
               "It was only " + this.culpritName + " making music. I've asked them to do it in the daytime.",
               this.culpritName + " has a new instrument, and they've been playing it every night. They aren't very good yet!"
            };
            yield resolutions[rng.nextInt(resolutions.length)];
         }
         case MISSING_VILLAGER -> {
            String[] resolutions = new String[]{
               this.targetDescription + " has been helping " + this.culpritName + " in the evenings. They're coming for dinner tomorrow!",
               this.targetDescription + " wasn't cross with me at all. They've been busy helping " + this.culpritName + ".",
               this.culpritName + " was ill, and " + this.targetDescription + " has been looking after them. That was kind.",
               this.targetDescription + " and " + this.culpritName + " were planning a surprise for me! I wasn't supposed to know."
            };
            yield resolutions[rng.nextInt(resolutions.length)];
         }
      };
      if (this.secretProtected) {
         this.handleSecretProtectionOutcome(player);
      } else if (this.accusationMade && this.accusedCorrectly) {
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, resolution);
         if (this.hasSecretCollision && this.secretConfiderUuid != null) {
            this.handleSecretBetrayalOutcome(player);
         }
      } else if (this.accusationMade && !this.accusedCorrectly) {
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, "You had the wrong person, so I've said sorry to them. " + resolution);
      } else {
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, resolution);
      }

      this.putBack(player);
      this.completed = true;
   }

   private void handleSecretProtectionOutcome(ServerPlayer player) {
      DialogueManager.SecretData secret = DialogueManager.getPlayerSecret(player.getUUID());
      String confiderName = secret != null ? secret.confiderName() : "Someone";
      VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName + ": \"You know who it was, don't you? And you won't tell me.\"");
      VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName + ": \"Alright. If you gave somebody your word, keep it.\"");
      if (this.secretConfiderUuid != null) {
         VillagerMemory.recordMemory(this.secretConfiderUuid, VillagerMemory.MemoryType.SECRET_KEPT);
         DialogueManager.consumePlayerSecret(player.getUUID());
         ServerLevel world = player.level();
         Village village = VillageQuests.getVillageManager().findNearestVillage(world, player.blockPosition());
         if (village != null) {
            VillageQuests.getReputationManager().modifyReputation(player, village, 5);
         }
      }

      this.scheduleQuestGiverReflectionMail(player);
      ThreadLocalRandom rng = ThreadLocalRandom.current();
      if (rng.nextDouble() < 0.3 && this.secretConfiderUuid != null) {
         this.scheduleConfiderGratitudeMail(player, confiderName);
      }
   }

   private void handleSecretBetrayalOutcome(ServerPlayer player) {
      DialogueManager.SecretData secret = DialogueManager.getPlayerSecret(player.getUUID());
      String confiderName = secret != null ? secret.confiderName() : "Someone";
      VillagerMemory.recordMemory(this.secretConfiderUuid, VillagerMemory.MemoryType.SECRET_REVEALED);
      VillagerMemory.recordMemory(this.secretConfiderUuid, VillagerMemory.MemoryType.TRUST_BETRAYED);
      DialogueManager.consumePlayerSecret(player.getUUID());
      ServerLevel world = player.level();
      Village village = VillageQuests.getVillageManager().findNearestVillage(world, player.blockPosition());
      if (village != null) {
         VillageQuests.getReputationManager().modifyReputation(player, village, -10);
      }

      this.scheduleConfiderBetrayalMail(player, confiderName);
   }

   private void scheduleQuestGiverReflectionMail(ServerPlayer player) {
      String body = "I'm sure you knew who did it when I asked you. I was annoyed that you wouldn't say. I've thought about it since, and I think you were keeping a promise. I'm not annoyed any more.";
      ServerLevel world = player.level();
      MinecraftServer server = world.getServer();
      ScheduledActions.schedule(player, 48000, () -> MailSystemIntegration.sendQuestThankYouLetter(server, player.getUUID(), this.requesterName, this.villagerUuid, body, ItemStack.EMPTY));
   }

   private void scheduleConfiderGratitudeMail(ServerPlayer player, String confiderName) {
      String body = "I heard you were asked about me, and you kept my secret. Thank you. I won't forget it.";
      ServerLevel world = player.level();
      MinecraftServer server = world.getServer();
      ScheduledActions.schedule(player, 72000, () -> MailSystemIntegration.sendQuestThankYouLetter(server, player.getUUID(), confiderName, this.secretConfiderUuid, body, ItemStack.EMPTY));
   }

   private void scheduleConfiderBetrayalMail(ServerPlayer player, String confiderName) {
      String body = "I told you a secret, and you used it to solve their mystery. Now everybody knows. I won't be telling you anything else.";
      ServerLevel world = player.level();
      MinecraftServer server = world.getServer();
      ScheduledActions.schedule(player, 48000, () -> MailSystemIntegration.sendQuestThankYouLetter(server, player.getUUID(), confiderName, this.secretConfiderUuid, body, ItemStack.EMPTY));
   }

   public void investigateClue() {
      this.cluesInvestigated++;
      if (this.cluesInvestigated >= 3) {
         this.clueFound = true;
         if (!this.inAccusationPhase) {
            this.enterAccusationPhase();
         }
      }
   }

   private void enterAccusationPhase() {
      this.inAccusationPhase = true;
      String innocentName = this.findNearbyInnocentName();
      ThreadLocalRandom rng = ThreadLocalRandom.current();
      if (rng.nextBoolean()) {
         this.accusationOptions = new String[]{this.culpritName, innocentName};
         this.correctAccusationIndex = 0;
      } else {
         this.accusationOptions = new String[]{innocentName, this.culpritName};
         this.correctAccusationIndex = 1;
      }
   }

   private String findNearbyInnocentName() {
      ThreadLocalRandom rng = ThreadLocalRandom.current();
      if (this.questWorld != null && this.villageCenter != null) {
         AABB searchBox = new AABB(this.villageCenter).inflate(48.0);
         List<Villager> candidates = this.questWorld
            .getEntities(EntityTypeTest.forClass(Villager.class), searchBox, v -> !v.getUUID().equals(this.villagerUuid) && !v.isBaby());
         List<String> innocentNames = new ArrayList<>();

         for (Villager candidate : candidates) {
            String name = VillageQuests.getNameManager().getName(candidate);
            boolean isTheMissing = this.mysteryType == MysteryQuest.MysteryType.MISSING_VILLAGER && name.equals(this.targetDescription);
            if (!isTheMissing && !name.equals(this.culpritName) && !name.equals(this.requesterName)) {
               innocentNames.add(name);
            }
         }

         if (!innocentNames.isEmpty()) {
            return innocentNames.get(rng.nextInt(innocentNames.size()));
         }
      }

      return this.generateFallbackInnocentName();
   }

   private String generateFallbackInnocentName() {
      String[] innocentPool = new String[]{
         "Old Marten", "Hilde", "Piet", "Ansel", "Berta", "Wren", "Corwin", "Lisbet", "Udo", "Margit", "Theron", "Solveig", "Edric", "Dagny", "Oswin"
      };
      ThreadLocalRandom rng = ThreadLocalRandom.current();
      String picked = innocentPool[rng.nextInt(innocentPool.length)];

      while (picked.equals(this.culpritName)) {
         picked = innocentPool[rng.nextInt(innocentPool.length)];
      }

      return picked;
   }

   public boolean makeAccusation(int choiceIndex) {
      this.accusationMade = true;
      this.accusedCorrectly = choiceIndex == this.correctAccusationIndex;
      this.mysteryConfronted = true;
      this.mysterySolved = true;
      return this.accusedCorrectly;
   }

   public void protectSecret() {
      this.secretProtected = true;
      this.accusationMade = true;
      this.mysteryConfronted = true;
      this.mysterySolved = true;
   }

   public void confrontCulprit() {
      this.mysteryConfronted = true;
   }

   public void solveMystery() {
      this.mysterySolved = true;
   }

   public static boolean checkSecretCollision(ServerPlayer player, MysteryQuest quest) {
      DialogueManager.SecretData secret = DialogueManager.getPlayerSecret(player.getUUID());
      if (secret == null) {
         return false;
      } else {
         boolean typeMatch = doesSecretMatchMystery(secret.secretType(), quest.mysteryType);
         boolean subjectMatch = secret.subjectName().equals(quest.culpritName);
         if (!typeMatch && !subjectMatch) {
            return false;
         } else {
            quest.hasSecretCollision = true;
            quest.secretConfiderUuid = secret.confiderUuid();
            return true;
         }
      }
   }

   private static boolean doesSecretMatchMystery(String secretType, MysteryQuest.MysteryType mysteryType) {
      return switch (secretType) {
         case "stealing_food" -> mysteryType == MysteryQuest.MysteryType.MISSING_ITEM;
         case "crying_at_night" -> mysteryType == MysteryQuest.MysteryType.STRANGE_SOUNDS;
         case "cant_read" -> mysteryType == MysteryQuest.MysteryType.VANDALISM;
         default -> false;
      };
   }

   public static boolean anyPlayerHoldsFoodSecret(ServerLevel world, BlockPos villageCenter) {
      for (ServerPlayer player : world.players()) {
         DialogueManager.SecretData secret = DialogueManager.getPlayerSecret(player.getUUID());
         if (secret != null && "stealing_food".equals(secret.secretType()) && player.blockPosition().closerThan(villageCenter, 128.0)) {
            return true;
         }
      }

      return false;
   }

   private static String[] pickVariant(String[][] pool, Random random) {
      return pool[random.nextInt(pool.length)];
   }

   public static MysteryQuest generateMysteryQuest(String villagerName, UUID villagerUuid, BlockPos villageCenter, int reputation, Random random) {
      return generateMysteryQuest(villagerName, villagerUuid, villageCenter, reputation, random, null);
   }

   /** Null in a village with nobody else in it to have done it. */
   public static MysteryQuest generateMysteryQuest(
      String villagerName, UUID villagerUuid, BlockPos villageCenter, int reputation, Random random, ServerLevel world
   ) {
      int offsetX = random.nextInt(40) - 20;
      int offsetZ = random.nextInt(40) - 20;
      BlockPos hiddenLocation = villageCenter.offset(offsetX, 0, offsetZ);
      Villager suspect = findNearbyVillager(world, villageCenter, random, villagerUuid);
      String culprit = nameOf(suspect);
      String biome = "plains";
      if (world != null) {
         Village biomeVillage = VillageQuests.getVillageManager().findNearestVillage(world, villageCenter);
         if (biomeVillage != null) {
            biome = biomeVillage.getBiomeType();
         }
      }

      MysteryQuest.MysteryType type;
      String target;
      String reason;
      String backstory;
      int reward;
      if (reputation < 25) {
         boolean lowRepFoodBias = world != null && anyPlayerHoldsFoodSecret(world, villageCenter);
         boolean pickAnimal = lowRepFoodBias ? random.nextDouble() < 0.4 : random.nextBoolean();
         if (pickAnimal) {
            type = MysteryQuest.MysteryType.MISSING_ANIMAL;

            target = switch (biome) {
               case "desert" -> random.nextBoolean() ? "camel" : "rabbit";
               case "taiga", "snowy" -> random.nextBoolean() ? "dog" : "fox";
               case "savanna" -> random.nextBoolean() ? "goat" : "sheep";
               case "swamp" -> random.nextBoolean() ? "frog" : "chicken";
               case "jungle" -> random.nextBoolean() ? "parrot" : "cat";
               default -> random.nextBoolean() ? "chicken" : "sheep";
            };
            String[] variant = pickVariant(MISSING_ANIMAL_BACKSTORIES, random);
            backstory = variant[0];
            reason = variant[1];
            reward = 6;
         } else {
            type = MysteryQuest.MysteryType.MISSING_ITEM;

            target = switch (biome) {
               case "desert" -> random.nextBoolean() ? "decorated pot" : "golden hoe";
               case "taiga", "snowy" -> random.nextBoolean() ? "pair of leather boots" : "iron axe";
               case "savanna" -> random.nextBoolean() ? "clock" : "bundle";
               case "swamp" -> random.nextBoolean() ? "fishing rod" : "clock";
               case "jungle" -> random.nextBoolean() ? "bag of cocoa beans" : "enchanted book";
               default -> random.nextBoolean() ? "golden hoe" : "enchanted book";
            };
            String[] variant = pickVariant(MISSING_ITEM_BACKSTORIES, random);
            backstory = variant[0];
            reason = variant[1];
            reward = 7;
         }
      } else if (reputation < 75) {
         boolean foodSecretBias = world != null && anyPlayerHoldsFoodSecret(world, villageCenter);
         double roll = random.nextDouble();
         double vandalismThreshold = foodSecretBias ? 0.3 : 0.33;
         double soundsThreshold = foodSecretBias ? 0.6 : 0.66;
         if (roll < vandalismThreshold) {
            type = MysteryQuest.MysteryType.VANDALISM;

            target = switch (biome) {
               case "desert" -> random.nextBoolean() ? "flower pot" : "fence";
               case "taiga", "snowy" -> random.nextBoolean() ? "window" : "fence";
               case "swamp" -> random.nextBoolean() ? "boat" : "fence";
               default -> "flower pot";
            };
            String[] variant = pickVariant(VANDALISM_BACKSTORIES, random);
            backstory = variant[0];
            reason = variant[1];
            reward = 10;
         } else if (roll < soundsThreshold) {
            type = MysteryQuest.MysteryType.STRANGE_SOUNDS;

            target = switch (biome) {
               case "desert" -> "humming";
               case "taiga", "snowy" -> "knocking";
               case "swamp" -> "ringing";
               case "jungle" -> "drumming";
               default -> "whistling";
            };
            String[] variant = pickVariant(STRANGE_SOUNDS_BACKSTORIES, random);
            backstory = variant[0];
            reason = variant[1];
            reward = 12;
         } else {
            type = MysteryQuest.MysteryType.MISSING_ITEM;
            target = "bag of emeralds";
            String[] variant = pickVariant(MISSING_ITEM_MID_BACKSTORIES, random);
            backstory = variant[0];
            reason = variant[1];
            reward = 15;
         }
      } else {
         type = MysteryQuest.MysteryType.MISSING_VILLAGER;
         target = culprit;
         suspect = suspect == null ? null : findNearbyVillager(world, villageCenter, random, villagerUuid, suspect.getUUID());
         culprit = nameOf(suspect);
         String[] variant = pickVariant(MISSING_VILLAGER_BACKSTORIES, random);
         backstory = variant[0];
         reason = variant[1];
         reward = 20;
      }

      if (world != null && suspect == null) return null;

      MysteryQuest quest = new MysteryQuest(villagerName, villagerUuid, type, target, hiddenLocation, culprit, reason, backstory, reward);
      quest.culpritUuid = suspect == null ? null : suspect.getUUID();
      quest.setVillageContext(world, villageCenter);
      return quest;
   }

   /** Nobody in particular, phrased so the clue lines still read as sentences. */
   private static final String SOMEBODY = "someone in the village";

   /** Rings to try, in blocks. A village that fills the first one never needs the second. */
   private static final double[] CULPRIT_SEARCH = {48.0, 96.0};

   /**
    * Somebody who is actually there to be suspected.
    *
    * <p>The clue lines send the player to this person by name - "check with Viola, that's all I'll
    * say" - so the name has to belong to a villager who exists and who can be picked out of a
    * crowd. It used to fall back to a name drawn from the pool when the search came up empty,
    * which sent people looking for somebody who had never been born.
    *
    * <p>Two things are guaranteed here. The villager is real, found by widening the search rather
    * than by inventing. And they are named, which is what puts the nameplate over their head:
    * without that step even a real culprit is one of twenty identical figures. Where there is
    * genuinely nobody else, the mystery keeps its shape by naming nobody.
    */
   private static Villager findNearbyVillager(ServerLevel world, BlockPos villageCenter, Random random, UUID... except) {
      if (world == null) return null;
      List<UUID> spokenFor = List.of(except);

      for (double radius : CULPRIT_SEARCH) {
         AABB searchBox = new AABB(villageCenter).inflate(radius);
         List<Villager> candidates = world.getEntities(EntityTypeTest.forClass(Villager.class), searchBox,
            v -> !spokenFor.contains(v.getUUID()) && !v.isBaby());
         if (candidates.isEmpty()) continue;

         return candidates.get(random.nextInt(candidates.size()));
      }

      return null;
   }

   private static String nameOf(Villager villager) {
      if (villager == null) return SOMEBODY;
      // Naming them is the half that makes them findable: it hangs the nameplate.
      VillageQuests.getNameManager().assignNameIfNeeded(villager);
      return VillageQuests.getNameManager().getName(villager);
   }

   public MysteryQuest.MysteryType getMysteryType() {
      return this.mysteryType;
   }

   public String getTargetDescription() {
      return this.targetDescription;
   }

   public String getCulpritName() {
      return this.culpritName;
   }

   public int getCluesInvestigated() {
      return this.cluesInvestigated;
   }

   public boolean isClueFound() {
      return this.clueFound;
   }

   public boolean isMysteryConfronted() {
      return this.mysteryConfronted;
   }

   public boolean isInAccusationPhase() {
      return this.inAccusationPhase;
   }

   public String[] getAccusationOptions() {
      return this.accusationOptions;
   }

   public int getCorrectAccusationIndex() {
      return this.correctAccusationIndex;
   }

   public boolean isAccusationMade() {
      return this.accusationMade;
   }

   public boolean isAccusedCorrectly() {
      return this.accusedCorrectly;
   }

   public boolean hasSecretCollision() {
      return this.hasSecretCollision;
   }

   public UUID getSecretConfiderUuid() {
      return this.secretConfiderUuid;
   }

   public boolean isSecretProtected() {
      return this.secretProtected;
   }

   public static String getClueDialogue(MysteryQuest.MysteryType type, int clueNumber, String targetDescription, String culpritName, String witnessName) {
      ThreadLocalRandom rng = ThreadLocalRandom.current();
      boolean alt = rng.nextBoolean();

      return switch (type) {
         case MISSING_ITEM -> {
            switch (clueNumber) {
               case 1:
                  yield alt
                     ? "The " + targetDescription + "? I haven't seen it, sorry. Try the others."
                     : "I heard it was missing. I don't know who has it.";
               case 2:
                  yield alt
                     ? "I saw " + culpritName + " carrying something like that yesterday."
                     : "I saw " + culpritName + " near the house that day.";
               default:
                  yield alt
                     ? "I think " + culpritName + " has it. Look at what they're holding!"
                     : culpritName + " told me they had found one. Ask about that.";
            }
         }
         case MISSING_ANIMAL -> {
            switch (clueNumber) {
               case 1:
                  yield alt
                     ? "I heard an animal outside last night, but I didn't see it."
                     : "I haven't seen it. The fence looks fine, so somebody must have opened the gate.";
               case 2:
                  yield alt
                     ? "I saw it following " + culpritName + " yesterday."
                     : culpritName + "'s child was playing by the pen yesterday.";
               default:
                  yield alt
                     ? "It's with " + culpritName + ". Go and look!"
                     : culpritName + " was asking me what they eat. I think it's with them.";
            }
         }
         case VANDALISM -> {
            switch (clueNumber) {
               case 1:
                  yield alt
                     ? "It happened at night. I was asleep, so I didn't see who did it."
                     : "I heard a crash, but I didn't go out to look.";
               case 2:
                  yield alt
                     ? "I saw " + culpritName + " out there late that night."
                     : culpritName + " had an argument with them the day before.";
               default:
                  yield alt
                     ? culpritName + " told me they feel bad about it. I think they did it."
                     : "It was " + culpritName + ". I saw them from my window.";
            }
         }
         case STRANGE_SOUNDS -> {
            switch (clueNumber) {
               case 1:
                  yield alt
                     ? "I've heard it too, but I don't know what it is."
                     : "I sleep too well to hear anything. Ask somebody else.";
               case 2:
                  yield alt
                     ? "It sounds like it comes from where " + culpritName + " is."
                     : "It's loudest near " + culpritName + ".";
               default:
                  yield alt
                     ? "It follows " + culpritName + " about. I've noticed that."
                     : "I'm sure it's " + culpritName + ".";
            }
         }
         case MISSING_VILLAGER -> {
            switch (clueNumber) {
               case 1:
                  yield alt
                     ? "I saw them this morning. They looked busy!"
                     : "They haven't said anything to me about it. Ask somebody else.";
               case 2:
                  yield alt
                     ? "I saw them with " + culpritName + " yesterday."
                     : "They've been going to see " + culpritName + " every evening.";
               default:
                  yield alt
                     ? "They aren't cross with anybody. They've been helping " + culpritName + "."
                     : culpritName + " told me they've been helping out over there.";
            }
         }
      };
   }

   public static enum MysteryType {
      MISSING_ITEM("stolen item"),
      MISSING_ANIMAL("escaped animal"),
      VANDALISM("property damage"),
      STRANGE_SOUNDS("mysterious noises"),
      MISSING_VILLAGER("missing person");

      private final String description;

      private MysteryType(String description) {
         this.description = description;
      }

      public String getDescription() {
         return this.description;
      }
   }


}
