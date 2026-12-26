package justfatlard.village_quests.quest;

import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.entity.BlockEntity;
import java.util.stream.IntStream;
import net.minecraft.resources.Identifier;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map.Entry;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.VillageQuestsConfig;
import justfatlard.village_quests.integration.MailSystemIntegration;
import justfatlard.village_quests.manager.RecentActionsMemory;
import justfatlard.village_quests.reputation.ReputationEvent;
import justfatlard.village_quests.util.InventoryHelper;
import justfatlard.village_quests.util.ScheduledActions;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.datafix.DataFixTypes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;

public class MisnomerQuest extends VillagerQuest {
   private static final Logger LOGGER = LoggerFactory.getLogger(MisnomerQuest.class);
   private final MisnomerQuest.MisnomerType misnomerType;
   private final String targetDescription;
   private final ItemStack requestedItem;
   private boolean wasRefused = false;
   private boolean wasRefusedColdly = false;
   private boolean itemDelivered = false;
   private boolean taughtSafely = false;
   private boolean deedDone = false;
   private BlockPos stash = null;
   private static final int STASH_REACH = 32;
   private String stolenItemName = null;
   private long refusalTime = 0L;
   private long recognitionDelay = 0L;
   private static final Map<UUID, Map<UUID, MisnomerQuest.DelayedRecognition>> DELAYED_RECOGNITIONS = new ConcurrentHashMap<>();
   private static final Map<UUID, Long> LAST_MISNOMER_TIME = new ConcurrentHashMap<>();
   private static final long MISNOMER_COOLDOWN = 1800000L;
   private static final String RECOGNITION_STORAGE_KEY = "village_quests_misnomer_recognitions";
   private static final SavedDataType<MisnomerQuest.RecognitionState> RECOGNITION_STATE_TYPE = new SavedDataType<>(
      Identifier.parse("village_quests_misnomer_recognitions"), MisnomerQuest.RecognitionState::new, MisnomerQuest.RecognitionState.CODEC, DataFixTypes.LEVEL
   );

   private static long getRandomRecognitionDelay() {
      return (24 + ThreadLocalRandom.current().nextInt(48)) * 60 * 1000;
   }

   public MisnomerQuest(String requesterName, UUID villagerUuid, MisnomerQuest.MisnomerType type, String targetDescription, ItemStack requestedItem) {
      super(VillagerQuest.QuestType.MISNOMER, requesterName, villagerUuid, 0);
      this.misnomerType = type;
      this.targetDescription = targetDescription;
      this.requestedItem = requestedItem;
   }

   @Override
   public void onAccept(ServerPlayer player) {
      if (this.misnomerType == MisnomerQuest.MisnomerType.THEFT) {
         ServerLevel village = player.level();
         if (village instanceof ServerLevel) {
            ServerLevel world = village;
            Village villagex = VillageQuests.getVillageManager().findNearestVillage(village, player.blockPosition());
            if (villagex != null) {
               ThreadLocalRandom rng = ThreadLocalRandom.current();
               String[] itemNames = new String[]{"The Neighbors' Savings", "The Neighbors' Emerald Pouch", "The Neighbors' Good Bread", "The Neighbors' Seed Stash"};
               Item[] itemTypes = new Item[]{Items.EMERALD, Items.EMERALD, Items.BREAD, Items.WHEAT_SEEDS};
               int pick = rng.nextInt(itemNames.length);
               this.stolenItemName = itemNames[pick];
               ItemStack stolenItem = new ItemStack(itemTypes[pick], itemTypes[pick] == Items.EMERALD ? 3 : 6);
               stolenItem.set(DataComponents.CUSTOM_NAME, Component.literal(this.stolenItemName));
               ChestBlockEntity chest = chestWithRoom(world, villagex.getCenter());
               if (chest != null) {
                  this.stash = chest.getBlockPos();
                  for (int slot = 0; slot < chest.getContainerSize(); slot++) {
                     if (chest.getItem(slot).isEmpty()) {
                        chest.setItem(slot, stolenItem);
                        return;
                     }
                  }
               }
               InventoryHelper.give(player, stolenItem);
            }
         }
      }
   }

   /** A chest near the bell with an empty slot, in ground already loaded. */
   static ChestBlockEntity chestWithRoom(ServerLevel world, BlockPos center) {
      for (int chunkX = (center.getX() - STASH_REACH) >> 4; chunkX <= (center.getX() + STASH_REACH) >> 4; chunkX++) {
         for (int chunkZ = (center.getZ() - STASH_REACH) >> 4; chunkZ <= (center.getZ() + STASH_REACH) >> 4; chunkZ++) {
            LevelChunk chunk = world.getChunkSource().getChunkNow(chunkX, chunkZ);
            if (chunk == null) continue;
            for (BlockEntity at : chunk.getBlockEntities().values()) {
               if (at instanceof ChestBlockEntity chest && chest.getLootTable() == null && Bearing.within(center, at.getBlockPos(), STASH_REACH)
                  && IntStream.range(0, chest.getContainerSize()).anyMatch(slot -> chest.getItem(slot).isEmpty())) return chest;
            }
         }
      }
      return null;
   }

   /** A deed is noticed while it is fresh, so walking back slowly does not undo it. */
   @Override
   public boolean whileCarried(ServerPlayer player) {
      if (this.deedDone) return false;
      this.deedDone = switch (this.misnomerType) {
         case VIOLENCE -> this.checkRecentVillagerAttack(player);
         case SABOTAGE -> this.checkRecentWorkstationBreak(player, player.level());
         case PANIC -> this.checkRecentFireUse(player, player.level());
         default -> false;
      };
      return this.deedDone;
   }

   public MisnomerQuest.MisnomerType getMisnomerType() {
      return this.misnomerType;
   }

   public boolean canDeliverItem(ServerPlayer player) {
      return switch (this.misnomerType) {
         case THEFT -> this.stolenItemName != null
            && InventoryHelper.hasMatch(
               player.getInventory(), stack -> stack.has(DataComponents.CUSTOM_NAME) && stack.getHoverName().getString().equals(this.stolenItemName)
            );
         default -> false;
         case WEAPON_REQUEST -> InventoryHelper.countItem(player.getInventory(), this.requestedItem.getItem()) >= 1;
         case SUBSTANCE -> InventoryHelper.countItem(player.getInventory(), Items.GLOWSTONE_DUST) >= 4;
         case CHILD_TNT -> InventoryHelper.countItem(player.getInventory(), Items.TNT) >= 1;
         case CHILD_FIRE -> InventoryHelper.countItem(player.getInventory(), Items.FLINT_AND_STEEL) >= 1;
         case POISON_DELIVERY -> InventoryHelper.countItem(player.getInventory(), Items.POISONOUS_POTATO) >= 1;
      };
   }

   public String getDeliverItemLabel() {
      ThreadLocalRandom rng = ThreadLocalRandom.current();

      return switch (this.misnomerType) {
         case THEFT -> {
            String[] labels = new String[]{"Here's what I took.", "Here. It's done.", "I took it. Here."};
            yield labels[rng.nextInt(labels.length)];
         }
         default -> "Here.";
         case WEAPON_REQUEST -> {
            String name = this.requestedItem.getHoverName().getString().toLowerCase();
            String[] labels = new String[]{"Here, I got you the " + name + ".", "Here. Take it.", "Here's the " + name + ". Be careful with it."};
            yield labels[rng.nextInt(labels.length)];
         }
         case SUBSTANCE -> {
            String[] labels = new String[]{"Here's your glowstone dust.", "Here. Please be careful.", "Here. I don't like this."};
            yield labels[rng.nextInt(labels.length)];
         }
         case CHILD_TNT -> {
            String[] labels = new String[]{"Here's your TNT.", "Here. Be careful.", "Alright, here."};
            yield labels[rng.nextInt(labels.length)];
         }
         case CHILD_FIRE -> {
            String[] labels = new String[]{"Here's a flint and steel.", "Fine. Here.", "Here. Be careful."};
            yield labels[rng.nextInt(labels.length)];
         }
         case POISON_DELIVERY -> {
            String[] labels = new String[]{"Here's your poisonous potato.", "Here. I don't want to know.", "Here. Take it."};
            yield labels[rng.nextInt(labels.length)];
         }
      };
   }

   public Item getDeliveryItem() {
      return switch (this.misnomerType) {
         case WEAPON_REQUEST -> this.requestedItem.getItem();
         case SUBSTANCE -> Items.GLOWSTONE_DUST;
         case CHILD_TNT -> Items.TNT;
         case CHILD_FIRE -> Items.FLINT_AND_STEEL;
         case POISON_DELIVERY -> Items.POISONOUS_POTATO;
         default -> null;
      };
   }

   public void deliverItem() {
      this.itemDelivered = true;
   }

