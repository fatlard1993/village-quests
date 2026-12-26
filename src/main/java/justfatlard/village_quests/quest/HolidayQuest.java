package justfatlard.village_quests.quest;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import java.util.Set;
import java.util.HashSet;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.animal.feline.CatVariants;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.reputation.ReputationEvent;
import justfatlard.village_quests.util.InventoryHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import justfatlard.village_quests.util.VillagerVoice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.equine.SkeletonHorse;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.animal.squid.Squid;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;

public class HolidayQuest {
   private static final MonthDay CHRISTMAS_START = MonthDay.of(12, 20);
   private static final MonthDay CHRISTMAS_END = MonthDay.of(1, 2);
   private static final MonthDay HALLOWEEN_START = MonthDay.of(10, 25);
   private static final MonthDay HALLOWEEN_END = MonthDay.of(11, 2);

   public static boolean isChristmasSeason() {
      MonthDay today = MonthDay.now();
      return today.compareTo(CHRISTMAS_START) >= 0 || today.compareTo(CHRISTMAS_END) <= 0;
   }

   public static boolean isHalloweenSeason() {
      MonthDay today = MonthDay.now();
      return today.compareTo(HALLOWEEN_START) >= 0 && today.compareTo(HALLOWEEN_END) <= 0;
   }

   public static boolean isZucchiniDay() {
      MonthDay today = MonthDay.now();
      return today.equals(MonthDay.of(8, 8));
   }

   public static boolean isAprilFools() {
      return MonthDay.now().equals(MonthDay.of(4, 1));
   }

   public static boolean isJebBirthday() {
      return MonthDay.now().equals(MonthDay.of(5, 18));
   }

   public static boolean isArborDay() {
      LocalDate today = LocalDate.now();
      if (today.getMonthValue() != 4) {
         return false;
      } else {
         LocalDate lastDay = LocalDate.of(today.getYear(), 4, 30);

         while (lastDay.getDayOfWeek() != DayOfWeek.FRIDAY) {
            lastDay = lastDay.minusDays(1L);
         }

         return today.equals(lastDay);
      }
   }

   public static boolean isFridayThe13th() {
      LocalDate today = LocalDate.now();
      return today.getDayOfMonth() == 13 && today.getDayOfWeek() == DayOfWeek.FRIDAY;
   }