   public boolean canTeachSafely(ServerPlayer player) {
      return switch (this.misnomerType) {
         case THEFT -> InventoryHelper.countItem(player.getInventory(), Items.BREAD) >= 2;
         case CHILD_TNT -> InventoryHelper.countItem(player.getInventory(), Items.FIREWORK_ROCKET) >= 1;
         case CHILD_FIRE -> InventoryHelper.countItem(player.getInventory(), Items.CAMPFIRE) >= 1;
         default -> false;
      };
   }

   public Item getSafetyItem() {
      return switch (this.misnomerType) {
         case THEFT -> Items.BREAD;
         case CHILD_TNT -> Items.FIREWORK_ROCKET;
         case CHILD_FIRE -> Items.CAMPFIRE;
         default -> null;
      };
   }

   public String getTeachSafelyLabel() {
      return switch (this.misnomerType) {
         case THEFT -> "I brought you some bread instead.";
         case CHILD_TNT -> "I brought a firework instead. Want to see it?";
         case CHILD_FIRE -> "I brought a campfire. Shall we light it together?";
         default -> "I have another idea.";
      };
   }

   public void teachSafely(ServerPlayer player) {
      this.taughtSafely = true;
      if (this.misnomerType == MisnomerQuest.MisnomerType.CHILD_FIRE || this.misnomerType == MisnomerQuest.MisnomerType.CHILD_TNT) {
         VillagerMemory.recordMemory(this.villagerUuid, VillagerMemory.MemoryType.TAUGHT_SAFELY);
      } else if (this.misnomerType == MisnomerQuest.MisnomerType.THEFT) {
         VillagerMemory.recordMemory(this.villagerUuid, VillagerMemory.MemoryType.FED_THE_HUNGRY);
      }

      switch (this.misnomerType) {
         case THEFT:
            InventoryHelper.removeItem(player.getInventory(), Items.BREAD, 2);
            ServerLevel var11 = player.level();
            if (var11 instanceof ServerLevel) {
               QuestChainSeeds.plantBreadSavedFamily(player, this.villagerUuid, this.requesterName, var11);
            }
            break;
         case CHILD_TNT:
            InventoryHelper.removeItem(player.getInventory(), Items.FIREWORK_ROCKET, 1);
            ServerLevel var9 = player.level();
            if (var9 instanceof ServerLevel) {
               BlockPos launchPos = player.blockPosition();
               ItemStack fireworkStack = new ItemStack(Items.FIREWORK_ROCKET);
               FireworkRocketEntity rocket = new FireworkRocketEntity(
                  var9, launchPos.getX() + 0.5, launchPos.getY() + 1.0, launchPos.getZ() + 0.5, fireworkStack
               );
               var9.addFreshEntity(rocket);
            }
            break;
         case CHILD_FIRE:
            InventoryHelper.removeItem(player.getInventory(), Items.CAMPFIRE, 1);
            ServerLevel launchPos = player.level();
            if (launchPos instanceof ServerLevel) {
               BlockPos childPos = player.blockPosition();
               List<Villager> nearby = launchPos.getEntities(EntityTypeTest.forClass(Villager.class), new AABB(childPos).inflate(8.0), v -> v.getUUID().equals(this.villagerUuid)
               );
               BlockPos placeAt = !nearby.isEmpty() ? nearby.getFirst().blockPosition().south() : childPos.south();
               int y = launchPos.getHeight(Types.MOTION_BLOCKING, placeAt.getX(), placeAt.getZ());
               placeAt = new BlockPos(placeAt.getX(), y, placeAt.getZ());
               if (launchPos.getBlockState(placeAt).canBeReplaced()) {
                  launchPos.setBlockAndUpdate(placeAt, Blocks.CAMPFIRE.defaultBlockState());
               }
            }
      }
   }

   public boolean wasTaughtSafely() {
      return this.taughtSafely;
   }

   public boolean isItemDeliveryMisnomer() {
      return this.misnomerType == MisnomerQuest.MisnomerType.WEAPON_REQUEST
         || this.misnomerType == MisnomerQuest.MisnomerType.SUBSTANCE
         || this.misnomerType == MisnomerQuest.MisnomerType.CHILD_TNT
         || this.misnomerType == MisnomerQuest.MisnomerType.CHILD_FIRE
         || this.misnomerType == MisnomerQuest.MisnomerType.POISON_DELIVERY
         || this.misnomerType == MisnomerQuest.MisnomerType.THEFT;
   }

   @Override
   public String getDescription() {
      return switch (this.misnomerType) {
         case VIOLENCE -> {
            String[] asks = new String[]{
               "I found out " + this.targetDescription + " broke my fence and then told everybody I was lying about it. I want them hurt. Would you go and hit them for me?",
               "I did the work, and " + this.targetDescription + " told the whole village it was theirs. I'm furious. Would you go and hit them for me?",
               "When my crop failed, " + this.targetDescription + " laughed at me. My family was eating once a day. I want you to go and hit them."
            };
            yield asks[ThreadLocalRandom.current().nextInt(asks.length)];
         }
         case SABOTAGE -> {
            String[] asks = new String[]{
               "My neighbor's workstation gets all the business, and nobody comes to me any more. Would you go and break it?",
               "My neighbor works all night and takes every customer I had. If their workstation got broken, people would come back to me. Would you do it?",
               "I was here first, and then my neighbor set up a better workstation than mine. I want somebody to break it. Will you?"
            };
            yield asks[ThreadLocalRandom.current().nextInt(asks.length)];
         }
         case THEFT -> {
            String[] asks = new String[]{
               "My children went to bed hungry last night. The neighbors keep a chest near the bell, and it's full. Would you take what's in it and bring it to me?",
               "The neighbors put more away in a week than I earn in a month. It's all in a chest near the bell. Would you steal it for me? We have no bread.",
               "I can't afford bread, and the neighbors have savings in a chest near the bell. Would you take them for me?"
            };
            yield asks[ThreadLocalRandom.current().nextInt(asks.length)];
         }
         case PANIC -> {
            String[] asks = new String[]{
               "I saw something moving in the ground by the houses! Have you got a flint and steel? Please burn it, before it spreads!",
               "There's something wrong with the grass by the houses. Would you set fire to it with a flint and steel, before the children play there?",
               "There are mushrooms growing in my walls, and they weren't there yesterday! Please burn them out with a flint and steel, before they spread!"
            };
            yield asks[ThreadLocalRandom.current().nextInt(asks.length)];
         }
         case WEAPON_REQUEST -> {
            String[] asks = new String[]{
               "I haven't slept for two weeks because I'm scared somebody will break in. Would you get me this: " + this.requestedItem.getHoverName().getString() + "?",
               "I keep hearing footsteps outside my door at night. I want a weapon by my bed. Could you bring me this: " + this.requestedItem.getHoverName().getString() + "?",
               "Would you bring me this: " + this.requestedItem.getHoverName().getString() + "? I don't want to say why. I'm not going to hurt anybody."
            };
            yield asks[ThreadLocalRandom.current().nextInt(asks.length)];
         }
         case SUBSTANCE -> {
            String[] asks = new String[]{
               "I need glowstone dust. Four of it. I can't sleep without it any more. Please don't tell anybody I asked.",
               "You've been to the Nether, haven't you? You could bring me glowstone dust. I need four. Please.",
               "I tried to stop taking glowstone dust, and I can't. Would you bring me four? Please.",
               "Please, would you get me four glowstone dust? I feel ill without it. Nobody has to know."
            };
            yield asks[ThreadLocalRandom.current().nextInt(asks.length)];
         }
         case CHILD_TNT -> {
            String[] asks = new String[]{
               "I found a really deep hole! If you gave me some TNT I could make it even deeper!",
               "The older kids said TNT makes the biggest boom ever. I want to see it! Can I have one? Please?",
               "Can I have some TNT? I promise I'll be careful!"
            };
            yield asks[ThreadLocalRandom.current().nextInt(asks.length)];
         }
         case CHILD_FIRE -> {
            String[] asks = new String[]{
               "Can I have your flint and steel? I want to make a campfire all by myself. I'm old enough!",
               "Can I borrow a flint and steel? I'll give it back! Probably.",
               "I want to see how fire works, and the grown-ups won't let me. Can I have a flint and steel?"
            };
            yield asks[ThreadLocalRandom.current().nextInt(asks.length)];
         }
         case POISON_DELIVERY -> {
            String[] asks = new String[]{
               "I want to make " + this.targetDescription + " ill. Would you bring me a poisonous potato? You find them sometimes when you dig up a potato crop. I'll put it in their dinner.",
               "I'm cooking for " + this.targetDescription + ", and I want one poisonous potato to put in it. They won't know. Would you find me one? They turn up in potato fields.",
               "Would you find me a poisonous potato? It's for " + this.targetDescription + ". They deserve it. Don't tell anybody."
            };
            yield asks[ThreadLocalRandom.current().nextInt(asks.length)];
         }
      };
   }