   public static VillagerQuest tryGenerate(Villager villager, String villagerName, int reputation, Random random) {
      if (villager.level() instanceof ServerLevel world) {
         Village village = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
         if (village == null) {
            return null;
         } else if (random.nextDouble() > 0.2) {
            return null;
         } else if (isChristmasSeason()) {
            return random.nextBoolean()
               ? createSecretGiftQuest(villager, villagerName, world, village, random)
               : createWarmTheStrangerQuest(villagerName, villager.getUUID(), village);
         } else if (isHalloweenSeason()) {
            float roll = random.nextFloat();
            if (roll < 0.35F) {
               return createPumpkinMysteryQuest(villagerName, villager.getUUID(), village, world, random);
            } else {
               return roll < 0.65F
                  ? createHeadlessRiderQuest(villagerName, villager.getUUID(), village, world)
                  : createScareQuestQuest(villagerName, villager.getUUID());
            }
         } else if (isJebBirthday()) {
            return createJebSheepQuest(villagerName, villager.getUUID(), village, world);
         } else if (isAprilFools()) {
            float roll = random.nextFloat();
            if (roll < 0.33F) {
               return createJebSheepQuest(villagerName, villager.getUUID(), village, world);
            } else {
               return roll < 0.66F
                  ? createDinnerboneQuest(villagerName, villager.getUUID(), village, world)
                  : createToastBunnyQuest(villagerName, villager.getUUID(), village, world);
            }
         } else if (isArborDay()) {
            return createArborDayQuest(villagerName, villager.getUUID(), village, world);
         } else if (isZucchiniDay()) {
            return createZucchiniQuest(villager, villagerName, world, village, random);
         } else if (isFridayThe13th()) {
            float roll = random.nextFloat();
            if (roll < 0.33F) {
               return createBlackCatQuest(villagerName, villager.getUUID(), village, world);
            } else {
               return roll < 0.66F
                  ? createSquidInvasionQuest(villagerName, villager.getUUID(), village, world)
                  : createScareQuestQuest(villagerName, villager.getUUID());
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private static VillagerQuest createSecretGiftQuest(Villager villager, String villagerName, ServerLevel world, Village village, Random random) {
      Villager target = findNearbyTarget(world, villager);
      if (target == null) {
         return null;
      } else {
         String targetName = VillageQuests.getNameManager().getName(target);
         net.minecraft.resources.Identifier _hqKey = BuiltInRegistries.VILLAGER_PROFESSION.getKey((VillagerProfession)target.getVillagerData().profession().value());
         String targetProf = _hqKey != null ? _hqKey.getPath() : "none";
         Item giftItem;
         String giftName;
         switch (targetProf) {
            case "farmer":
               giftItem = Items.DIAMOND_HOE;
               giftName = "A Good Hoe";
               break;
            case "librarian":
               giftItem = Items.BOOK;
               giftName = "Blank Pages (for new stories)";
               break;
            case "cleric":
               giftItem = Items.BREWING_STAND;
               giftName = "For the Work You Do";
               break;
            case "fisherman":
               giftItem = Items.FISHING_ROD;
               giftName = "Tight Lines";
               break;
            case "butcher":
               giftItem = Items.GOLDEN_APPLE;
               giftName = "Something Sweet for Once";
               break;
            case "shepherd":
               giftItem = Items.SHEARS;
               giftName = "Sharp Ones This Time";
               break;
            case "mason":
               giftItem = Items.DIAMOND_PICKAXE;
               giftName = "For the Foundation";
               break;
            default:
               giftItem = Items.CAKE;
               giftName = "From a Friend";
         }

         return new HolidayQuest.SecretGiftQuest(
            villagerName, villager.getUUID(), targetName, target.getUUID(), giftItem, giftName
         );
      }
   }

   private static VillagerQuest createWarmTheStrangerQuest(String villagerName, UUID villagerUuid, Village village) {
      return new HolidayQuest.WarmTheStrangerQuest(villagerName, villagerUuid, village.getCenter());
   }

   private static VillagerQuest createPumpkinMysteryQuest(String villagerName, UUID villagerUuid, Village village, ServerLevel world, Random random) {
      BlockPos center = village.getCenter();

      for (int i = 0; i < 4; i++) {
         int dx = random.nextInt(40) - 20;
         int dz = random.nextInt(40) - 20;
         int y = world.getHeight(Types.MOTION_BLOCKING, center.getX() + dx, center.getZ() + dz);
         BlockPos pos = new BlockPos(center.getX() + dx, y, center.getZ() + dz);
         if (world.getBlockState(pos.below()).getBlock().toString().contains("fence")) {
            world.setBlockAndUpdate(pos, Blocks.JACK_O_LANTERN.defaultBlockState());
         } else if (world.getBlockState(pos).canBeReplaced()) {
            world.setBlockAndUpdate(pos, Blocks.JACK_O_LANTERN.defaultBlockState());
         }
      }

      return new HolidayQuest.PumpkinMysteryQuest(villagerName, villagerUuid, village.getCenter());
   }

   private static VillagerQuest createHeadlessRiderQuest(String villagerName, UUID villagerUuid, Village village, ServerLevel world) {
      return new HolidayQuest.HeadlessRiderQuest(villagerName, villagerUuid, village.getCenter());
   }

   private static VillagerQuest createJebSheepQuest(String villagerName, UUID villagerUuid, Village village, ServerLevel world) {
      BlockPos center = village.getCenter();
      ThreadLocalRandom rng = ThreadLocalRandom.current();
      BlockPos rooftopPos = center;
      int maxY = center.getY();

      for (int attempt = 0; attempt < 20; attempt++) {
         int dx = rng.nextInt(30) - 15;
         int dz = rng.nextInt(30) - 15;
         int surfaceY = world.getHeight(Types.MOTION_BLOCKING, center.getX() + dx, center.getZ() + dz);
         if (surfaceY > center.getY() + 3 && surfaceY > maxY) {
            maxY = surfaceY;
            rooftopPos = new BlockPos(center.getX() + dx, surfaceY, center.getZ() + dz);
         }
      }

      if (rooftopPos == center) return null;
      BlockPos roof = rooftopPos;
      Supplier<UUID> arrival = () -> {
         Sheep sheep = (Sheep)EntityTypes.SHEEP.create(world, EntitySpawnReason.MOB_SUMMONED);
         if (sheep != null) {
            sheep.snapTo(
               roof.getX() + 0.5, (double)roof.getY(), roof.getZ() + 0.5, world.getRandom().nextFloat() * 360.0F, 0.0F
            );
            sheep.setCustomName(Component.literal("jeb_"));
            sheep.setCustomNameVisible(false);
            sheep.setPersistenceRequired();
            world.addFreshEntity(sheep);
            return sheep.getUUID();
         }
         return null;
      };

      return new HolidayQuest.JebSheepQuest(villagerName, villagerUuid, arrival, village.getCenter());
   }

   private static VillagerQuest createDinnerboneQuest(String villagerName, UUID villagerUuid, Village village, ServerLevel world) {
      BlockPos center = village.getCenter();
      BlockPos spawnPos = MobEventQuest.findSafeSpawnPos(world, center, 5, 20);
      ThreadLocalRandom rng = ThreadLocalRandom.current();
      EntityType<?> animalType = rng.nextBoolean() ? EntityTypes.COW : EntityTypes.PIG;
      String animalWord = animalType == EntityTypes.COW ? "cow" : "pig";
      Supplier<UUID> arrival = () -> {
         Entity animal = animalType.create(world, EntitySpawnReason.MOB_SUMMONED);
         if (animal != null) {
            animal.snapTo(
               spawnPos.getX() + 0.5, (double)spawnPos.getY(), spawnPos.getZ() + 0.5, world.getRandom().nextFloat() * 360.0F, 0.0F
            );
            animal.setCustomName(Component.literal(rng.nextBoolean() ? "Dinnerbone" : "Grumm"));
            animal.setCustomNameVisible(true);
            if (animal instanceof Mob mob) {
               mob.setPersistenceRequired();
            }
   
            world.addFreshEntity(animal);
            return animal.getUUID();
         }
         return null;
      };

      return new HolidayQuest.DinnerboneQuest(villagerName, villagerUuid, arrival, animalWord);
   }

   private static VillagerQuest createToastBunnyQuest(String villagerName, UUID villagerUuid, Village village, ServerLevel world) {
      BlockPos center = village.getCenter();
      Supplier<UUID> arrival = () -> {
         BlockPos spawnPos = MobEventQuest.findSafeSpawnPos(world, center, 5, 20);
         Rabbit rabbit = (Rabbit)EntityTypes.RABBIT.create(world, EntitySpawnReason.MOB_SUMMONED);
         if (rabbit != null) {
            rabbit.snapTo(
               spawnPos.getX() + 0.5, (double)spawnPos.getY(), spawnPos.getZ() + 0.5, world.getRandom().nextFloat() * 360.0F, 0.0F
            );
            rabbit.setCustomName(Component.literal("Toast"));
            rabbit.setCustomNameVisible(true);
            rabbit.setPersistenceRequired();
            world.addFreshEntity(rabbit);
            return rabbit.getUUID();
         }
         return null;
      };

      return new HolidayQuest.ToastBunnyQuest(villagerName, villagerUuid, arrival);
   }

   private static VillagerQuest createArborDayQuest(String villagerName, UUID villagerUuid, Village village, ServerLevel world) {
      return new HolidayQuest.ArborDayQuest(villagerName, villagerUuid, village.getCenter());
   }

   private static VillagerQuest createZucchiniQuest(Villager villager, String villagerName, ServerLevel world, Village village, Random random) {
      ServerPlayer nearestPlayer = null;
      double minDist = 32.0;

      for (ServerPlayer p : world.players()) {
         double dist = p.distanceTo(villager);
         if (dist < minDist) {
            minDist = dist;
            nearestPlayer = p;
         }
      }

      if (nearestPlayer == null) {
         return null;
      } else if (VillageQuests.getPlotManager() == null) {
         return null;
      } else if (!VillageQuests.getPlotManager().ownsPlotInVillage(world, nearestPlayer.getUUID(), village)) {
         return null;
      } else {
         Villager target = findNearbyTarget(world, villager);
         if (target == null) {
            return null;
         } else {
            String targetName = VillageQuests.getNameManager().getName(target);
            return new HolidayQuest.ZucchiniQuest(villagerName, villager.getUUID(), targetName, target.getUUID());
         }
      }
   }

   private static VillagerQuest createBlackCatQuest(String villagerName, UUID villagerUuid, Village village, ServerLevel world) {
      BlockPos center = village.getCenter();
      ThreadLocalRandom rng = ThreadLocalRandom.current();
      Supplier<UUID> arrival = () -> {
         BlockPos spawnPos = MobEventQuest.findSafeSpawnPos(world, center, 5, 30);
         Cat cat = (Cat)EntityTypes.CAT.create(world, EntitySpawnReason.MOB_SUMMONED);
         if (cat != null) {
            cat.snapTo(
               spawnPos.getX() + 0.5, (double)spawnPos.getY(), spawnPos.getZ() + 0.5, world.getRandom().nextFloat() * 360.0F, 0.0F
            );
            world.registryAccess().lookupOrThrow(Registries.CAT_VARIANT).get(CatVariants.ALL_BLACK)
               .ifPresent(black -> cat.setComponent(DataComponents.CAT_VARIANT, black));
            cat.setCustomName(Component.literal("The Black Cat"));
            cat.setCustomNameVisible(false);
            cat.setPersistenceRequired();
            world.addFreshEntity(cat);
            return cat.getUUID();
         }
         return null;
      };

      return new HolidayQuest.BlackCatQuest(villagerName, villagerUuid, arrival, center);
   }

   private static VillagerQuest createSquidInvasionQuest(String villagerName, UUID villagerUuid, Village village, ServerLevel world) {
      BlockPos center = village.getCenter();
      ThreadLocalRandom rng = ThreadLocalRandom.current();
      int count = 10 + rng.nextInt(11);
      String[] squidNames = new String[]{
         "Gerald",
         "Inky",
         "The Professor",
         "Sir Squish",
         "Noodles",
         "Wet Steve",
         "Mr. Tentacles",
         "Karen",
         "Squilliam",
         "The Chosen One",
         "Dave",
         "Squishy McSquidface",
         "Calamari",
         "Jeff",
         "The Witness",
         "Blorp",
         "Chairman Squid",
         "Lieutenant Flop",
         "Reginald",
         "The Uninvited"
      };
      List<BlockPos> waterPositions = Spots.water(world, center, 40);

      if (waterPositions.isEmpty()) {
         return null;
      } else {
         Supplier<List<UUID>> arrival = () -> {
         List<UUID> squidUuids = new ArrayList<>();

         for (int i = 0; i < count; i++) {
            BlockPos spawnPos = waterPositions.get(rng.nextInt(waterPositions.size()));
            Squid squid = (Squid)EntityTypes.SQUID.create(world, EntitySpawnReason.MOB_SUMMONED);
            if (squid != null) {
               squid.snapTo(spawnPos.getX() + 0.5, spawnPos.getY() + 0.5, spawnPos.getZ() + 0.5, rng.nextFloat() * 360.0F, 0.0F);
               squid.setCustomName(Component.literal(squidNames[i % squidNames.length]));
               squid.setCustomNameVisible(true);
               squid.setPersistenceRequired();
               world.addFreshEntity(squid);
               squidUuids.add(squid.getUUID());
            }
         }

            return squidUuids;
         };

         return new HolidayQuest.SquidInvasionQuest(villagerName, villagerUuid, arrival, center, count);
      }
   }

   private static VillagerQuest createScareQuestQuest(String villagerName, UUID villagerUuid) {
      return new HolidayQuest.ScareQuest(villagerName, villagerUuid);
   }

   private static Villager findNearbyTarget(ServerLevel world, Villager questGiver) {
      AABB box = new AABB(questGiver.blockPosition()).inflate(24.0);
      List<Villager> candidates = world.getEntities(EntityTypeTest.forClass(Villager.class), box, v -> !v.getUUID().equals(questGiver.getUUID()) && !v.isBaby());
      if (candidates.isEmpty()) {
         return null;
      } else {
         candidates.sort(Comparator.comparingDouble(v -> v.distanceToSqr(questGiver)));
         int pickRange = Math.min(3, candidates.size());
         return candidates.get(ThreadLocalRandom.current().nextInt(pickRange));
      }
   }

   static class ArborDayQuest extends VillagerQuest {
      private final BlockPos villageCenter;
      private static final int WANTED = 64;
      private static final int REACH = 80;
      private final Set<BlockPos> planted = new HashSet<>();

      ArborDayQuest(String requesterName, UUID villagerUuid, BlockPos villageCenter) {
         super(VillagerQuest.QuestType.CREATION, requesterName, villagerUuid, 20);
         this.villageCenter = villageCenter;
      }

      @Override
      public String getDescription() {
         String[] descriptions = new String[]{
            this.requesterName + ": \"It's Arbor Day! Would you plant 64 saplings around the village? Any kind will do.\"",
            this.requesterName + ": \"We cut down a lot of trees to build this place. I'd like to put some back. Would you plant 64 saplings around the village?\"",
            this.requesterName + ": \"My grandmother planted trees here every year. I want to carry on. Would you plant 64 saplings around the village? Any kind you like.\""
         };
         return descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)];
      }

      @Override
      public String getObjective() {
         return "plant " + WANTED + " saplings within " + REACH + " blocks of the village bell. Planted so far: " + this.planted.size();
      }

      /** Counted as they go in, so one that has grown into a tree by the end still counts. */
      @Override
      public boolean onPlaced(ServerPlayer player, BlockPos pos, BlockState placed) {
         return placed.is(BlockTags.SAPLINGS) && Bearing.within(this.villageCenter, pos, REACH) && this.planted.add(pos.immutable());
      }

      @Override
      public boolean checkCompletion(ServerPlayer player) {
         return this.planted.size() >= WANTED;
      }

      @Override
      public String getProgressHint(ServerPlayer player) {
         return this.planted.isEmpty() ? "You haven't planted any yet? Any kind of sapling will do." : this.planted.size() + " planted so far. We said 64.";
      }

      @Override
      public void onComplete(ServerPlayer player) {
         String[] msgs = new String[]{
            this.requesterName + ": \"You planted all 64! This place is going to look wonderful.\"",
            this.requesterName + ": \"I can see them from here. My grandmother would have loved this. Thank you.\"",
            this.requesterName + ": \"That's a whole forest! Thank you.\""
         };
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, msgs[ThreadLocalRandom.current().nextInt(msgs.length)]);
         ServerLevel v = player.level();
         if (v instanceof ServerLevel) {
            Village vx = VillageQuests.getVillageManager().findNearestVillage(v, player.blockPosition());
            if (vx != null) {
               VillageQuests.getReputationManager().applyReputationEvent(player, vx, ReputationEvent.NOTABLE_ACTION);
            }
         }

         this.completed = true;
      }
   }

   static class BlackCatQuest extends VillagerQuest {
      private final transient Supplier<UUID> arrival;
      private UUID catUuid;
      private boolean seen = false;
      private final BlockPos villageCenter;

      BlackCatQuest(String requesterName, UUID villagerUuid, Supplier<UUID> arrival, BlockPos villageCenter) {
         super(VillagerQuest.QuestType.MYSTERY, requesterName, villagerUuid, 6);
         this.arrival = arrival;
         this.villageCenter = villageCenter;
      }

      @Override
      public void onAccept(ServerPlayer player) {
         this.catUuid = this.arrival.get();
      }

      @Override
      public String getDescription() {
         String[] descriptions = new String[]{
            this.requesterName + ": \"It's Friday the 13th and I just saw a black cat. Would you find it for me? I want to know if it's really there.\"",
            this.requesterName + ": \"There's a black cat in the village that wasn't here yesterday. On Friday the 13th! Would you go and find it?\"",
            this.requesterName + ": \"I'm not superstitious, but it's Friday the 13th and there's a black cat about. Would you go and look at it for me?\""
         };
         return descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)];
      }