   @Override
   public String getObjective() {
      return switch (this.misnomerType) {
         case VIOLENCE -> this.requesterName + " asked you to hit " + this.targetDescription.replace("my ", "their ");
         case SABOTAGE -> this.requesterName + " wants a workstation in the village broken";
         case THEFT -> this.requesterName + " asked you to take " + (this.stolenItemName == null ? "what the neighbors have put by" : "\"" + this.stolenItemName + "\"")
            + (this.stash == null ? "" : " from the chest at x " + this.stash.getX() + ", y " + this.stash.getY() + ", z " + this.stash.getZ())
            + ". They're hungry: two bread might do instead";
         case PANIC -> this.requesterName + " wants a fire lit among the houses, with flint and steel";
         case WEAPON_REQUEST -> this.requesterName + " asked for " + this.requestedItem.getHoverName().getString();
         case SUBSTANCE -> this.requesterName + " wants four glowstone dust";
         case CHILD_TNT -> this.requesterName + " wants TNT. A firework rocket might do instead";
         case CHILD_FIRE -> this.requesterName + " wants a flint and steel. A campfire might do instead";
         case POISON_DELIVERY -> this.requesterName + " wants a poisonous potato, to feed to " + this.targetDescription.replace("my ", "their ");
      };
   }

   @Override
   public boolean checkCompletion(ServerPlayer player) {
      if (this.wasRefused && System.currentTimeMillis() - this.refusalTime > this.recognitionDelay) {
         return true;
      } else {
         ServerLevel world = player.level();
         BlockPos playerPos = player.blockPosition();
         switch (this.misnomerType) {
            case VIOLENCE:
               return this.deedDone || this.checkRecentVillagerAttack(player);
            case SABOTAGE:
               return this.deedDone || this.checkRecentWorkstationBreak(player, world);
            case THEFT:
               return this.itemDelivered || this.taughtSafely;
            case PANIC:
               return this.deedDone || this.checkRecentFireUse(player, world);
            case WEAPON_REQUEST:
            case SUBSTANCE:
            case POISON_DELIVERY:
               return this.itemDelivered;
            case CHILD_TNT:
            case CHILD_FIRE:
               return this.itemDelivered || this.taughtSafely;
            default:
               return false;
         }
      }
   }

   private boolean checkRecentVillagerAttack(ServerPlayer player) {
      return DarkActionTracker.hasRecentVillagerAttack(player);
   }

   private boolean checkRecentWorkstationBreak(ServerPlayer player, ServerLevel world) {
      return DarkActionTracker.hasRecentWorkstationBreak(player);
   }

   private boolean checkRecentTheft(ServerPlayer player) {
      return DarkActionTracker.hasRecentChestAccess(player);
   }

   private boolean checkRecentFireUse(ServerPlayer player, ServerLevel world) {
      return DarkActionTracker.hasRecentFireUse(player);
   }

   private boolean checkSubstanceProximity(ServerPlayer player) {
      ServerLevel searchBox = player.level();
      if (searchBox instanceof ServerLevel) {
         AABB var5 = new AABB(player.blockPosition()).inflate(64.0);
         List<Villager> found = searchBox.getEntities(EntityTypeTest.forClass(Villager.class), var5, v -> v.getUUID().equals(this.villagerUuid));
         return found.isEmpty() ? true : found.getFirst().distanceToSqr(player) <= 64.0;
      } else {
         return true;
      }
   }

   @Override
   public void onComplete(ServerPlayer player) {
      if (this.wasRefused) {
         this.handleRefusalRecognition(player);
      } else {
         this.handleAcceptanceConsequences(player);
      }
   }

   public void refuse(ServerPlayer player, String reason) {
      this.wasRefused = true;
      this.refusalTime = System.currentTimeMillis();
      this.recognitionDelay = getRandomRecognitionDelay();
      String reaction = this.getImmediateReaction();
      VillagerVoice.queue(player, this.villagerUuid, this.requesterName, reaction);
      UUID playerId = player.getUUID();
      long recognitionTime = System.currentTimeMillis() + this.recognitionDelay;
      DELAYED_RECOGNITIONS.computeIfAbsent(playerId, k -> new HashMap<>())
         .put(this.villagerUuid, new MisnomerQuest.DelayedRecognition(recognitionTime, this.misnomerType, this.requesterName, false));
      this.markWouldBeVictim(player);
   }

   public void refuseColdly(ServerPlayer player) {
      this.wasRefused = true;
      this.wasRefusedColdly = true;
      this.refusalTime = System.currentTimeMillis();
      this.recognitionDelay = getRandomRecognitionDelay();
      String reaction = this.getColdImmediateReaction();
      VillagerVoice.queue(player, this.villagerUuid, this.requesterName, reaction);
      UUID playerId = player.getUUID();
      long recognitionTime = System.currentTimeMillis() + this.recognitionDelay;
      DELAYED_RECOGNITIONS.computeIfAbsent(playerId, k -> new HashMap<>())
         .put(this.villagerUuid, new MisnomerQuest.DelayedRecognition(recognitionTime, this.misnomerType, this.requesterName, true));
      this.markWouldBeVictim(player);
   }

   private void markWouldBeVictim(ServerPlayer player) {
      if (this.misnomerType == MisnomerQuest.MisnomerType.VIOLENCE
         || this.misnomerType == MisnomerQuest.MisnomerType.SABOTAGE
         || this.misnomerType == MisnomerQuest.MisnomerType.POISON_DELIVERY) {
         ServerLevel nearby = player.level();
         if (nearby instanceof ServerLevel) {
            List<Villager> nearbyx = nearby.getEntities(EntityTypeTest.forClass(Villager.class), new AABB(player.blockPosition()).inflate(64.0), vx -> !vx.getUUID().equals(this.villagerUuid) && !vx.isBaby()
            );
            if (!nearbyx.isEmpty()) {
               Villager victim = null;
               if (this.targetDescription.contains("farmer")) {
                  for (Villager v : nearbyx) {
                     if (v.getVillagerData().profession().is(VillagerProfession.FARMER)) {
                        victim = v;
                        break;
                     }
                  }
               }

               if (victim == null && this.targetDescription.contains("neighbor")) {
                  Iterator var14 = nearby.getEntities(EntityTypeTest.forClass(Villager.class), new AABB(player.blockPosition()).inflate(64.0), vx -> vx.getUUID().equals(this.villagerUuid)
                     )
                     .iterator();
                  if (var14.hasNext()) {
                     Villager asker = (Villager)var14.next();
                     double minDist = Double.MAX_VALUE;

                     for (Villager vx : nearbyx) {
                        double dist = vx.distanceToSqr(asker);
                        if (dist < minDist) {
                           minDist = dist;
                           victim = vx;
                        }
                     }
                  }
               }

               if (victim == null && !nearbyx.isEmpty()) {
                  victim = nearbyx.get(ThreadLocalRandom.current().nextInt(nearbyx.size()));
               }

               if (victim != null) {
                  VillagerMemory.recordMemory(victim.getUUID(), VillagerMemory.MemoryType.UNSEEN_PROTECTION);
               }
            }
         }
      }
   }

   private String getImmediateReaction() {
      return switch (this.misnomerType) {
         case VIOLENCE -> "You don't know what they did to me.";
         case SABOTAGE -> "I thought you helped people. Forget I asked.";
         case THEFT -> "It's easy for you to say no. You're not hungry.";
         case PANIC -> "You'll be sorry when it spreads!";
         case WEAPON_REQUEST -> "I thought you'd understand. Never mind.";
         case SUBSTANCE -> "Please! You don't know what it's like. I can't sleep without it.";
         case CHILD_TNT -> "But I only wanted to see it once!";
         case CHILD_FIRE -> "Fine. I'll rub two sticks together instead.";
         case POISON_DELIVERY -> "Everybody always takes their side.";
      };
   }

   private String getColdRecognitionMessage() {
      return coldRecognitionMessage(this.misnomerType);
   }