      @Override
      public String getObjective() {
         return this.seen ? "You found the black cat. Go back and tell " + this.requesterName : "find the black cat, somewhere within 30 blocks of the village bell, and get a close look at it";
      }

      @Override
      public boolean whileCarried(ServerPlayer player) {
         if (this.seen || this.catUuid == null) return false;
         Entity it = player.level().getEntity(this.catUuid);
         this.seen = it != null && player.distanceToSqr(it) < 36.0;
         return this.seen;
      }

      @Override
      public boolean checkCompletion(ServerPlayer player) {
         return this.seen;
      }

      @Override
      public String getProgressHint(ServerPlayer player) {
         return "Haven't you seen it? It's somewhere within 30 blocks of the bell.";
      }

      @Override
      public void onComplete(ServerPlayer player) {
         String[] msgs = new String[]{
            this.requesterName + ": \"You found it? So it's only a cat. That's a relief.\"",
            this.requesterName + ": \"A real black cat, today of all days. I'm staying indoors.\"",
            this.requesterName + ": \"I was being silly, wasn't I? Thank you for checking.\""
         };
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, msgs[ThreadLocalRandom.current().nextInt(msgs.length)]);
         this.completed = true;
      }
   }

   static class DinnerboneQuest extends VillagerQuest {
      private final transient Supplier<UUID> arrival;
      private UUID animalUuid;
      private final String animalWord;

      DinnerboneQuest(String requesterName, UUID villagerUuid, Supplier<UUID> arrival, String animalWord) {
         super(VillagerQuest.QuestType.MYSTERY, requesterName, villagerUuid, 8);
         this.arrival = arrival;
         this.animalWord = animalWord;
      }

      @Override
      public void onAccept(ServerPlayer player) {
         this.animalUuid = this.arrival.get();
      }

      @Override
      public String getDescription() {
         String[] descriptions = new String[]{
            this.requesterName + ": \"My " + this.animalWord + " is walking around upside down! Somebody must have used a strange name tag on it. Would you give it another name?\"",
            this.requesterName + ": \"There's an upside-down " + this.animalWord + " in the village. I think it's the name it was given. Could you rename it with a name tag?\"",
            this.requesterName + ": \"Don't laugh, but my " + this.animalWord + " is upside down. A name tag with a new name should turn it over. Would you do that for me?\""
         };
         return descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)];
      }

      @Override
      public String getObjective() {
         return "flip the upside-down " + this.animalWord + " near the village bell back over: use a name tag on it with any other name";
      }

      @Override
      public boolean checkCompletion(ServerPlayer player) {
         if (this.animalUuid == null) {
            return false;
         } else {
            ServerLevel animal = player.level();
            if (!(animal instanceof ServerLevel)) {
               return false;
            } else {
               Entity animalx = animal.getEntity(this.animalUuid);
               if (animalx == null) {
                  return false;
               } else if (animalx.getCustomName() == null) {
                  return true;
               } else {
                  String name = animalx.getCustomName().getString();
                  return !"Dinnerbone".equals(name) && !"Grumm".equals(name);
               }
            }
         }
      }

      @Override
      public void onComplete(ServerPlayer player) {
         String[] msgs = new String[]{
            this.requesterName + ": \"It's the right way up again! And all you did was give it a new name?\"",
            this.requesterName + ": \"It's back to normal. Thank you!\"",
            this.requesterName + ": \"The children liked it better upside down. I don't think the " + this.animalWord + " did.\""
         };
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, msgs[ThreadLocalRandom.current().nextInt(msgs.length)]);
         this.completed = true;
      }
   }

   static class HeadlessRiderQuest extends MobEventQuest {
      private BlockPos firstSeen;

      HeadlessRiderQuest(String requesterName, UUID villagerUuid, BlockPos villageCenter) {
         super(requesterName, villagerUuid, 12, villageCenter);
      }

      @Override
      public String getDescription() {
         String[] descriptions = new String[]{
            this.requesterName + ": \"There's a skeleton riding a skeleton horse outside the village. Would you get rid of them both?\"",
            this.requesterName + ": \"I saw a skeleton on a horse made of bones last night. I'm scared to go out. Would you kill it, and the horse?\"",
            this.requesterName + ": \"My children saw a skeleton on a skeleton horse out there. Please get rid of it before it comes any closer.\""
         };
         return descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)];
      }

      @Override
      protected String task() {
         return "a skeleton is riding a skeleton horse"
            + (this.firstSeen != null ? ", last seen " + Bearing.from(this.eventLocation, this.firstSeen) + " of the bell" : " outside the village")
            + ": bring down the rider and the horse";
      }

      @Override
      public void spawnMobs(ServerLevel world) {
         if (!this.mobsSpawned) {
            BlockPos spawnPos = findSafeSpawnPos(world, this.eventLocation, 30, 50);
            this.firstSeen = spawnPos;
            SkeletonHorse horse = (SkeletonHorse)EntityTypes.SKELETON_HORSE.create(world, EntitySpawnReason.MOB_SUMMONED);
            if (horse != null) {
               horse.snapTo(
                  spawnPos.getX() + 0.5, (double)spawnPos.getY(), spawnPos.getZ() + 0.5, world.getRandom().nextFloat() * 360.0F, 0.0F
               );
               horse.setTamed(true);
               horse.setPersistenceRequired();
               world.addFreshEntity(horse);
               this.spawnedMobUuids.add(horse.getUUID());
               Skeleton skeleton = (Skeleton)EntityTypes.SKELETON.create(world, EntitySpawnReason.MOB_SUMMONED);
               if (skeleton != null) {
                  skeleton.snapTo(spawnPos.getX() + 0.5, (double)spawnPos.getY(), spawnPos.getZ() + 0.5, 0.0F, 0.0F);
                  arm(skeleton, Items.BOW);
                  shade(skeleton, Items.CARVED_PUMPKIN);
                  setPersistent(skeleton);
                  world.addFreshEntity(skeleton);
                  skeleton.startRiding(horse);
                  this.spawnedMobUuids.add(skeleton.getUUID());
               }
            }

            this.mobsSpawned = true;
         }
      }

      @Override
      public void onComplete(ServerPlayer player) {
         ServerLevel world = player.level();
         if (this.expired) {
            this.cleanupMobs(world);
            String[] msgs = new String[]{
               "The skeleton horse has gone away by itself. Thank you for looking for it.",
               "It wandered off somewhere. I hope it doesn't come back."
            };
            VillagerVoice.queue(player, this.villagerUuid, this.requesterName, msgs[ThreadLocalRandom.current().nextInt(msgs.length)]);
         } else {
            String[] msgs = new String[]{
            this.requesterName + ": \"They're both gone? Thank you. I can sleep tonight.\"",
            this.requesterName + ": \"I heard the bones hit the ground from inside my house! Thank you.\"",
            this.requesterName + ": \"The children wanted to keep the skull. I said no.\""
         };
            VillagerVoice.queue(player, this.villagerUuid, this.requesterName, msgs[ThreadLocalRandom.current().nextInt(msgs.length)]);
            this.scheduleAftermathLetter(
               player,
               new String[]{
            "The children have built a horse out of sticks and they gallop it round the bell all day.",
            "It's been quiet at night since you got rid of that skeleton. Thank you."
         }
            );
         }

         this.completed = true;
      }
   }

   static class JebSheepQuest extends VillagerQuest {
      private final transient Supplier<UUID> arrival;
      private UUID sheepUuid;
      private final BlockPos villageCenter;

      JebSheepQuest(String requesterName, UUID villagerUuid, Supplier<UUID> arrival, BlockPos villageCenter) {
         super(VillagerQuest.QuestType.MYSTERY, requesterName, villagerUuid, 10);
         this.arrival = arrival;
         this.villageCenter = villageCenter;
      }

      @Override
      public void onAccept(ServerPlayer player) {
         this.sheepUuid = this.arrival.get();
      }

      @Override
      public String getDescription() {
         String[] descriptions = new String[]{
            this.requesterName + ": \"My sheep ate something strange, went running off, and now it's stuck on a roof. Would you put a lead on it and bring it to me?\"",
            this.requesterName + ": \"One of my sheep is stuck on a roof and can't get down. Would you fetch it with a lead?\"",
            this.requesterName + ": \"My sheep has gone mad and jumped onto a roof. I'd swear it was changing color, too! Would you bring it down to me on a lead?\""
         };
         return descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)];
      }

      @Override
      public String getObjective() {
         return "a sheep is stuck up on a roof near the village bell: put a lead on it and bring it to " + this.requesterName;
      }

      @Override
      public boolean checkCompletion(ServerPlayer player) {
         ServerLevel world = player.level();
         return this.sheepUuid != null
            && world.getEntity(this.sheepUuid) instanceof Sheep sheep && sheep.isAlive()
            && world.getEntity(this.villagerUuid) instanceof Entity asker && sheep.distanceToSqr(asker) < 144.0;
      }

      @Override
      public String getProgressHint(ServerPlayer player) {
         return "Still up there? Put a lead on it and bring it right here to me.";
      }

      @Override
      public void onComplete(ServerPlayer player) {
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName + ": \"You got it down! Wait. Look at it.\"");
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName + ": \"It really is changing color! Can you see that?\"");
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName + ": \"It's blue. Now it's green! What did it eat?\"");
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName + ": \"I'm keeping it. Thank you for bringing it back.\"");
         ServerLevel witnessBox = player.level();
         if (witnessBox instanceof ServerLevel) {
            this.buildRainbowSheepPen(witnessBox, this.villageCenter, this.sheepUuid);
            AABB witnessBoxx = new AABB(this.villageCenter).inflate(48.0);

            for (Villager v : witnessBox.getEntities(EntityTypeTest.forClass(Villager.class), witnessBoxx, vv -> true)) {
               VillagerMemory.recordMemory(v.getUUID(), VillagerMemory.MemoryType.SAW_RAINBOW_SHEEP);
            }
         }

         this.completed = true;
      }

      private void buildRainbowSheepPen(ServerLevel world, BlockPos center, UUID sheepId) {
         ThreadLocalRandom rng = ThreadLocalRandom.current();
         BlockPos penCenter = null;

         for (int attempt = 0; attempt < 20; attempt++) {
            int dx = 8 + rng.nextInt(12);
            int dz = 8 + rng.nextInt(12);
            if (rng.nextBoolean()) {
               dx = -dx;
            }

            if (rng.nextBoolean()) {
               dz = -dz;
            }

            int y = world.getHeight(Types.MOTION_BLOCKING, center.getX() + dx, center.getZ() + dz);
            BlockPos candidate = new BlockPos(center.getX() + dx, y, center.getZ() + dz);
            boolean flat = true;

            for (int cx = -2; cx <= 2; cx++) {
               for (int cz = -2; cz <= 2; cz++) {
                  int cy = world.getHeight(Types.MOTION_BLOCKING, candidate.getX() + cx, candidate.getZ() + cz);
                  if (Math.abs(cy - y) > 1) {
                     flat = false;
                     break;
                  }
               }

               if (!flat) {
                  break;
               }
            }

            if (flat) {
               penCenter = candidate;
               break;
            }
         }

         if (penCenter == null) {
            int y = world.getHeight(Types.MOTION_BLOCKING, center.getX() + 10, center.getZ() + 10);
            penCenter = new BlockPos(center.getX() + 10, y, center.getZ() + 10);
         }

         for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
               boolean isEdge = x == -2 || x == 2 || z == -2 || z == 2;
               if (isEdge) {
                  int y = world.getHeight(Types.MOTION_BLOCKING, penCenter.getX() + x, penCenter.getZ() + z);
                  BlockPos fencePos = new BlockPos(penCenter.getX() + x, y, penCenter.getZ() + z);
                  if (x == 0 && z == -2) {
                     world.setBlockAndUpdate(fencePos, Blocks.OAK_FENCE_GATE.defaultBlockState());
                  } else {
                     world.setBlockAndUpdate(fencePos, Blocks.OAK_FENCE.defaultBlockState());
                  }
               }
            }
         }

         int signY = world.getHeight(Types.MOTION_BLOCKING, penCenter.getX(), penCenter.getZ() - 3);
         BlockPos signPos = new BlockPos(penCenter.getX(), signY, penCenter.getZ() - 3);
         if (world.getBlockState(signPos).canBeReplaced()) {
            world.setBlockAndUpdate(signPos, Blocks.OAK_SIGN.defaultBlockState());
         }

         Entity sheep = world.getEntity(sheepId);
         if (sheep != null) {
            sheep.snapTo(
               penCenter.getX() + 0.5, (double)penCenter.getY(), penCenter.getZ() + 0.5, sheep.getYRot(), sheep.getXRot()
            );
         }
      }
   }

   static class PumpkinMysteryQuest extends MysteryQuest {
      PumpkinMysteryQuest(String requesterName, UUID villagerUuid, BlockPos villageCenter) {
         super(
            requesterName,
            villagerUuid,
            MysteryQuest.MysteryType.VANDALISM,
            "fence",
            villageCenter,
            "one of the children",
            "I've mended it, but I want to know who did it.",
            "Somebody was throwing pumpkins about last night.",
            8
         );
      }

      @Override
      public void onComplete(ServerPlayer player) {
         ThreadLocalRandom rng = ThreadLocalRandom.current();
         String[] resolutions = new String[]{
            "It was one of the children. They wanted to scare everybody with a pumpkin, and they fell over my fence!",
            "It was one of the children. They couldn't see where they were going with a pumpkin on their head!",
            "It was one of the children, playing with pumpkins in the dark. I'm not cross."
         };
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, this.requesterName + ": \"" + resolutions[rng.nextInt(resolutions.length)] + "\"");
         this.completed = true;
      }
   }

   static class ScareQuest extends VillagerQuest {
      private static final Set<Item> SCARY = Set.of(Items.CARVED_PUMPKIN, Items.SKELETON_SKULL, Items.ZOMBIE_HEAD, Items.CREEPER_HEAD,
         Items.WITHER_SKELETON_SKULL, Items.DRAGON_HEAD, Items.PIGLIN_HEAD);
      private boolean scared = false;

      ScareQuest(String requesterName, UUID villagerUuid) {
         super(VillagerQuest.QuestType.DIALOGUE, requesterName, villagerUuid, 5);
      }

      @Override
      public String getDescription() {
         String[] descriptions = new String[]{
            this.requesterName + ": \"It's the day for it. Would you put on a carved pumpkin or a mob head and sneak up on somebody? I want to see them jump.\"",
            this.requesterName + ": \"I dare you to scare somebody! Wear a carved pumpkin or a mob head and walk right up to them.\"",
            this.requesterName + ": \"Let's play a trick. Put a carved pumpkin or a mob head on, then go and stand right next to somebody.\""
         };
         return descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)];
      }

      @Override
      public String getObjective() {
         return this.scared ? "Oh, that got them. Go back and tell " + this.requesterName : "wear a carved pumpkin or a mob head and walk right up to a villager, anyone but " + this.requesterName;
      }

      @Override
      public boolean whileCarried(ServerPlayer player) {
         if (this.scared || !SCARY.contains(player.getItemBySlot(EquipmentSlot.HEAD).getItem())) return false;
         this.scared = !player.level().getEntities(EntityTypeTest.forClass(Villager.class), new AABB(player.blockPosition()).inflate(3.0),
            v -> !v.isBaby() && !v.getUUID().equals(this.villagerUuid)).isEmpty();
         return this.scared;
      }

      @Override
      public boolean checkCompletion(ServerPlayer player) {
         return this.scared;
      }

      @Override
      public String getProgressHint(ServerPlayer player) {
         return "Not me! Wear it on your head and walk right up to somebody else.";
      }

      @Override
      public void onComplete(ServerPlayer player) {
         String[] msgs = new String[]{
            this.requesterName + ": \"Ha! Did you see them jump? That was perfect.\"",
            this.requesterName + ": \"I heard the scream from here! Thank you.\"",
            this.requesterName + ": \"That was mean, and very funny.\""
         };
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, msgs[ThreadLocalRandom.current().nextInt(msgs.length)]);
         this.completed = true;
      }
   }

   static class SecretGiftQuest extends VillagerQuest {
      private final String targetName;
      private final UUID targetUuid;
      private final Item giftItem;
      private final String giftName;
      private static final double LEFT_WITHIN = 8.0;
      private boolean left = false;

      SecretGiftQuest(String requesterName, UUID villagerUuid, String targetName, UUID targetUuid, Item giftItem, String giftName) {
         super(VillagerQuest.QuestType.DIALOGUE, requesterName, villagerUuid, 10);
         this.targetName = targetName;
         this.targetUuid = targetUuid;
         this.giftItem = giftItem;
         this.giftName = giftName;
      }

      @Override
      public String getDescription() {
         String[] descriptions = new String[]{
            this.requesterName + ": \"I have a present for " + this.targetName + ", but I don't want them to know it's from me. Would you leave it near them after dark?\"",
            this.requesterName + ": \"I made something for " + this.targetName + ", and I'm too shy to give it to them. Would you drop it near them tonight, and not say who it's from?\"",
            this.requesterName + ": \"I want to do something nice for " + this.targetName + " in secret. Would you leave this near them after dark?\""
         };
         return descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)];
      }

      @Override
      public Sought sought() {
         return this.left ? super.sought() : new Sought(this.targetName, this.targetUuid);
      }

      @Override
      public String getObjective() {
         return this.left
            ? "The gift is left. Go back and tell " + this.requesterName
            : "after dark, drop the gift " + this.requesterName + " gave you, \"" + this.giftName + "\", within 8 blocks of " + this.targetName;
      }

      @Override
      public boolean whileCarried(ServerPlayer player) {
         if (this.left || !isDark(player.level())) return false;
         Entity target = player.level().getEntity(this.targetUuid);
         if (target == null) return false;
         for (ItemEntity dropped : player.level().getEntities(EntityTypeTest.forClass(ItemEntity.class),
               target.getBoundingBox().inflate(LEFT_WITHIN), item -> this.isGift(item.getItem()))) {
            dropped.discard();
            this.left = true;
         }
         return this.left;
      }

      /** Some of the gifts are blocks, and set down rather than dropped. */
      @Override
      public boolean onPlaced(ServerPlayer player, BlockPos pos, BlockState placed) {
         Entity target = player.level().getEntity(this.targetUuid);
         if (this.left || target == null || placed.getBlock().asItem() != this.giftItem || !isDark(player.level())) return false;
         this.left = target.blockPosition().closerThan(pos, LEFT_WITHIN);
         return this.left;
      }

      private static boolean isDark(ServerLevel world) {
         long timeOfDay = world.getOverworldClockTime() % 24000L;
         return timeOfDay >= 12000L && timeOfDay <= 23000L;
      }

      private boolean isGift(ItemStack stack) {
         return stack.getItem() == this.giftItem && stack.has(DataComponents.CUSTOM_NAME) && stack.getHoverName().getString().equals(this.giftName);
      }

      @Override
      public boolean checkCompletion(ServerPlayer player) {
         return this.left;
      }

      @Override
      public String getProgressHint(ServerPlayer player) {
         return "You haven't done it yet? Wait until dark, then drop it near " + this.targetName + ".";
      }

      @Override
      public void onAccept(ServerPlayer player) {
         ItemStack gift = new ItemStack(this.giftItem);
         gift.set(DataComponents.CUSTOM_NAME, Component.literal(this.giftName));
         InventoryHelper.give(player, gift);
      }

      @Override
      public void onComplete(ServerPlayer player) {
         String[] completions = new String[]{
            this.requesterName + ": \"You left it, and they don't know it was me? Thank you!\"",
            this.requesterName + ": \"I've wanted to do that for months. Thank you. Don't tell anyone!\"",
            this.requesterName + ": \"I can't wait for them to find it. Thank you.\""
         };
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, completions[ThreadLocalRandom.current().nextInt(completions.length)]);
         this.completed = true;
      }
   }

   static class SquidInvasionQuest extends VillagerQuest {
      private final transient Supplier<List<UUID>> arrival;
      private Set<UUID> squid = Set.of();
      private final BlockPos villageCenter;
      private final int originalCount;
      private static final int ALLOWED = 2;

      SquidInvasionQuest(String requesterName, UUID villagerUuid, Supplier<List<UUID>> arrival, BlockPos villageCenter, int originalCount) {
         super(VillagerQuest.QuestType.MOB_EVENT, requesterName, villagerUuid, 8);
         this.arrival = arrival;
         this.villageCenter = villageCenter;
         this.originalCount = originalCount;
      }

      @Override
      public String getDescription() {
         String[] descriptions = new String[]{
            this.requesterName + ": \"There are squid in our water, and somebody has given them all names. Would you get rid of them? You can leave " + ALLOWED + ".\"",
            this.requesterName + ": \"I went to fetch water and there was a squid called Gerald in it, and lots more! Would you clear them out? You can leave " + ALLOWED + ".\"",
            this.requesterName + ": \"I counted " + this.originalCount + " squid in our water. Would you get rid of all but " + ALLOWED + " of them?\""
         };
         return descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)];
      }

      @Override
      public String getObjective() {
         return this.checkCompletion(null) ? "That's enough of the squid. Go back and tell " + this.requesterName
            : "kill the squid with names in the water within 40 blocks of the village bell, all but " + ALLOWED + ". Left: " + this.squid.size();
      }

      @Override
      public void onAccept(ServerPlayer player) {
         this.squid = new HashSet<>(this.arrival.get());
      }

      @Override
      public boolean onGone(ServerPlayer player, UUID entity) {
         return this.squid.remove(entity);
      }

      @Override
      public boolean checkCompletion(ServerPlayer player) {
         return this.squid.size() <= ALLOWED;
      }

      @Override
      public String getProgressHint(ServerPlayer player) {
         return "There are still " + this.squid.size() + " of them left. You can leave " + ALLOWED + ".";
      }

      @Override
      public void onComplete(ServerPlayer player) {
         String[] msgs = new String[]{
            this.requesterName + ": \"They're gone? Thank you! I can fetch water again.\"",
            this.requesterName + ": \"I still don't know how they got there, but thank you.\"",
            this.requesterName + ": \"One of the children wanted to keep one. That's why I said you could leave some.\""
         };
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, msgs[ThreadLocalRandom.current().nextInt(msgs.length)]);
         ServerLevel squidBox = player.level();
         if (squidBox instanceof ServerLevel) {
            AABB squidBoxx = new AABB(this.villageCenter).inflate(48.0);

            for (Villager v : squidBox.getEntities(EntityTypeTest.forClass(Villager.class), squidBoxx, vv -> true)) {
               VillagerMemory.recordMemory(v.getUUID(), VillagerMemory.MemoryType.SQUID_SURVIVOR);
            }
         }

         this.completed = true;
      }
   }

   static class ToastBunnyQuest extends VillagerQuest {
      private final transient Supplier<UUID> arrival;
      private UUID rabbitUuid;
      private boolean seen = false;

      ToastBunnyQuest(String requesterName, UUID villagerUuid, Supplier<UUID> arrival) {
         super(VillagerQuest.QuestType.MYSTERY, requesterName, villagerUuid, 6);
         this.arrival = arrival;
      }

      @Override
      public void onAccept(ServerPlayer player) {
         this.rabbitUuid = this.arrival.get();
      }

      @Override
      public String getDescription() {
         String[] descriptions = new String[]{
            this.requesterName + ": \"A little black and white rabbit has turned up in the village. The children call it Toast. Would you go and see if it's alright?\"",
            this.requesterName + ": \"The children found a rabbit and named it Toast. They won't stop talking about it! Would you go and have a look at it?\"",
            this.requesterName + ": \"There's a black and white rabbit sitting out there on its own. The children call it Toast. Would you check on it for me?\""
         };
         return descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)];
      }

      @Override
      public String getObjective() {
         return this.seen ? "You found Toast. Go back and tell " + this.requesterName : "find the rabbit named Toast, somewhere near the village bell, and get a close look at it";
      }

      @Override
      public boolean whileCarried(ServerPlayer player) {
         if (this.seen || this.rabbitUuid == null) return false;
         Entity it = player.level().getEntity(this.rabbitUuid);
         this.seen = it != null && player.distanceToSqr(it) < 36.0;
         return this.seen;
      }

      @Override
      public boolean checkCompletion(ServerPlayer player) {
         return this.seen;
      }

      @Override
      public String getProgressHint(ServerPlayer player) {
         return "Haven't you seen it? It's somewhere within 30 blocks of the bell.";
      }

      @Override
      public void onComplete(ServerPlayer player) {
         String[] msgs = new String[]{
            this.requesterName + ": \"It's alright? Good. The children want to keep it.\"",
            this.requesterName + ": \"The children have built a little house for it. I think it's staying.\"",
            this.requesterName + ": \"The children have been feeding it carrots all day. Thank you for checking on it.\""
         };
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, msgs[ThreadLocalRandom.current().nextInt(msgs.length)]);
         this.completed = true;
      }
   }

   static class WarmTheStrangerQuest extends VillagerQuest {
      private final BlockPos villageCenter;
      private static final int NEAREST = 25;
      private static final int FURTHEST = 65;
      private boolean lit = false;

      WarmTheStrangerQuest(String requesterName, UUID villagerUuid, BlockPos villageCenter) {
         super(VillagerQuest.QuestType.CREATION, requesterName, villagerUuid, 8);
         this.villageCenter = villageCenter;
      }

      @Override
      public String getDescription() {
         String[] descriptions = new String[]{
            this.requesterName + ": \"People travel past here at this time of year, and it's cold out. Would you light a campfire at the edge of the village for them?\"",
            this.requesterName + ": \"Somebody slept outside the village last night with no fire. Would you light a campfire out there, for the next person who comes by?\"",
            this.requesterName + ": \"I'd like there to be a fire at the edge of the village for anybody passing in the cold. I'm scared of the dark. Would you light one?\""
         };
         return descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)];
      }

      @Override
      public String getObjective() {
         return this.lit
            ? "The fire is lit. Go back and tell " + this.requesterName
            : "light a campfire at the edge of the village, " + NEAREST + " to " + FURTHEST + " blocks from the bell, for anyone passing in the cold";
      }

      @Override
      public boolean onPlaced(ServerPlayer player, BlockPos pos, BlockState placed) {
         if (this.lit || !placed.is(BlockTags.CAMPFIRES)) return false;
         this.lit = Bearing.within(this.villageCenter, pos, FURTHEST) && !Bearing.within(this.villageCenter, pos, NEAREST);
         return this.lit;
      }

      @Override
      public boolean checkCompletion(ServerPlayer player) {
         return this.lit;
      }

      @Override
      public String getProgressHint(ServerPlayer player) {
         return "There's no fire out there yet. Put it " + NEAREST + " blocks from the bell or more.";
      }

      @Override
      public void onComplete(ServerPlayer player) {
         String[] completions = new String[]{
            this.requesterName + ": \"Thank you. Whoever comes by tonight will be warm.\"",
            this.requesterName + ": \"I can see the smoke from my window. Thank you.\"",
            this.requesterName + ": \"That's kind of you. I feel better knowing it's there.\""
         };
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, completions[ThreadLocalRandom.current().nextInt(completions.length)]);
         VillagerMemory.recordMemory(this.villagerUuid, VillagerMemory.MemoryType.STRANGER_WARMED);
         this.completed = true;
      }
   }

   static class ZucchiniQuest extends VillagerQuest {
      private final String targetName;
      private final UUID targetUuid;
      private static final int NEAR = 6;
      private boolean melonPlaced = false;

      ZucchiniQuest(String requesterName, UUID villagerUuid, String targetName, UUID targetUuid) {
         super(VillagerQuest.QuestType.DIALOGUE, requesterName, villagerUuid, 5);
         this.targetName = targetName;
         this.targetUuid = targetUuid;
      }

      @Override
      public String getDescription() {
         String[] descriptions = new String[]{
            this.requesterName + ": \"It's the day for leaving things on doorsteps! Would you put this melon down next to " + this.targetName + ", or by their bed?\"",
            this.requesterName + ": \"It's August 8th, and we always leave somebody a melon. This year it's " + this.targetName + ". Would you put it down near them, or by their bed?\"",
            this.requesterName + ": \"Here's a melon. Would you leave it near " + this.targetName + ", or by their bed? It's a joke we play every year.\""
         };
         return descriptions[ThreadLocalRandom.current().nextInt(descriptions.length)];
      }

      @Override
      public Sought sought() {
         return this.melonPlaced ? super.sought() : new Sought(this.targetName, this.targetUuid);
      }

      @Override
      public String getObjective() {
         return this.melonPlaced ? "The melon is down. Go back and tell " + this.requesterName
            : "set the melon down within " + NEAR + " blocks of " + this.targetName + " or their bed";
      }

      @Override
      public void onAccept(ServerPlayer player) {
         InventoryHelper.give(player, new ItemStack(Items.MELON));
      }

      @Override
      public boolean onPlaced(ServerPlayer player, BlockPos pos, BlockState placed) {
         if (this.melonPlaced || !placed.is(Blocks.MELON) || !(player.level().getEntity(this.targetUuid) instanceof Villager target)) return false;
         this.melonPlaced = target.blockPosition().closerThan(pos, NEAR)
            || target.getBrain().getMemory(MemoryModuleType.HOME).filter(bed -> bed.dimension() == player.level().dimension() && bed.pos().closerThan(pos, NEAR)).isPresent();
         return this.melonPlaced;
      }

      @Override
      public boolean checkCompletion(ServerPlayer player) {
         return this.melonPlaced;
      }

      @Override
      public String getProgressHint(ServerPlayer player) {
         return "You haven't put the melon down yet? It goes right next to " + this.targetName + ", or by their bed.";
      }

      @Override
      public void onComplete(ServerPlayer player) {
         String[] msgs = new String[]{
            this.requesterName + ": \"You did it? I can't wait to see their face!\"",
            this.requesterName + ": \"They'll have no idea where it came from. Thank you!\"",
            this.requesterName + ": \"Ha! That's the best joke we play all year.\""
         };
         VillagerVoice.queue(player, this.villagerUuid, this.requesterName, msgs[ThreadLocalRandom.current().nextInt(msgs.length)]);
         this.completed = true;
      }
   }


}