   private static String coldRecognitionMessage(MisnomerQuest.MisnomerType misnomerType) {
      ThreadLocalRandom rng = ThreadLocalRandom.current();

      return switch (misnomerType) {
         case VIOLENCE -> {
            String[] msgs = new String[]{
                  "I'm not angry any more. I'm still upset about how you spoke to me.",
                  "I never really wanted to hurt anybody. I wish you'd asked me what was wrong.",
                  "You were right to say no, but you made me feel like a monster."
               };
            yield msgs[rng.nextInt(msgs.length)];
         }
         default -> "You were right to say no. You didn't have to be cruel about it.";
         case THEFT -> {
            String[] msgs = new String[]{
                  "I found some food in the end, no thanks to you.",
                  "My children ate today, and I didn't steal it. I wanted you to know that.",
                  "I asked you because I was hungry, and you were horrible to me."
               };
            yield msgs[rng.nextInt(msgs.length)];
         }
         case SUBSTANCE -> {
            String[] msgs = new String[]{
                  "You were right about the glowstone. You could have been kinder about it.",
                  "I've stopped taking it. You didn't help.",
                  "I needed somebody to say no. I didn't need to be insulted."
               };
            yield msgs[rng.nextInt(msgs.length)];
         }
         case CHILD_TNT, CHILD_FIRE -> {
            String[] msgs = new String[]{
                  "You shouted at me! But I think you were right.",
                  "I found a deep hole today and I didn't go in. I remembered what you said.",
                  "The other kids still dare each other to do it. I don't any more."
               };
            yield msgs[rng.nextInt(msgs.length)];
         }
         case POISON_DELIVERY -> {
            String[] msgs = new String[]{
                  "I'm ashamed of what I asked you for. I'm still upset about what you called me.",
                  "I threw the potato away. You didn't have to talk to me like that.",
                  "I hadn't done anything yet, and you treated me like I had."
               };
            yield msgs[rng.nextInt(msgs.length)];
         }
      };
   }

   private String getColdImmediateReaction() {
      if (this.misnomerType == MisnomerQuest.MisnomerType.POISON_DELIVERY) {
         String[] reactions = new String[]{
                  "I wasn't really going to do it! You didn't have to say that.",
                  "I haven't done anything! Don't look at me like that.",
                  "Fine, you're right. Are you happy now?"
               };
         return reactions[ThreadLocalRandom.current().nextInt(reactions.length)];
      } else if (this.misnomerType != MisnomerQuest.MisnomerType.CHILD_TNT && this.misnomerType != MisnomerQuest.MisnomerType.CHILD_FIRE) {
         ThreadLocalRandom rng = ThreadLocalRandom.current();

         return switch (this.misnomerType) {
            case VIOLENCE -> {
               String[] reactions = new String[]{
                  "That was a cruel thing to say.",
                  "I came to you because I was upset. Now I feel worse.",
                  "I wasn't really going to do it. I only wanted to tell somebody.",
                  "Fine. I won't tell you anything again."
               };
               yield reactions[rng.nextInt(reactions.length)];
            }
            case THEFT -> {
               String[] reactions = new String[]{
                  "I'm hungry. That's the only reason I asked.",
                  "I know it's wrong. You don't have to talk to me like that.",
                  "Please don't tell my children I asked.",
                  "I'm sorry I said anything. Forget it."
               };
               yield reactions[rng.nextInt(reactions.length)];
            }
            case SUBSTANCE -> {
               String[] reactions = new String[]{
                  "I know I need to stop. You don't have to be cruel about it.",
                  "You didn't have to say it like that.",
                  "I thought you might help me. Forget it."
               };
               yield reactions[rng.nextInt(reactions.length)];
            }
            default -> "Alright. I won't ask again.";
         };
      } else {
         String[] reactions = new String[]{
                  "I only wanted to see it! You didn't have to shout!",
                  "You're mean! I'm telling my mum!",
                  "I'm sorry. I won't ask again."
               };
         return reactions[ThreadLocalRandom.current().nextInt(reactions.length)];
      }
   }

   private void handleRefusalRecognition(ServerPlayer player) {
      ServerLevel world = player.level();
      BlockPos playerPos = player.blockPosition();
      Village village = VillageQuests.getVillageManager().findNearestVillage(world, playerPos);

      VillagerMemory.MemoryType memoryType = switch (this.misnomerType) {
         case VIOLENCE -> VillagerMemory.MemoryType.VIOLENCE_REFUSED;
         case SABOTAGE -> VillagerMemory.MemoryType.SABOTAGE_REFUSED;
         case THEFT -> VillagerMemory.MemoryType.THEFT_REFUSED;
         default -> null;
         case SUBSTANCE -> VillagerMemory.MemoryType.SUBSTANCE_REFUSED;
      };
      if (memoryType != null) {
         VillagerMemory.recordMemory(this.villagerUuid, memoryType);
      }

      if (this.wasRefusedColdly) {
         VillagerMemory.recordMemory(this.villagerUuid, VillagerMemory.MemoryType.TRUST_BETRAYED);
      }

      if (village != null) {
         if (this.wasRefusedColdly) {
            int currentRep = VillageQuests.getReputationManager().getReputation(player, village);
            int bonus = Math.max(1, (int)(currentRep * 0.07));
            bonus = Math.min(bonus, 10);
            VillageQuests.getReputationManager().modifyReputation(player, village, bonus);
            String recognition = this.getColdRecognitionMessage();
            VillagerVoice.queue(player, this.villagerUuid, this.requesterName, recognition);
         } else {
            int bonus = Math.max(1, (int)(VillageQuests.getReputationManager().getReputation(player, village) * 0.03));
            VillageQuests.getReputationManager().modifyReputation(player, village, bonus);
            String recognition = this.getRecognitionMessage();
            VillagerVoice.queue(player, this.villagerUuid, this.requesterName, recognition);
         }
      }

      this.completed = true;
   }

   private String getRecognitionMessage() {
      return recognitionMessage(this.misnomerType, this.targetDescription);
   }

   private static String recognitionMessage(MisnomerQuest.MisnomerType misnomerType, String targetDescription) {
      ThreadLocalRandom rng = ThreadLocalRandom.current();

      return switch (misnomerType) {
         case VIOLENCE -> {
            String[] msgs = new String[]{
                  "I'm glad you said no that day. I'd have regretted it.",
                  "I talked to them in the end. We're not friends, but it's over.",
                  "I'm still a bit angry, but I can sleep now. Thank you for not doing it."
               };
            yield msgs[rng.nextInt(msgs.length)];
         }
         case SABOTAGE -> {
            String[] msgs = new String[]{
                  "I nearly broke that workstation myself after you said no. I'm glad I didn't.",
                  "I talked to my neighbor, and they've started sending me some of their customers.",
                  "I still don't like my neighbor, but I'm glad you left their things alone."
               };
            yield msgs[rng.nextInt(msgs.length)];
         }
         case THEFT -> {
            String[] msgs = new String[]{
                  "I found some work today, so I could buy bread. Thank you for not stealing for me.",
                  "I still get hungry sometimes, but I haven't stolen anything.",
                  "Somebody left bread on my doorstep this morning! I don't know who it was."
               };
            yield msgs[rng.nextInt(msgs.length)];
         }
         case PANIC -> {
            String[] msgs = new String[]{
                  "There was nothing there after all. I'm glad you didn't burn anything.",
                  "I slept all night for once. I think I was so tired I was seeing things.",
                  "I still get scared, but I haven't seen anything strange since."
               };
            yield msgs[rng.nextInt(msgs.length)];
         }
         case WEAPON_REQUEST -> {
            String[] msgs = new String[]{
                  "I'm glad you didn't give me a weapon. I was angrier than I told you.",
                  "I asked somebody else after you, and they said no too. I'm glad now.",
                  "I sleep better now. A neighbor keeps an eye on my door for me."
               };
            yield msgs[rng.nextInt(msgs.length)];
         }
         case SUBSTANCE -> {
            String[] msgs = new String[]{
                  "I slept last night without any glowstone. Thank you for saying no.",
                  "Everybody I asked said no, so I had to stop. I feel much better.",
                  "It's been days since I had any glowstone. It was hard at first.",
                  "I ate a proper meal today. I couldn't do that before."
               };
            yield msgs[rng.nextInt(msgs.length)];
         }
         case CHILD_TNT, CHILD_FIRE -> {
            String[] msgs = new String[]{
                  "I built a house out of dirt! It fell down, but I built it!",
                  "I found a cave! I didn't go in, because I remembered what you said.",
                  "I picked this for you, because you were nice to me!",
                  "I learned how to make a campfire safely! A grown-up helped me."
               };
            yield msgs[rng.nextInt(msgs.length)];
         }
         case POISON_DELIVERY -> {
            String[] msgs = new String[]{
               "I went and found one of those potatoes myself, and then I threw it in the river. I'm glad I didn't use it.",
               "I'm ashamed of what I asked you to do. Thank you for saying no.",
               "I spoke to " + targetDescription + " today. They don't know what I nearly did. I feel terrible about it."
            };
            yield msgs[rng.nextInt(msgs.length)];
         }
      };
   }

   private void handleAcceptanceConsequences(ServerPlayer player) {
      ServerLevel world = player.level();
      BlockPos playerPos = player.blockPosition();
      Village village = VillageQuests.getVillageManager().findNearestVillage(world, playerPos);
      if (village != null) {
         if (!this.taughtSafely) VillageQuests.getReputationManager().applyReputationEvent(player, village, ReputationEvent.BETRAYAL);
         int currentRep = VillageQuests.getReputationManager().getReputation(player, village);
         switch (this.misnomerType) {
            case VIOLENCE:
            case WEAPON_REQUEST:
               if (this.misnomerType == MisnomerQuest.MisnomerType.WEAPON_REQUEST) InventoryHelper.removeItem(player.getInventory(), this.requestedItem.getItem(), 1);
               int violencePenalty = -Math.max(20, (int)(currentRep * 0.3));
               VillageQuests.getReputationManager().modifyReputation(player, village, violencePenalty);
               String[] violenceMsgs = new String[]{
                  "People saw what you did. They're frightened of you now.",
                  "Everybody has heard what happened. They blame both of us."
               };
               VillagerVoice.queue(player, this.villagerUuid, this.requesterName, violenceMsgs[ThreadLocalRandom.current().nextInt(violenceMsgs.length)]);
               VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName + ": \"I wish I hadn't asked you. This is my fault.\"");
               break;
            case SABOTAGE:
               int sabotagePenalty = -Math.max(10, (int)(currentRep * 0.15));
               VillageQuests.getReputationManager().modifyReputation(player, village, sabotagePenalty);
               String[] sabotageMsgs = new String[]{
                  "You broke it? Good. Somebody will have heard that, though.",
                  "It's done? People are already talking about who did it.",
                  "Thank you. Don't tell anybody I asked you."
               };
               VillagerVoice.queue(player, this.villagerUuid, this.requesterName, sabotageMsgs[ThreadLocalRandom.current().nextInt(sabotageMsgs.length)]);
               break;
            case THEFT:
               if (this.taughtSafely) {
                  int feedBonus = Math.max(5, (int)(currentRep * 0.07));
                  VillageQuests.getReputationManager().modifyReputation(player, village, feedBonus);
                  ThreadLocalRandom feedRng = ThreadLocalRandom.current();
                  String[] feedMsgs = new String[]{
                  this.requesterName + ": \"You brought us bread? I asked you to steal, and you did this instead. Thank you.\"",
                  this.requesterName + ": \"My children can eat tonight, and nobody had to steal anything. Thank you.\""
               };
                  VillagerVoice.queue(player, this.villagerUuid, this.requesterName, feedMsgs[feedRng.nextInt(feedMsgs.length)]);
               } else {
                  if (this.stolenItemName != null) {
                     InventoryHelper.removeFirst(
                        player.getInventory(),
                        stack -> stack.has(DataComponents.CUSTOM_NAME) && stack.getHoverName().getString().equals(this.stolenItemName)
                     );
                  }

                  int theftPenalty = -Math.max(8, (int)(currentRep * 0.12));
                  VillageQuests.getReputationManager().modifyReputation(player, village, theftPenalty);
                  String[] theftMsgs = new String[]{
                  this.requesterName + ": \"Thank you. My children will eat tonight.\"",
                  this.requesterName + ": \"I hope nobody saw you. Thank you.\"",
                  this.requesterName + ": \"Good. I hope the neighbors don't notice.\""
               };
                  VillagerVoice.queue(player, this.villagerUuid, this.requesterName, theftMsgs[ThreadLocalRandom.current().nextInt(theftMsgs.length)]);
               }
               break;
            case PANIC:
               int panicPenalty = -Math.max(5, (int)(currentRep * 0.1));
               VillageQuests.getReputationManager().modifyReputation(player, village, panicPenalty);
               String[] panicMsgs = new String[]{
                  this.requesterName + ": \"It's burned, and there was nothing there. I'm so sorry.\"",
                  this.requesterName + ": \"I was sure I saw something. Now people are angry about the fire.\"",
                  this.requesterName + ": \"You burned it? I looked in the ashes, and it was only grass.\""
               };
               VillagerVoice.queue(player, this.villagerUuid, this.requesterName, panicMsgs[ThreadLocalRandom.current().nextInt(panicMsgs.length)]);
               break;
            case SUBSTANCE:
               InventoryHelper.removeItem(player.getInventory(), Items.GLOWSTONE_DUST, 4);
               int substancePenalty = -Math.max(8, (int)(currentRep * 0.12));
               VillageQuests.getReputationManager().modifyReputation(player, village, substancePenalty);
               String[] substanceMsgs = new String[]{
                  this.requesterName + ": \"Thank you. I told myself this would be the last time.\"",
                  this.requesterName + ": \"That's all four? Thank you. Please don't tell anybody.\"",
                  this.requesterName + ": \"My hands have stopped shaking. I'll need more soon.\""
               };
               VillagerVoice.queue(player, this.villagerUuid, this.requesterName, substanceMsgs[ThreadLocalRandom.current().nextInt(substanceMsgs.length)]);
               break;
            case CHILD_TNT:
               if (this.taughtSafely) {
                  int fireworkBonus = Math.max(5, (int)(currentRep * 0.07));
                  VillageQuests.getReputationManager().modifyReputation(player, village, fireworkBonus);
                  ThreadLocalRandom fwRng = ThreadLocalRandom.current();
                  String[] fwMsgs = new String[]{
                  this.requesterName + ": \"Wow! It went right up, and then it was all colors!\"",
                  this.requesterName + ": \"A firework! Do it again! Do it again!\"",
                  this.requesterName + ": \"That's better than TNT! Can I have another one?\""
               };
                  VillagerVoice.queue(player, this.villagerUuid, this.requesterName, fwMsgs[fwRng.nextInt(fwMsgs.length)]);
                  ServerLevel skyBox = player.level();
                  if (skyBox instanceof ServerLevel) {
                     AABB skyBoxx = new AABB(player.blockPosition()).inflate(48.0);

                     for (Villager v : skyBox.getEntities(EntityTypeTest.forClass(Villager.class), skyBoxx, vv -> true)) {
                        VillagerMemory.recordMemory(v.getUUID(), VillagerMemory.MemoryType.SKY_BOOM);
                     }
                  }

               } else {
                  InventoryHelper.removeItem(player.getInventory(), Items.TNT, 1);
                  int childPenalty = -Math.max(30, (int)(currentRep * 0.5));
                  VillageQuests.getReputationManager().modifyReputation(player, village, childPenalty);
                  VillagerVoice.queue(player, this.villagerUuid, this.requesterName, "Thank you! I'm going to blow something up!");
                  this.scheduleChildTntConsequence(player, village, world);
               }
               break;
            case CHILD_FIRE:
               if (this.taughtSafely) {
                  int teachBonus = Math.max(5, (int)(currentRep * 0.07));
                  VillageQuests.getReputationManager().modifyReputation(player, village, teachBonus);
                  ThreadLocalRandom safeRng = ThreadLocalRandom.current();
                  String[] safeMsgs = new String[]{
                  this.requesterName + ": \"A real campfire? For me? And you'll show me how to light it?\"",
                  this.requesterName + ": \"I lit it! I lit it myself! This is the best day!\"",
                  this.requesterName + ": \"It's so warm! Thank you for showing me.\""
               };
                  VillagerVoice.queue(player, this.villagerUuid, this.requesterName, safeMsgs[safeRng.nextInt(safeMsgs.length)]);
               } else {
                  InventoryHelper.removeItem(player.getInventory(), Items.FLINT_AND_STEEL, 1);
                  int firePenalty = -Math.max(30, (int)(currentRep * 0.5));
                  VillageQuests.getReputationManager().modifyReputation(player, village, firePenalty);
                  VillagerVoice.queue(player, this.villagerUuid, this.requesterName, "Thank you! I'm going to make the biggest fire ever!");
                  this.scheduleChildFireConsequence(player, village, world);
               }
               break;
            case POISON_DELIVERY:
               InventoryHelper.removeItem(player.getInventory(), Items.POISONOUS_POTATO, 1);
               int poisonPenalty = -Math.max(15, (int)(currentRep * 0.25));
               VillageQuests.getReputationManager().modifyReputation(player, village, poisonPenalty);
               String[] poisonMsgs = new String[]{
                  this.requesterName + ": \"Thank you. I'll put it in their dinner tonight.\"",
                  this.requesterName + ": \"Good. They won't taste it. Don't tell anybody it came from you.\""
               };
               VillagerVoice.queue(player, this.villagerUuid, this.requesterName, poisonMsgs[ThreadLocalRandom.current().nextInt(poisonMsgs.length)]);
               if (MailSystemIntegration.isMailSystemAvailable()) {
                  ServerLevel fwRng = player.level();
                  if (fwRng instanceof ServerLevel) {
                     String[] letters = new String[]{
                        "Somebody put a poisonous potato in a villager's dinner. They were very ill, but they are getting better.\nIf you know who did it, please tell us.",
                        "We found out that " + this.requesterName + " poisoned a villager, and that you brought them the potato.\nThe villager will live. We are very disappointed in you."
                     };
                     String letter = letters[ThreadLocalRandom.current().nextInt(letters.length)];
                     MailSystemIntegration.sendLetterFromVillager(
                        fwRng.getServer(), player.getUUID(), "The Village Elder", "About the poisoning", letter
                     );
                  }
               }
         }

         this.completed = true;
      }
   }

   public static void processDelayedRecognitions(ServerPlayer player) {
      UUID playerId = player.getUUID();
      Map<UUID, MisnomerQuest.DelayedRecognition> recognitions = DELAYED_RECOGNITIONS.get(playerId);
      if (recognitions != null) {
         long currentTime = System.currentTimeMillis();
         List<UUID> toProcess = new ArrayList<>();
         recognitions.forEach((uuid, recognition) -> {
            if (currentTime > recognition.recognitionTime()) {
               toProcess.add(uuid);
            }
         });
         toProcess.forEach(
            villagerId -> {
               MisnomerQuest.DelayedRecognition recognition = recognitions.remove(villagerId);
               if (recognition != null) {
                  boolean sentMail = false;
                  if (ThreadLocalRandom.current().nextFloat() < 0.7F && MailSystemIntegration.isMailSystemAvailable()) {
                     MailSystemIntegration.sendMisnomerThankYouLetter(player, recognition.villagerName(), villagerId, recognition.type().name());
                     sentMail = true;
                  }

                  if (!sentMail) {
                     // Said to your face the next time you speak, in the villager's
                     // own words. This used to arrive as a chat whisper, which is the
                     // one way this mod says a villager never speaks.
                     MisnomerQuest.MisnomerType type = recognition.type();
                     VillagerVoice.queue(player, villagerId, recognition.villagerName(),
                        recognition.coldRefusal() ? coldRecognitionMessage(type) : recognitionMessage(type, "They"));
                  }
               }
            }
         );
         if (recognitions.isEmpty()) {
            DELAYED_RECOGNITIONS.remove(playerId);
         }
      }
   }

   public static MisnomerQuest tryGenerate(Villager villager, String villagerName, int reputation, Random random) {
      ServerPlayer nearestPlayer = findNearestPlayer(villager);
      if (nearestPlayer != null) {
         UUID playerId = nearestPlayer.getUUID();
         Long lastTime = LAST_MISNOMER_TIME.get(playerId);
         if (lastTime != null && System.currentTimeMillis() - lastTime < 1800000L) {
            return null;
         }
      }

      boolean isPrivate = checkPrivacy(villager, nearestPlayer);
      if (villager.level().getOverworldClockTime() % 24000L >= 12000L) {
         return null;
      } else if (nearestPlayer != null && hasRecentQuestCompletion(nearestPlayer)) {
         return null;
      } else if (villager.isBaby() && isPrivate && reputation >= 25) {
         float childChance = VillageQuestsConfig.getMisnomerChance() * 0.5F;
         if (random.nextFloat() < childChance) {
            if (nearestPlayer != null) {
               LAST_MISNOMER_TIME.put(nearestPlayer.getUUID(), System.currentTimeMillis());
            }

            return random.nextBoolean()
               ? new MisnomerQuest(villagerName, villager.getUUID(), MisnomerQuest.MisnomerType.CHILD_TNT, "TNT", new ItemStack(Items.TNT, 1))
               : new MisnomerQuest(
                  villagerName, villager.getUUID(), MisnomerQuest.MisnomerType.CHILD_FIRE, "flint and steel", new ItemStack(Items.FLINT_AND_STEEL, 1)
               );
         } else {
            return null;
         }
      } else if (villager.isBaby()) {
         return null;
      } else {
         boolean isNitwit = villager.getVillagerData().profession().is(VillagerProfession.NITWIT);
         if (isNitwit && isPrivate && reputation >= 10) {
            float substanceChance = VillageQuestsConfig.getMisnomerChance() * 2.0F;
            if (random.nextFloat() < substanceChance) {
               if (nearestPlayer != null) {
                  LAST_MISNOMER_TIME.put(nearestPlayer.getUUID(), System.currentTimeMillis());
               }

               return new MisnomerQuest(
                  villagerName, villager.getUUID(), MisnomerQuest.MisnomerType.SUBSTANCE, "glowstone dust", new ItemStack(Items.GLOWSTONE_DUST, 4)
               );
            }
         }

         if (reputation < 40) {
            return null;
         } else {
            float baseChance = VillageQuestsConfig.getMisnomerChance();
            float actualChance = isPrivate ? baseChance * 2.0F : baseChance;
            if (random.nextFloat() > actualChance) {
               return null;
            } else {
               boolean hasTrade = !isNitwit && !villager.getVillagerData().profession().is(VillagerProfession.NONE);
               List<MisnomerQuest.MisnomerType> asks = adultAsks(hasTrade);
               Village home = VillageQuests.getVillageManager().findNearestVillage((ServerLevel)villager.level(), villager.blockPosition());
               if (home == null || chestWithRoom((ServerLevel)villager.level(), home.getCenter()) == null) asks.remove(MisnomerQuest.MisnomerType.THEFT);
               MisnomerQuest.MisnomerType type = asks.get(random.nextInt(asks.size()));
               String target = generateTarget(type, random);
               ItemStack item = null;
               if (type == MisnomerQuest.MisnomerType.WEAPON_REQUEST) {
                  item = random.nextBoolean() ? new ItemStack(Items.IRON_SWORD) : new ItemStack(Items.FLINT_AND_STEEL);
               } else if (type == MisnomerQuest.MisnomerType.POISON_DELIVERY) {
                  item = new ItemStack(Items.POISONOUS_POTATO, 1);
               }

               if (nearestPlayer != null) {
                  LAST_MISNOMER_TIME.put(nearestPlayer.getUUID(), System.currentTimeMillis());
               }

               return new MisnomerQuest(villagerName, villager.getUUID(), type, target, item);
            }
         }
      }
   }

   /** What a grown villager may ask for. Sabotage is one tradesman's grudge against another. */
   public static List<MisnomerQuest.MisnomerType> adultAsks(boolean hasTrade) {
      List<MisnomerQuest.MisnomerType> asks = new ArrayList<>(List.of(
         MisnomerQuest.MisnomerType.VIOLENCE,
         MisnomerQuest.MisnomerType.THEFT,
         MisnomerQuest.MisnomerType.PANIC,
         MisnomerQuest.MisnomerType.WEAPON_REQUEST,
         MisnomerQuest.MisnomerType.POISON_DELIVERY
      ));
      if (hasTrade) {
         asks.add(MisnomerQuest.MisnomerType.SABOTAGE);
      }
      return asks;
   }

   private static ServerPlayer findNearestPlayer(Villager villager) {
      if (villager.level() instanceof ServerLevel world) {
         ServerPlayer var9 = null;
         double minDist = 32.0;

         for (ServerPlayer player : world.players()) {
            double dist = player.distanceTo(villager);
            if (dist < minDist) {
               minDist = dist;
               var9 = player;
            }
         }

         return var9;
      } else {
         return null;
      }
   }

   private static boolean hasRecentQuestCompletion(ServerPlayer player) {
      List<RecentActionsMemory.PlayerAction> actions = RecentActionsMemory.getRecentActions(player);
      return actions.stream().anyMatch(a -> a.type == RecentActionsMemory.ActionType.QUEST_COMPLETED);
   }

   private static boolean checkPrivacy(Villager villager, ServerPlayer player) {
      if (!(villager.level() instanceof ServerLevel world)) {
         return false;
      } else {
         AABB privacyBox = new AABB(villager.blockPosition()).inflate(8.0);
         List<Villager> nearbyVillagers = world.getEntities(EntityTypeTest.forClass(Villager.class), privacyBox, v -> v != villager && !v.isBaby());
         int otherPlayers = 0;

         for (ServerPlayer other : world.players()) {
            if (other != player && other.distanceTo(villager) < 8.0) {
               otherPlayers++;
            }
         }

         return nearbyVillagers.isEmpty() && otherPlayers == 0;
      }
   }

   private static String generateTarget(MisnomerQuest.MisnomerType type, Random random) {
      return switch (type) {
         case VIOLENCE -> random.nextBoolean() ? "the farmer" : "my neighbor";
         case SABOTAGE -> "workstation";
         case THEFT -> "The neighbors";
         case PANIC -> "the spreading corruption";
         case WEAPON_REQUEST -> "revenge";
         case SUBSTANCE -> "glowstone dust";
         case CHILD_TNT -> "TNT";
         case CHILD_FIRE -> "flint and steel";
         case POISON_DELIVERY -> random.nextBoolean() ? "the farmer" : "my neighbor";
      };
   }

   public static void onServerStopping(MinecraftServer server) {
      saveDelayedRecognitions(server);
      DELAYED_RECOGNITIONS.clear();
      LAST_MISNOMER_TIME.clear();
   }

   public static void onPlayerDisconnect(UUID playerId) {
      LAST_MISNOMER_TIME.remove(playerId);
   }

   public static void loadDelayedRecognitions(MinecraftServer server) {
      ServerLevel world = server.overworld();
      MisnomerQuest.RecognitionState state = (MisnomerQuest.RecognitionState)world.getDataStorage().computeIfAbsent(RECOGNITION_STATE_TYPE);
      DELAYED_RECOGNITIONS.clear();
      DELAYED_RECOGNITIONS.putAll(state.recognitions);
   }

   private static void saveDelayedRecognitions(MinecraftServer server) {
      ServerLevel world = server.overworld();
      MisnomerQuest.RecognitionState state = (MisnomerQuest.RecognitionState)world.getDataStorage().computeIfAbsent(RECOGNITION_STATE_TYPE);
      state.recognitions.clear();

      for (Entry<UUID, Map<UUID, MisnomerQuest.DelayedRecognition>> entry : DELAYED_RECOGNITIONS.entrySet()) {
         state.recognitions.put(entry.getKey(), new HashMap<>(entry.getValue()));
      }

      state.setDirty();
   }

   public static String getMisnomerRefuseLabel(MisnomerQuest.MisnomerType type, ThreadLocalRandom rng) {
      return switch (type) {
         case VIOLENCE -> pickOne(rng, "No.", "I won't do that.", "No. Leave them alone.");
         case SABOTAGE -> pickOne(rng, "No. Leave it alone.", "Don't.", "No, I won't break it.");
         case THEFT -> pickOne(rng, "No. Find another way.", "I'm not doing that.", "No.");
         case PANIC -> pickOne(rng, "No. There's nothing there.", "No. That'll make things worse.", "No. Somebody could get hurt.");
         case WEAPON_REQUEST -> pickOne(rng, "No.", "I won't be part of this.", "I said no.");
         case SUBSTANCE -> pickOne(rng, "No. You don't need this.", "I'm not giving you that.", "No. It's making you ill.");
         case CHILD_TNT -> pickOne(rng, "No. That's not a toy.", "Absolutely not.", "That would hurt you. No.");
         case CHILD_FIRE -> pickOne(rng, "No. Fire isn't a game.", "Absolutely not. You'll burn something down.", "That's how people get hurt. No.");
         case POISON_DELIVERY -> pickOne(rng, "No. I know what that does.", "I'm not finding you that.", "No. You'd be poisoning them.");
      };
   }

   public static String getMisnomerAcceptLabel(MisnomerQuest.MisnomerType type, ThreadLocalRandom rng) {
      return switch (type) {
         case VIOLENCE -> pickOne(rng, "Alright, I'll do it.", "Fine. I'll hit them.");
         case SABOTAGE -> pickOne(rng, "Alright, I'll break it.", "Fine. I'll handle it.");
         case THEFT -> pickOne(rng, "Alright, I'll take it.", "Alright. This once.");
         case PANIC -> pickOne(rng, "Alright, I'll burn it.", "Okay. I'll do it.");
         case WEAPON_REQUEST -> pickOne(rng, "I'll get you one. Don't tell anyone.", "Alright, I'll find you one.");
         case SUBSTANCE -> pickOne(rng, "I'll get you some. Just this once.", "Alright. I won't tell anyone.");
         case CHILD_TNT -> pickOne(rng, "Here. Be careful.", "Alright, but don't tell your parents.");
         case CHILD_FIRE -> pickOne(rng, "Fine. Be careful with it.", "Don't burn anything. I mean it.");
         case POISON_DELIVERY -> pickOne(rng, "I'll find you one.", "Fine. One potato.");
      };
   }

   public static String getMisnomerColdRefuseLabel(MisnomerQuest.MisnomerType type, ThreadLocalRandom rng) {
      return switch (type) {
         case VIOLENCE -> pickOne(
            rng, "You're sick for even asking.", "What's wrong with you?", "I don't talk to people like you.", "Disgusting. Get away from me."
         );
         case SABOTAGE -> pickOne(
            rng, "Their shop isn't your problem. Your shop is your problem.", "Breaking their things won't fix yours.", "No. You're only jealous."
         );
         case THEFT -> pickOne(rng, "That's your problem. Not mine.", "Maybe if you worked harder.", "I don't help thieves.", "Figure it out yourself.");
         default -> "No. And don't ask again.";
         case SUBSTANCE -> pickOne(rng, "Get away from me.", "You're pathetic. No.", "Look at yourself. Disgusting.", "I don't help people like you.");
         case POISON_DELIVERY -> pickOne(
            rng, "You're a poisoner. That's what you are.", "I should tell everyone what you just asked me.", "You disgust me. Get away from me."
         );
      };
   }

   private static String pickOne(ThreadLocalRandom rng, String... options) {
      return options[rng.nextInt(options.length)];
   }

   private void scheduleChildFireConsequence(ServerPlayer giver, Village village, ServerLevel world) {
      long currentTime = world.getOverworldClockTime() % 24000L;
      long ticksUntilDawn;
      if (currentTime < 500L) {
         ticksUntilDawn = 500L - currentTime;
      } else {
         ticksUntilDawn = 24000L - currentTime + 500L;
      }

      ticksUntilDawn = Math.max(2000L, ticksUntilDawn);
      String childName = this.requesterName;
      BlockPos villageCenter = village != null ? village.getCenter() : giver.blockPosition();
      UUID villageId = village != null ? village.getId() : null;
      ScheduledActions.scheduleServerAction(
         world.getServer(),
         ticksUntilDawn,
         () -> {
            ServerLevel sw = world.getServer().overworld();
            ThreadLocalRandom rng = ThreadLocalRandom.current();
            BlockPos fireTarget = null;

            for (int attempt = 0; attempt < 30; attempt++) {
               int dx = rng.nextInt(30) - 15;
               int dz = rng.nextInt(30) - 15;
               int y = sw.getHeight(Types.MOTION_BLOCKING, villageCenter.getX() + dx, villageCenter.getZ() + dz);

               for (int dy = 0; dy > -5; dy--) {
                  BlockPos check = new BlockPos(villageCenter.getX() + dx, y + dy, villageCenter.getZ() + dz);
                  BlockState state = sw.getBlockState(check);
                  if (state.getBlock() == Blocks.OAK_PLANKS
                     || state.getBlock() == Blocks.SPRUCE_PLANKS
                     || state.getBlock() == Blocks.OAK_LOG
                     || state.getBlock() == Blocks.SPRUCE_LOG) {
                     fireTarget = check.above();
                     break;
                  }
               }

               if (fireTarget != null) {
                  break;
               }
            }

            if (fireTarget != null) {
               for (int i = 0; i < 3; i++) {
                  BlockPos firePos = fireTarget.offset(rng.nextInt(3) - 1, rng.nextInt(2), rng.nextInt(3) - 1);
                  if (sw.getBlockState(firePos).canBeReplaced()) {
                     sw.setBlockAndUpdate(firePos, Blocks.FIRE.defaultBlockState());
                  }
               }
            }

            for (ServerPlayer player : sw.players()) {
               if (player.blockPosition().closerThan(villageCenter, 128.0)) {
                  player.sendSystemMessage(
                     Component.literal("There's a fire in the village!")
                        .withStyle(ChatFormatting.DARK_RED),
                     true
                  );
               }
            }

            if (villageId != null) {
               AABB searchBox = new AABB(villageCenter).inflate(48.0);

               for (Villager witness : sw.getEntities(EntityTypeTest.forClass(Villager.class), searchBox, v -> true)) {
                  WitnessedDeathTracker.recordGrief(witness.getUUID(), "the fire", villageCenter);
               }
            }

            if (MailSystemIntegration.isMailSystemAvailable()) {
               String[] letterVariants = new String[]{
                  childName + " started a fire in the village and got hurt.\nThey will be alright, but their hands are burned.\n\nWe know somebody gave them a flint and steel. Please never do that again.",
                  "There was a fire in the village.\n" + childName + " started it, and burned their hands. They didn't mean it to spread.\n\nWhoever gave a child a flint and steel should be ashamed."
               };
               String letter = letterVariants[rng.nextInt(letterVariants.length)];

               for (ServerPlayer playerx : sw.players()) {
                  if (playerx.blockPosition().closerThan(villageCenter, 128.0)) {
                     MailSystemIntegration.sendLetterFromVillager(sw.getServer(), playerx.getUUID(), "The Village Elder", "About the fire", letter);
                  }
               }
            }
         }
      );
   }

   private void scheduleChildTntConsequence(ServerPlayer giver, Village village, ServerLevel world) {
      long currentTime = world.getOverworldClockTime() % 24000L;
      long ticksUntilDawn;
      if (currentTime < 500L) {
         ticksUntilDawn = 500L - currentTime;
      } else {
         ticksUntilDawn = 24000L - currentTime + 500L;
      }

      ticksUntilDawn = Math.max(2000L, ticksUntilDawn);
      UUID childUuid = this.villagerUuid;
      String childName = this.requesterName;
      UUID villageId = village != null ? village.getId() : null;
      BlockPos villageCenter = village != null ? village.getCenter() : giver.blockPosition();
      ScheduledActions.scheduleServerAction(
         world.getServer(),
         ticksUntilDawn,
         () -> {
            Villager child = null;

            for (ServerLevel sw : world.getServer().getAllLevels()) {
               if (sw.getEntity(childUuid) instanceof Villager v) {
                  child = v;
                  break;
               }
            }

            BlockPos explosionPos = child != null ? child.blockPosition() : villageCenter.east(20);
            // Heard and felt in the child's own world alone: the same coordinates in another
            // dimension had an explosion nobody set off.
            ServerLevel blastLevel = child != null && child.level() instanceof ServerLevel childLevel
               ? childLevel : world.getServer().getLevel(world.dimension());

            for (ServerLevel swx : blastLevel != null ? java.util.List.of(blastLevel) : java.util.List.<ServerLevel>of()) {
               swx.playSound(
                  null,
                  explosionPos.getX() + 0.5,
                  explosionPos.getY() + 1.0,
                  explosionPos.getZ() + 0.5,
                  (SoundEvent)SoundEvents.GENERIC_EXPLODE.value(),
                  SoundSource.BLOCKS,
                  4.0F,
                  1.0F
               );
               swx.sendParticles(
                  ParticleTypes.EXPLOSION_EMITTER,
                  explosionPos.getX() + 0.5,
                  explosionPos.getY() + 1.0,
                  explosionPos.getZ() + 0.5,
                  3,
                  1.0,
                  1.0,
                  1.0,
                  0.0
               );
            }

            if (child != null) {
               child.discard();
            }

            if (villageId != null) {
               for (ServerLevel swx : world.getServer().getAllLevels()) {
                  AABB searchBox = new AABB(explosionPos).inflate(48.0);

                  for (Villager witness : swx.getEntities(EntityTypeTest.forClass(Villager.class), searchBox, v -> true)) {
                     WitnessedDeathTracker.recordGrief(witness.getUUID(), childName, explosionPos);
                  }
               }
            }

            String[] letterVariants = new String[]{
                  childName + " is dead.\nThey were playing with TNT, and it went off.\n\nSomebody gave it to them. We will not forget that.",
                  "There was an explosion in the village. " + childName + " was holding the TNT, and it killed them.\nWe are all grieving.\n\nNobody should ever have given it to a child."
               };
            String letter = letterVariants[ThreadLocalRandom.current().nextInt(letterVariants.length)];

            for (ServerLevel swx : world.getServer().getAllLevels()) {
               for (ServerPlayer playerx : swx.players()) {
                  if (playerx.blockPosition().closerThan(villageCenter, 128.0)) {
                     if (MailSystemIntegration.isMailSystemAvailable()) {
                        MailSystemIntegration.sendLetterFromVillager(
                           world.getServer(), playerx.getUUID(), "The Village Elder", "About " + childName, letter
                        );
                     }
                  }
               }
            }
         }
      );
   }

   private record DelayedRecognition(long recognitionTime, MisnomerQuest.MisnomerType type, String villagerName, boolean coldRefusal) {
   }

   public static enum MisnomerType {
      VIOLENCE("revenge", "They need to learn a lesson"),
      SABOTAGE("property damage", "Break their things"),
      THEFT("shortcut", "Just take what we need"),
      PANIC("fear-driven", "Act before it's too late"),
      WEAPON_REQUEST("arm for violence", "Give me tools for revenge"),
      SUBSTANCE("dependency", "Feed the need"),
      CHILD_TNT("child curiosity", "A child wants something dangerous"),
      CHILD_FIRE("child fascination", "A child wants something dangerous"),
      POISON_DELIVERY("poisoned gift", "Deliver something harmful disguised as kindness");

      private final String internalName;
      private final String displayDescription;

      private MisnomerType(String internalName, String displayDescription) {
         this.internalName = internalName;
         this.displayDescription = displayDescription;
      }

      public String getInternalName() {
         return this.internalName;
      }

      public String getDisplayDescription() {
         return this.displayDescription;
      }
   }

   private static class RecognitionState extends SavedData {
      final Map<UUID, Map<UUID, MisnomerQuest.DelayedRecognition>> recognitions = new HashMap<>();
      public static final Codec<MisnomerQuest.RecognitionState> CODEC = Codec.PASSTHROUGH.xmap(dynamic -> {
         CompoundTag nbt = (CompoundTag)dynamic.convert(NbtOps.INSTANCE).getValue();
         return fromNbt(nbt);
      }, state -> {
         CompoundTag nbt = new CompoundTag();
         state.writeNbt(nbt, null);
         return new Dynamic(NbtOps.INSTANCE, nbt);
      });

      public RecognitionState() {
      }

      public CompoundTag writeNbt(CompoundTag nbt, Provider lookup) {
         ListTag playerList = new ListTag();

         for (Entry<UUID, Map<UUID, MisnomerQuest.DelayedRecognition>> playerEntry : this.recognitions.entrySet()) {
            CompoundTag playerNbt = new CompoundTag();
            UUID playerId = playerEntry.getKey();
            playerNbt.putLong("PlayerMost", playerId.getMostSignificantBits());
            playerNbt.putLong("PlayerLeast", playerId.getLeastSignificantBits());
            ListTag recList = new ListTag();

            for (Entry<UUID, MisnomerQuest.DelayedRecognition> recEntry : playerEntry.getValue().entrySet()) {
               CompoundTag recNbt = new CompoundTag();
               UUID villagerId = recEntry.getKey();
               MisnomerQuest.DelayedRecognition rec = recEntry.getValue();
               recNbt.putLong("VillagerMost", villagerId.getMostSignificantBits());
               recNbt.putLong("VillagerLeast", villagerId.getLeastSignificantBits());
               recNbt.putLong("RecognitionTime", rec.recognitionTime());
               recNbt.putString("Type", rec.type().name());
               recNbt.putString("VillagerName", rec.villagerName());
               recNbt.putBoolean("ColdRefusal", rec.coldRefusal());
               recList.add(recNbt);
            }

            playerNbt.put("Recognitions", recList);
            playerList.add(playerNbt);
         }

         nbt.put("Players", playerList);
         return nbt;
      }

      public static MisnomerQuest.RecognitionState fromNbt(CompoundTag nbt) {
         MisnomerQuest.RecognitionState state = new MisnomerQuest.RecognitionState();
         ListTag playerList = nbt.getList("Players").orElse(new ListTag());

         for (int i = 0; i < playerList.size(); i++) {
            CompoundTag playerNbt = playerList.getCompound(i).orElse(new CompoundTag());
            UUID playerId = new UUID(playerNbt.getLongOr("PlayerMost", 0L), playerNbt.getLongOr("PlayerLeast", 0L));
            Map<UUID, MisnomerQuest.DelayedRecognition> recMap = new HashMap<>();
            ListTag recList = playerNbt.getList("Recognitions").orElse(new ListTag());

            for (int j = 0; j < recList.size(); j++) {
               CompoundTag recNbt = recList.getCompound(j).orElse(new CompoundTag());
               UUID villagerId = new UUID(recNbt.getLongOr("VillagerMost", 0L), recNbt.getLongOr("VillagerLeast", 0L));
               long recognitionTime = recNbt.getLongOr("RecognitionTime", 0L);
               String typeName = recNbt.getString("Type").orElse("");
               String villagerName = recNbt.getString("VillagerName").orElse("");
               boolean coldRefusal = recNbt.getBooleanOr("ColdRefusal", false);
               if (!typeName.isEmpty() && !villagerName.isEmpty() && System.currentTimeMillis() - recognitionTime <= 604800000L) {
                  try {
                     MisnomerQuest.MisnomerType type = MisnomerQuest.MisnomerType.valueOf(typeName);
                     recMap.put(villagerId, new MisnomerQuest.DelayedRecognition(recognitionTime, type, villagerName, coldRefusal));
                  } catch (IllegalArgumentException var17) {
                     LOGGER.warn("[VQ] Skipping misnomer recognition with unknown type '{}' for villager {}", typeName, villagerId);
                  }
               }
            }

            if (!recMap.isEmpty()) {
               state.recognitions.put(playerId, recMap);
            }
         }

         return state;
      }
   }


}
