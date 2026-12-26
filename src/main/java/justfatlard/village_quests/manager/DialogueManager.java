package justfatlard.village_quests.manager;

import justfatlard.village_quests.util.QuestBook;
import justfatlard.village_quests.util.Skies;
import net.minecraft.resources.Identifier;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map.Entry;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.VillagerPersonality;
import justfatlard.village_quests.api.DialogueRegistry;
import justfatlard.village_quests.data.Dialogue;
import justfatlard.village_quests.gathering.VillagerGatheringSystem;
import justfatlard.village_quests.integration.MailSystemIntegration;
import justfatlard.village_quests.lore.ContextualLoreManager;
import justfatlard.village_quests.pandorical.DialogueScreens;
import justfatlard.village_quests.presence.AbsenceEventGenerator;
import justfatlard.village_quests.presence.PresenceTracker;
import justfatlard.village_quests.presence.VillagerMoodManager;
import justfatlard.village_quests.quest.LessonQuest;
import justfatlard.village_quests.quest.CreationQuest;
import justfatlard.village_quests.quest.DeepQuestDialogues;
import justfatlard.village_quests.quest.DialogueQuest;
import justfatlard.village_quests.quest.MisnomerQuest;
import justfatlard.village_quests.quest.MobEventQuest;
import justfatlard.village_quests.quest.MysteryQuest;
import justfatlard.village_quests.quest.PlotPurchaseQuest;
import justfatlard.village_quests.quest.QuestChainSeeds;
import justfatlard.village_quests.quest.RedirectQuest;
import justfatlard.village_quests.util.InventoryHelper;
import justfatlard.village_quests.quest.VillagerMemory;
import justfatlard.village_quests.quest.VillagerQuest;
import justfatlard.village_quests.quest.WitnessedDeathTracker;
import justfatlard.village_quests.reputation.InteractionLimiter;
import justfatlard.village_quests.reputation.ReputationBand;
import justfatlard.village_quests.util.RandomKindnessHandler;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Plane;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.SavedDataStorage;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DialogueManager {
   private static final Logger LOGGER = LoggerFactory.getLogger("VillageQuests");
   private final Map<String, Dialogue> dialogueRegistry = new HashMap<>();
   private final Set<String> replies = new java.util.HashSet<>();
   private final Map<UUID, List<String>> customDialogueOptions = new ConcurrentHashMap<>();
   // Options of the rich reply currently on screen, indexed by the "rich:{i}"
   // action ids of its buttons. Overwritten by every rich reply; consulted only
   // while one is showing.
   private final Map<UUID, List<DialogueRegistry.ReplyOption>> pendingRichReplies = new ConcurrentHashMap<>();
   private final Map<UUID, List<Integer>> responseIndexMappings = new ConcurrentHashMap<>();
   private final Map<UUID, List<String>> responseActionIds = new ConcurrentHashMap<>();
   private final Map<UUID, VillagerQuest> pendingWorkQuests = new ConcurrentHashMap<>();
   private final Map<UUID, String> pendingClueText = new ConcurrentHashMap<>();
   private final Map<UUID, Set<UUID>> metVillagers = new ConcurrentHashMap<>();
   private final Map<UUID, Set<UUID>> secondVisitUsed = new ConcurrentHashMap<>();
   private final Map<UUID, Item> pendingCareItem = new ConcurrentHashMap<>();
   private final Map<UUID, Item> pendingGiftItem = new ConcurrentHashMap<>();
   /** One day in this many a player may offer a villager something, more often if it is what they love, or for no more than a low mood. */
   private static final int GIFT_ONE_IN = 4, FAVOURITE_ONE_IN = 2, CHEER_ONE_IN = 3;
   private static final GiftDays giftDays = new GiftDays();
   private final Map<UUID, Boolean> pendingSecretProbe = new ConcurrentHashMap<>();
   private final Map<UUID, Boolean> pendingSecretConfide = new ConcurrentHashMap<>();
   private final HeardLately heardLately = new HeardLately();
   private static final Map<UUID, DialogueManager.SecretData> PLAYER_SECRETS = new ConcurrentHashMap<>();
   private static final long SECRET_EXPIRY_TICKS = 168000L;
   private static final Map<UUID, Set<String>> VILLAGE_OBSERVATIONS = new ConcurrentHashMap<>();
   // Observation tag constants, used in both add/remove calls here and switch cases in DeepQuestDialogues
   public static final String OBS_DARK_PATHS = "dark_paths";
   public static final String OBS_BROKEN_FENCES = "broken_fences";
   public static final String OBS_EMPTY_FIELDS = "empty_fields";
   public static final String OBS_UNLIT_HOUSES = "unlit_houses";
   static final String OPEN_TRADE = "open_trade";
   static final String WORK_INQUIRY = "work_inquiry";
   static final String WORK_AVAILABLE_DIRECT = "work_available_direct";
   static final String MISNOMER_OFFER = "misnomer_offer";
   static final String WORK_DETAILS = "work_details";
   static final String WORK_PAYMENT = "work_payment";
   static final String WORK_NEGOTIATION = "work_negotiation";
   static final String CHILD_FOUND_ITEM = "child_found_item";
   static final String MYSTERY_ACCUSATION = "mystery_accusation";
   static final String CARETAKING_GIFT = "caretaking_gift";
   static final String GIFT_ITEM = "gift_item";
   static final String SECRET_SILENCE = "secret_silence";
   static final String SECRET_REVEAL = "secret_reveal";
   private static final String[] WORK_OFFER_BRIDGES = new String[]{
      "Actually, yes! ", "Now that you mention it, yes. ", "I'm glad you asked. ", "Yes, please! "
   };
   private static final String[] WAITING_OPENERS = new String[]{"Hello! ", "Oh, you're back! ", "There you are! "};
   private static final String SUBMIT_QUEST_ITEMS = "submit_quest_items";
   private static final String DELIVER_DIALOGUE_ITEM = "deliver_dialogue_item";
   private static final String HAND_TO_RECIPIENT = "hand_to_recipient";
   private static final String MET_STORAGE_KEY = "village_quests_met_villagers";
   private static final SavedDataType<DialogueManager.MetVillagersState> MET_STATE_TYPE = new SavedDataType<>(
      Identifier.parse("village_quests_met_villagers"), DialogueManager.MetVillagersState::new, DialogueManager.MetVillagersState.CODEC, DataFixTypes.LEVEL
   );
   private ServerLevel trackedWorld;

   public static DialogueManager.SecretData getPlayerSecret(UUID playerUuid) {
      return PLAYER_SECRETS.get(playerUuid);
   }

   public static DialogueManager.SecretData consumePlayerSecret(UUID playerUuid) {
      return PLAYER_SECRETS.remove(playerUuid);
   }

   private static String pickOne(ThreadLocalRandom rng, String... options) {
      return options[rng.nextInt(options.length)];
   }

   private static String professionName(VillagerProfession prof) {
      Identifier key = BuiltInRegistries.VILLAGER_PROFESSION.getKey(prof);
      return key != null ? key.getPath() : "none";
   }

   private static String stripNamePrefix(String text, String villagerName) {
      if (text != null && villagerName != null) {
         String prefix1 = villagerName + ": \"";
         String prefix2 = villagerName + ": ";
         if (text.startsWith(prefix1)) {
            text = text.substring(prefix1.length());
            if (text.endsWith("\"")) {
               text = text.substring(0, text.length() - 1);
            }
         } else if (text.startsWith(prefix2)) {
            text = text.substring(prefix2.length());
         }

         return text;
      } else {
         return text;
      }
   }

   public DialogueManager() {
      DialogueContent.registerAll(this.dialogueRegistry);
      this.dialogueRegistry.values().forEach(this::noteReplies);
   }

   public void onPlayerDisconnect(UUID playerId) {
      this.customDialogueOptions.remove(playerId);
      this.responseIndexMappings.remove(playerId);
      this.responseActionIds.remove(playerId);
      this.pendingWorkQuests.remove(playerId);
      this.pendingClueText.remove(playerId);
      this.pendingCareItem.remove(playerId);
      this.pendingGiftItem.remove(playerId);
      this.pendingSecretProbe.remove(playerId);
      this.pendingSecretConfide.remove(playerId);
      this.heardLately.forget(playerId);
      this.markMetDirty();
      this.secondVisitUsed.remove(playerId);
   }

   public void registerDialogue(Dialogue dialogue) {
      this.dialogueRegistry.put(dialogue.getId(), dialogue);
      this.noteReplies(dialogue);
   }

   private void noteReplies(Dialogue dialogue) {
      for (Dialogue.DialogueResponse response : dialogue.getResponses()) {
         if (response.getNextDialogueId() != null) this.replies.add(response.getNextDialogueId());
      }
   }

   /** A line that can start a conversation: not the answer to one, and not about an occasion something else checks. */
   public boolean isOpener(Dialogue dialogue) {
      String id = dialogue.getId();
      return !this.replies.contains(id)
         && !id.startsWith("first_encounter_") && !id.startsWith("gathering_") && !id.startsWith("emotional_") && !id.startsWith("plot_");
   }

   /**
    * Drops the per-player click mappings for whatever screen was open. Called
    * from the screen-close handler so a screen dismissed with Escape can never
    * leave its action ids behind for a later screen to trip over. (Every
    * screen-opener also installs fresh mappings; this is defense in depth.)
    */
   public void clearResponseState(UUID playerId) {
      this.responseActionIds.remove(playerId);
      this.responseIndexMappings.remove(playerId);
      this.customDialogueOptions.remove(playerId);
   }

   public Dialogue getDialogue(String dialogueId) {
      return this.dialogueRegistry.get(dialogueId);
   }

   public Dialogue getGreetingDialogue(int reputation) {
      List<Dialogue> matchingDialogues = new ArrayList<>();

      for (Dialogue dialogue : this.dialogueRegistry.values()) {
         if (dialogue.getType() == Dialogue.DialogueType.GREETING
            && reputation >= dialogue.getMinReputation()
            && reputation <= dialogue.getMaxReputation()
            && !dialogue.getId().startsWith("child_")
            && this.isOpener(dialogue)) {
            matchingDialogues.add(dialogue);
         }
      }

      if (!matchingDialogues.isEmpty()) {
         ThreadLocalRandom random = ThreadLocalRandom.current();
         return matchingDialogues.get(random.nextInt(matchingDialogues.size()));
      } else {
         return this.getDialogue("greeting_neutral");
      }
   }

   public Dialogue getFirstEncounterGreeting() {
      List<Dialogue> firstEncounterDialogues = new ArrayList<>();

      for (Dialogue dialogue : this.dialogueRegistry.values()) {
         if (dialogue.getId().startsWith("first_encounter_")) {
            firstEncounterDialogues.add(dialogue);
         }
      }

      if (!firstEncounterDialogues.isEmpty()) {
         ThreadLocalRandom random = ThreadLocalRandom.current();
         return firstEncounterDialogues.get(random.nextInt(firstEncounterDialogues.size()));
      } else {
         return this.getDialogue("greeting_neutral");
      }
   }

   public Dialogue getChildGreetingDialogue(int reputation) {
      List<Dialogue> matchingDialogues = new ArrayList<>();

      for (Dialogue dialogue : this.dialogueRegistry.values()) {
         if (dialogue.getType() == Dialogue.DialogueType.GREETING
            && dialogue.getId().startsWith("child_")
            && this.isOpener(dialogue)
            && reputation >= dialogue.getMinReputation()
            && reputation <= dialogue.getMaxReputation()) {
            matchingDialogues.add(dialogue);
         }
      }

      if (!matchingDialogues.isEmpty()) {
         ThreadLocalRandom random = ThreadLocalRandom.current();
         return matchingDialogues.get(random.nextInt(matchingDialogues.size()));
      } else {
         return this.getDialogue("child_greeting_neutral");
      }
   }

   public Dialogue getQuestCompleteDialogue(int reputation) {
      List<Dialogue> matchingDialogues = new ArrayList<>();

      for (Dialogue dialogue : this.dialogueRegistry.values()) {
         if (dialogue.getType() == Dialogue.DialogueType.QUEST_COMPLETE
            && this.isOpener(dialogue)
            && reputation >= dialogue.getMinReputation()
            && reputation <= dialogue.getMaxReputation()) {
            matchingDialogues.add(dialogue);
         }
      }

      if (!matchingDialogues.isEmpty()) {
         ThreadLocalRandom random = ThreadLocalRandom.current();
         return matchingDialogues.get(random.nextInt(matchingDialogues.size()));
      } else {
         return this.getDialogue("quest_complete");
      }
   }

   public Dialogue getNightSpecialDialogue(int reputation, boolean childOnly, String professionId, UUID playerUuid, UUID villagerUuid) {
      List<Dialogue> matchingDialogues = new ArrayList<>();

      for (Dialogue dialogue : this.dialogueRegistry.values()) {
         if (dialogue.getType() == Dialogue.DialogueType.NIGHT_SPECIAL
            && !dialogue.getId().endsWith("_echo")
            && this.isOpener(dialogue)
            && suitsTrade(dialogue, professionId)
            && reputation >= dialogue.getMinReputation()
            && reputation <= dialogue.getMaxReputation()) {
            boolean isChildDialogue = dialogue.getId().startsWith("child_");
            if (childOnly == isChildDialogue) {
               Dialogue candidate = this.rememberedOrEcho(dialogue, playerUuid, villagerUuid);
               if (candidate != null) {
                  matchingDialogues.add(candidate);
               }
            }
         }
      }

      if (!matchingDialogues.isEmpty()) {
         ThreadLocalRandom random = ThreadLocalRandom.current();
         return matchingDialogues.get(random.nextInt(matchingDialogues.size()));
      } else {
         return null;
      }
   }

   /**
    * A significant node is told once per player-villager pair. Afterwards its
    * "<id>_echo" node speaks in its place, or the node simply stops coming up
    * when no echo is registered. Everything unflagged passes through.
    */
   private Dialogue rememberedOrEcho(Dialogue dialogue, UUID playerUuid, UUID villagerUuid) {
      if (dialogue.getMemoryTopic() == null || playerUuid == null || villagerUuid == null) {
         return dialogue;
      }

      if (!ConversationMemory.hasHeardConfession(playerUuid, villagerUuid, dialogue.getId())) {
         return dialogue;
      }

      return this.getDialogue(dialogue.getId() + "_echo");
   }

   public Dialogue getWeatherDialogue(ServerLevel world, BlockPos pos, boolean childOnly, int reputation) {
      boolean isRaining = Skies.isWet(world, pos);
      boolean isThundering = isRaining && world.isThundering();
      long timeOfDay = world.getOverworldClockTime() % 24000L;
      // Snow lines only where precipitation actually falls as snow. Previously the
      // snow greetings were unconditional candidates: "Snow's early this year" on a
      // clear day in a warm biome.
      boolean snowsHere = world.getBiome(pos).value().coldEnoughToSnow(pos, world.getSeaLevel());
      List<String> candidates = new ArrayList<>();
      if (isThundering) {
         candidates.add("weather_after_storm");
         candidates.add("weather_storm_1");
         candidates.add("weather_storm_2");
         candidates.add("weather_storm_3");
         candidates.add("weather_storm_child");
      } else if (isRaining) {
         if (snowsHere) {
            candidates.add("weather_snow");
            candidates.add("weather_first_frost");
            candidates.add("weather_snow_child");
            candidates.add("weather_snow_child_2");
         } else {
            candidates.add("weather_fog");
            candidates.add("weather_windy");
            candidates.add("weather_rain_1");
            candidates.add("weather_rain_2");
            candidates.add("weather_rain_3");
            candidates.add("weather_rain_4");
            candidates.add("weather_rain_child");
         }
      } else if (timeOfDay < 4000L) {
         candidates.add("weather_clear_morning");
         candidates.add("weather_dawn_1");
         candidates.add("weather_dawn_2");
         candidates.add("weather_clear_1");
         candidates.add("weather_clear_2");
         candidates.add("weather_rainbow");
         if (snowsHere) {
            candidates.add("weather_first_frost");
            candidates.add("weather_turning_cold");
         } else {
            candidates.add("weather_turning_warm");
         }
      } else if (timeOfDay >= 6000L && timeOfDay < 10000L) {
         candidates.add("weather_hot_day");
         candidates.add("weather_clear_3");
         candidates.add("weather_rainbow");
         if (!snowsHere) {
            candidates.add("weather_drought");
         }
      } else if (timeOfDay >= 11000L && timeOfDay < 13000L) {
         candidates.add("weather_dusk_1");
         candidates.add("weather_dusk_2");
      }

      ThreadLocalRandom rng = ThreadLocalRandom.current();
      Collections.shuffle(candidates, new Random(rng.nextLong()));

      for (String id : candidates) {
         Dialogue d = this.getDialogue(id);
         if (d != null && reputation >= d.getMinReputation() && reputation <= d.getMaxReputation()) {
            boolean isChildDialogue = id.contains("child");
            if (childOnly == isChildDialogue) {
               return d;
            }
         }
      }

      return null;
   }

   private Dialogue getPlotOwnerGreeting() {
      String[] greetingIds = new String[]{
         "plot_owner_greeting_1", "plot_owner_greeting_2", "plot_owner_greeting_3", "plot_owner_greeting_4", "plot_owner_greeting_5", "plot_owner_greeting_6"
      };
      return this.getDialogue(greetingIds[ThreadLocalRandom.current().nextInt(greetingIds.length)]);
   }

   /**
    * Picks a context-free IDLE_CHAT dialogue (profession idles, ontological
    * observations, standing gossip, child chatter). Event-gated idle entries
    * (gathering aftermath, village deaths, quest impact, neighbor lines,
    * weather, work-flow ids, emotional aftermath) are excluded here: each has
    * its own gate, and firing them as random chatter contradicts world state.
    */
   private Dialogue getIdleChatDialogue(int reputation, boolean isChild, String professionId, UUID playerUuid, UUID villagerUuid) {
      List<Dialogue> matching = new ArrayList<>();

      for (Dialogue dialogue : this.dialogueRegistry.values()) {
         if (dialogue.getType() == Dialogue.DialogueType.IDLE_CHAT
            && !dialogue.getId().endsWith("_echo")
            && reputation >= dialogue.getMinReputation()
            && reputation <= dialogue.getMaxReputation()
            && !this.replies.contains(dialogue.getId())
            && isFreeStandingIdleChat(dialogue.getId())) {
            boolean childDialogue = dialogue.getId().startsWith("child_") || "child".equals(dialogue.getProfession());
            if (childDialogue == isChild) {
               if (suitsTrade(dialogue, professionId)) {
                  Dialogue candidate = this.rememberedOrEcho(dialogue, playerUuid, villagerUuid);
                  if (candidate != null) {
                     matching.add(candidate);
                  }
               }
            }
         }
      }

      if (matching.isEmpty()) {
         return null;
      } else {
         return matching.get(ThreadLocalRandom.current().nextInt(matching.size()));
      }
   }

   /**
    * A villager-surplus trade opener ("Pulled more than I can use..."), matched
    * to this villager's own profession. Every reply on these leads into the
    * trade screen; buildFilteredResponses maps them to open_trade.
    */
   private Dialogue getTradeOfferDialogue(String professionId, int reputation) {
      List<Dialogue> matching = new ArrayList<>();

      for (Dialogue dialogue : this.dialogueRegistry.values()) {
         if (dialogue.getType() == Dialogue.DialogueType.TRADE_OFFER
            && reputation >= dialogue.getMinReputation()
            && reputation <= dialogue.getMaxReputation()) {
            String prof = dialogue.getProfession();
            if ("any".equals(prof) || professionId.equals(prof)) {
               matching.add(dialogue);
            }
         }
      }

      if (matching.isEmpty()) {
         return null;
      } else {
         return matching.get(ThreadLocalRandom.current().nextInt(matching.size()));
      }
   }

   private static final Set<String> PROFESSION_ID_PREFIXES = Set.of(
      "farmer", "librarian", "cleric", "armorer", "weaponsmith", "toolsmith", "butcher",
      "leatherworker", "mason", "cartographer", "fisherman", "fletcher", "shepherd", "nitwit"
   );

   private static boolean playerRecentlyReturnedFromDeath(ServerPlayer player) {
      for (RecentActionsMemory.PlayerAction action : RecentActionsMemory.getRecentActions(player)) {
         if (action.type == RecentActionsMemory.ActionType.DIED_AND_RETURNED) {
            return true;
         }
      }

      return false;
   }

   private static String inferProfessionFromDialogueId(String id) {
      int underscore = id.indexOf('_');
      if (underscore <= 0) {
         return null;
      } else {
         String prefix = id.substring(0, underscore);
         return PROFESSION_ID_PREFIXES.contains(prefix) ? prefix : null;
      }
   }

   /** The trade is told by the id where a line never named one, so a shepherd does not give the butcher's confession. */
   private static boolean suitsTrade(Dialogue dialogue, String professionId) {
      String trade = dialogue.getProfession() != null ? dialogue.getProfession() : inferProfessionFromDialogueId(dialogue.getId());
      return trade == null || "any".equals(trade) || "child".equals(trade) || trade.equals(professionId);
   }

   private static boolean isFreeStandingIdleChat(String id) {
      return id.contains("_idle_")
         || id.contains("_reality_")
         || id.equals("emotional_existential_crisis")
         || id.startsWith("idle_chat_")
         || id.startsWith("gossip_") && !id.startsWith("gossip_gathering_")
         || id.startsWith("child_secret_")
         || id.startsWith("child_ghost_")
         || id.startsWith("child_animal_")
         || id.startsWith("child_strange_")
         || id.startsWith("child_monster_")
         || id.startsWith("child_game_")
         || id.startsWith("child_observation_");
   }

   /**
    * Neighbor small talk for plot owners. Entries whose premise can be checked
    * are gated on it (storm damage on live bad weather, the cat complaint on an
    * actual player-owned cat nearby); the rest presume nothing unverifiable.
    */
   private Dialogue getNeighborDialogue(ServerLevel world, Villager villager, ServerPlayer player, int reputation, ThreadLocalRandom rng) {
      List<String> neighborIds = new ArrayList<>(List.of(
         "neighbor_comment_positive",
         "neighbor_comment_jealous",
         "neighbor_morning_chat",
         "neighbor_fence_comment",
         "neighbor_noise_complaint",
         "neighbor_borrowed_tools",
         "neighbor_shared_crops",
         "neighbor_plot_envy",
         "neighbor_market_day",
         "neighbor_suspicious"
      ));
      if (Skies.isWet(world, villager.blockPosition()) || world.isThundering()) {
         neighborIds.add("neighbor_storm_damage");
      }

      List<net.minecraft.world.entity.animal.feline.Cat> playerCats = world.getEntities(
         EntityTypeTest.forClass(net.minecraft.world.entity.animal.feline.Cat.class),
         new AABB(villager.blockPosition()).inflate(64.0),
         cat -> cat.isTame() && cat.isOwnedBy(player)
      );
      if (!playerCats.isEmpty()) {
         neighborIds.add("neighbor_cat_problem");
      }

      List<Dialogue> pool = new ArrayList<>();

      for (String id : neighborIds) {
         Dialogue d = this.getDialogue(id);
         if (d != null && reputation >= d.getMinReputation() && reputation <= d.getMaxReputation()) {
            pool.add(d);
         }
      }

      if (pool.isEmpty()) {
         return rng.nextDouble() < 0.7 ? this.getDialogue("neighbor_comment_positive") : this.getDialogue("neighbor_comment_jealous");
      } else {
         return pool.get(rng.nextInt(pool.size()));
      }
   }

   public void openMoodRefusal(ServerPlayer player, Villager villager, String refusalText) {
      DialogueStateManager.startDialogue(villager, player);
      String villagerName = VillageQuests.getNameManager().getName(villager);
      VillagerProfession prof = (VillagerProfession) villager.getVillagerData().profession().value();
      String profName = villager.isBaby() ? "child" : professionName(prof);
      int reputation = VillageQuests.getReputationManager()
         .getReputation(player, VillageQuests.getVillageManager().findNearestVillage(player.level(), villager.blockPosition()));
      String reputationBand = VillageQuests.getReputationManager().getReputationLevel(reputation);
      // Refusal pools are first-person lines or *emotes*; only third-person fragments
      // ("is busy talking to someone.") read correctly with the name prefixed.
      String displayText = refusalText.startsWith("is ") || refusalText.startsWith("looks ")
         ? villagerName + " " + refusalText
         : refusalText;
      this.responseActionIds.put(player.getUUID(), new ArrayList<>(List.of("cancel")));
      this.responseIndexMappings.put(player.getUUID(), List.of(-1));
      DialogueScreens.open(player,
         DialogueScreens.buildScreen(villager.getUUID(), villagerName, profName, displayText, "mood_refusal", reputationBand, List.of("I'll come back later."), List.of("cancel"))
      );
   }

   public void openTradeDirectly(ServerPlayer player, Villager villager) {
      DialogueStateManager.startDialogue(villager, player);
      String villagerName = VillageQuests.getNameManager().getName(villager);
      VillagerProfession prof = (VillagerProfession)villager.getVillagerData().profession().value();
      String profName = professionName(prof);
      int reputation = VillageQuests.getReputationManager()
         .getReputation(player, VillageQuests.getVillageManager().findNearestVillage(player.level(), villager.blockPosition()));
      String reputationBand = VillageQuests.getReputationManager().getReputationLevel(reputation);
      ThreadLocalRandom rng = ThreadLocalRandom.current();
      String[] brushOffGreetings = new String[]{
         "Do you want something?", "Let's just trade.", "I'm busy. What do you want?", "Hello. Are you here to trade?"
      };
      String greetingText = brushOffGreetings[rng.nextInt(brushOffGreetings.length)];
      String tradeText = DialogueContent.generateTradeText(villager, player, reputation);
      String cancelText = this.getCancelText(player.level(), villager, reputation);
      List<String> actionIds = new ArrayList<>(List.of("open_trade", "cancel"));
      this.responseActionIds.put(player.getUUID(), actionIds);
      this.responseIndexMappings.put(player.getUUID(), List.of(-1, -1));
      DialogueScreens.open(player,
         DialogueScreens.buildScreen(villager.getUUID(), villagerName, profName, greetingText, "trade_only", reputationBand, List.of(tradeText, cancelText), actionIds)
      );
   }

   public void openDialogue(ServerPlayer player, Villager villager) {
      DialogueStateManager.startDialogue(villager, player);
      ServerLevel world = player.level();
      Village village = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
      if (!this.progressActiveQuest(player, villager)) {
         if (!this.handleActiveQuestCompletion(player, villager, village)) {
            int reputation = VillageQuests.getReputationManager().getReputation(player, village);
            String reputationBand = VillageQuests.getReputationManager().getReputationLevel(reputation);
            String villagerName = VillageQuests.getNameManager().getName(villager);
            if (village != null && !villager.isBaby() && QuestChainSeeds.handleHoneyRecoveryGreeting(player, villager, villagerName, village)) {
               DialogueStateManager.endDialogue(villager.getUUID());
            } else if (!this.handleAbsenceEvents(player, villager, village, world, villagerName)) {
               boolean isChild = villager.isBaby();
               java.util.Optional<RandomKindnessHandler.KindnessResult> kindness = RandomKindnessHandler.tryRandomKindness(player, villager, villagerName, reputation, isChild);
               if (kindness.isPresent()) {
                  RandomKindnessHandler.KindnessResult k = kindness.get();
                  VillagerProfession kindProf = (VillagerProfession) villager.getVillagerData().profession().value();
                  String kindProfName = isChild ? "child" : professionName(kindProf);
                  // Gift is given immediately: no accept/decline
                  InventoryHelper.give(player, k.gift().copy());
                  net.minecraft.world.item.Item giftItem = k.gift().getItem();
                  DialogueScreens.ItemHint giftHint = DialogueScreens.ItemHint.give(giftItem, k.gift().getCount());
                  this.responseActionIds.put(player.getUUID(), new ArrayList<>(List.of("cancel")));
                  this.responseIndexMappings.put(player.getUUID(), List.of(-1));
                  DialogueScreens.open(player,
                     DialogueScreens.buildScreen(villager.getUUID(), villagerName, kindProfName, k.message(), "kindness_gift", reputationBand, List.of("Thank you."), List.of("cancel"), giftHint)
                  );
               } else {
                  long timeOfDay = world.getOverworldClockTime() % 24000L;
                  boolean isNight = timeOfDay >= 13000L && timeOfDay < 23000L;
                  ThreadLocalRandom rng = ThreadLocalRandom.current();
                  // Selected before the meeting is recorded: it is what hands back the
                  // first-encounter node, whose replies every first-meeting line is written for.
                  DialogueManager.GreetingResult greetingResult = this.selectGreeting(player, villager, village, world, reputation, isChild, isNight);
                  for (int reroll = 0; reroll < 2 && this.heardLately.opening(player.getUUID(), greetingResult.greeting.getId())
                     && !isEventGreeting(greetingResult.greeting); reroll++) {
                     greetingResult = this.selectGreeting(player, villager, village, world, reputation, isChild, isNight);
                  }
                  boolean firstMeeting = !isChild && this.isFirstMeeting(player.getUUID(), villager.getUUID());
                  Openings.Opening opening = this.chooseOpening(
                     player, villager, village, world, reputation, isChild, firstMeeting, villagerName, greetingResult.greeting, rng
                  );
                  String manner = firstMeeting || opening.bare() ? null : this.chooseManner(player, villager, village, opening, rng);
                  String dialogueText = manner != null ? manner + " " + opening.text() : opening.text();
                  // The generated openers answer through their own nodes; a registered
                  // greeting keeps its authored replies and the once-a-day rule.
                  boolean answersOpening = opening.node().getId().startsWith("open_");
                  boolean hadClueText = opening.node() == this.getDialogue(Openings.Kind.CLUE.id);
                  DialogueManager.FilteredResponses responses = this.buildFilteredResponses(
                     opening.node(), villager, player, village, world, reputation, hadClueText, answersOpening, opening.walkAway()
                  );
                  this.responseIndexMappings.put(player.getUUID(), responses.originalIndices);
                  this.customDialogueOptions.put(player.getUUID(), responses.customOptionIds);
                  this.responseActionIds.put(player.getUUID(), responses.actionIds);
                  this.heardLately.record(player.getUUID(), opening.node().getId(), responses.conversationLabels());
                  VillagerProfession profession = (VillagerProfession)villager.getVillagerData().profession().value();
                  Identifier profKey = BuiltInRegistries.VILLAGER_PROFESSION.getKey(profession);
                  String professionName = isChild ? "child" : (profKey != null ? profKey.getPath() : "none");
                  LOGGER.info("[VQ] Sending dialogue screen to {} for {}", player.getName().getString(), villagerName);
                  DialogueScreens.open(player,
                     DialogueScreens.buildScreen(villager.getUUID(), villagerName, professionName, dialogueText, opening.node().getId(), reputationBand,
                        responses.texts, responses.actionIds)
                  );
                  this.recordConversationTopic(player.getUUID(), villager.getUUID(), firstMeeting, isNight, opening, greetingResult.hasQuests);
               }
            }
         }
      }
   }

   private void recordConversationTopic(UUID playerUuid, UUID villagerUuid, boolean firstMeeting, boolean isNight, Openings.Opening opening, boolean hasQuests) {
      // A significant node outranks everything else that happened this talk:
      // hearing the confession IS the conversation, and marking it heard is
      // what lets the echo speak next time.
      Dialogue node = opening.node();
      String greetingId = node.getId();
      if (node.getMemoryTopic() != null) {
         ConversationMemory.recordConfession(playerUuid, villagerUuid, greetingId);
         ConversationMemory.recordTopic(
            playerUuid,
            villagerUuid,
            "lore".equals(node.getMemoryTopic())
               ? ConversationMemory.ConversationTopic.LORE_SHARED
               : ConversationMemory.ConversationTopic.DEEP_MOMENT
         );
         return;
      }

      ConversationMemory.ConversationTopic topic;
      if (firstMeeting) {
         topic = ConversationMemory.ConversationTopic.FIRST_MEETING;
      } else if (opening.topic() != null) {
         topic = opening.topic();
      } else if (greetingId.startsWith("weather_")) {
         topic = ConversationMemory.ConversationTopic.WEATHER;
      } else if (greetingId.startsWith("gathering_") || greetingId.startsWith("gossip_gathering_")) {
         topic = ConversationMemory.ConversationTopic.GATHERING;
      } else if (isNight) {
         topic = ConversationMemory.ConversationTopic.NIGHT_VISIT;
      } else if (hasQuests) {
         topic = ConversationMemory.ConversationTopic.QUEST_GIVEN;
      } else {
         topic = ConversationMemory.ConversationTopic.REFUSED_WORK;
      }

      ConversationMemory.recordTopic(playerUuid, villagerUuid, topic);
   }

   private boolean progressActiveQuest(ServerPlayer player, Villager villager) {
      if (this.offerDelivery(player, villager) || this.offerGoods(player, villager)) return true;
      replaceLostReply(player, villager);

      VillagerQuest activeQuest = ActiveQuestManager.getQuestFrom(player, villager.getUUID());
      if (activeQuest instanceof MysteryQuest mysteryQuest) {
         if (!mysteryQuest.getVillagerUuid().equals(villager.getUUID())) {
            if (mysteryQuest.getCluesInvestigated() < 3) {
               String witnessName = VillageQuests.getNameManager().getName(villager);
               int clueNumber = mysteryQuest.getCluesInvestigated() + 1;
               String clueLine = MysteryQuest.getClueDialogue(
                  mysteryQuest.getMysteryType(), clueNumber, mysteryQuest.getTargetDescription(), mysteryQuest.getCulpritName(), witnessName
               );
               mysteryQuest.investigateClue();
               this.pendingClueText.put(player.getUUID(), clueLine);
               return false;
            }
         } else if (mysteryQuest.isClueFound() && !mysteryQuest.isMysteryConfronted()) {
            if (mysteryQuest.isInAccusationPhase() && !mysteryQuest.isAccusationMade()) {
               this.sendMysteryAccusation(player, villager, mysteryQuest);
               return true;
            }

            if (!mysteryQuest.isInAccusationPhase()) {
               mysteryQuest.confrontCulprit();
               mysteryQuest.solveMystery();
            }
         }
      }

      return false;
   }

   private static DialogueQuest deliveryTo(ServerPlayer player, Villager villager) {
      return ActiveQuestManager.getQuestTo(player, villager.getUUID(), DialogueQuest.class, quest -> quest.hasDeliveryItem(player));
   }

   private static void replaceLostReply(ServerPlayer player, Villager villager) {
      for (VillagerQuest carried : ActiveQuestManager.getActiveQuests(player)) {
         // Not getQuestTo: with the message delivered, the quest leads back to its asker.
         if (carried instanceof DialogueQuest quest && villager.getUUID().equals(quest.getTargetVillagerUuid()) && quest.lostTheReply(player)) {
            quest.giveAgain(player);
            justfatlard.village_quests.util.VillagerVoice.queue(player, villager.getUUID(), VillageQuests.getNameManager().getName(villager),
               "Did you lose my reply to " + quest.getRequesterName() + "? Never mind, I've written it again. Here!");
         }
      }
   }

   private static VillagerQuest goodsTo(ServerPlayer player, Villager villager) {
      return ActiveQuestManager.getQuestTo(player, villager.getUUID(), VillagerQuest.class, quest -> quest.canHandInTo(player, villager.getUUID()));
   }

   /** Goods one villager asked the player to bring to this one, taken here rather than by whoever asked. */
   private boolean offerGoods(ServerPlayer player, Villager villager) {
      VillagerQuest quest = goodsTo(player, villager);
      if (quest == null || quest.getSubmissionItem() == null || !quest.canHandInTo(player, villager.getUUID())) return false;

      Village village = VillageQuests.getVillageManager().findNearestVillage(player.level(), villager.blockPosition());
      int reputation = VillageQuests.getReputationManager().getReputation(player, village);
      Item goods = quest.getSubmissionItem();
      int count = quest.getSubmissionAmount();
      String label = "Here, " + (count > 1 ? count + " " : "") + goods.getName(goods.getDefaultInstance()).getString()
         + " from " + quest.getRequesterName() + ".";
      List<String> actionIds = List.of(HAND_TO_RECIPIENT, "cancel");
      this.responseActionIds.put(player.getUUID(), new ArrayList<>(actionIds));
      this.responseIndexMappings.put(player.getUUID(), List.of(-1, -1));
      DialogueScreens.open(player,
         DialogueScreens.buildScreen(villager.getUUID(), VillageQuests.getNameManager().getName(villager),
            professionName((VillagerProfession)villager.getVillagerData().profession().value()),
            "Is that for me? From " + quest.getRequesterName() + "?", "delivery_offer",
            VillageQuests.getReputationManager().getReputationLevel(reputation),
            List.of(this.getCancelText(player.level(), villager, reputation)), actionIds, null,
            DialogueScreens.TurnIn.of(goods, count, label))
      );
      return true;
   }

   private boolean offerDelivery(ServerPlayer player, Villager villager) {
      DialogueQuest dialogueQuest = deliveryTo(player, villager);
      if (dialogueQuest != null) {
            if (!dialogueQuest.hasDeliveryItem(player)) {
               // Nothing to hand over is no reason to keep them from their own business with the player.
               if (ActiveQuestManager.getQuestFrom(player, villager.getUUID()) != null) return false;

               String tName = VillageQuests.getNameManager().getName(villager);
               String profN = villager.isBaby()
                  ? "child"
                  : professionName((VillagerProfession)villager.getVillagerData().profession().value());
               int rep = VillageQuests.getReputationManager()
                  .getReputation(player, VillageQuests.getVillageManager().findNearestVillage(player.level(), villager.blockPosition()));
               String repBand = VillageQuests.getReputationManager().getReputationLevel(rep);
               String cancelText = this.getCancelText(player.level(), villager, rep);
               this.responseActionIds.put(player.getUUID(), new ArrayList<>(List.of("cancel")));
               this.responseIndexMappings.put(player.getUUID(), List.of(-1));
               DialogueScreens.open(player,
                  DialogueScreens.buildScreen(villager.getUUID(), tName, profN,
                     "You haven't got it with you! Come back when you have.",
                     "delivery_empty", repBand, List.of(cancelText), List.of("cancel"))
               );
               return true;
            }

            // Offered, not performed. Walking into range used to hand the thing
            // over by itself, which meant the one moment the quest is about
            // happened to the player rather than being done by them.
            String tName = VillageQuests.getNameManager().getName(villager);
            String profN = villager.isBaby()
               ? "child"
               : professionName((VillagerProfession)villager.getVillagerData().profession().value());
            int rep = VillageQuests.getReputationManager()
               .getReputation(player, VillageQuests.getVillageManager().findNearestVillage(player.level(), villager.blockPosition()));
            String repBand = VillageQuests.getReputationManager().getReputationLevel(rep);
            String cancelText = this.getCancelText(player.level(), villager, rep);

            this.responseActionIds.put(player.getUUID(), new ArrayList<>(List.of(DELIVER_DIALOGUE_ITEM, "cancel")));
            this.responseIndexMappings.put(player.getUUID(), List.of(-1, -1));

            Item carried = dialogueQuest.getCarriedItem();
            if (carried != null) {
               DialogueScreens.open(player,
                  DialogueScreens.buildScreen(villager.getUUID(), tName, profN,
                     dialogueQuest.getDeliveryPrompt(), "delivery_offer", repBand,
                     List.of(cancelText), List.of(DELIVER_DIALOGUE_ITEM, "cancel"), null,
                     DialogueScreens.TurnIn.of(carried, 1, dialogueQuest.getDeliveryLabel()))
               );
            } else {
               // No item to draw, which only happens to a quest that started before
               // messages were things you hold. Still a button: the point is that
               // handing it over is a decision, not proximity.
               DialogueScreens.open(player,
                  DialogueScreens.buildScreen(villager.getUUID(), tName, profN,
                     dialogueQuest.getDeliveryPrompt(), "delivery_offer", repBand,
                     List.of(dialogueQuest.getDeliveryLabel(), cancelText), List.of(DELIVER_DIALOGUE_ITEM, "cancel"))
               );
            }
            return true;
      }

      return false;
   }

   private boolean handleActiveQuestCompletion(ServerPlayer player, Villager villager, Village village) {
      VillagerQuest activeQuest = ActiveQuestManager.getQuestFrom(player, villager.getUUID());
      if (activeQuest != null && activeQuest.getVillagerUuid() != null && activeQuest.getVillagerUuid().equals(villager.getUUID())) {
         String villagerName = VillageQuests.getNameManager().getName(villager);
         ThreadLocalRandom rng = ThreadLocalRandom.current();
         int reputation = VillageQuests.getReputationManager().getReputation(player, village);
         String reputationBand = VillageQuests.getReputationManager().getReputationLevel(reputation);
         VillagerProfession prof = (VillagerProfession)villager.getVillagerData().profession().value();
         String profName = villager.isBaby() ? "child" : professionName(prof);
         boolean canComplete = activeQuest.canHandInTo(player, villager.getUUID());
         LoggerFactory.getLogger("VillageQuests")
            .debug(
               "[VQ] Quest from {}: type={}, canComplete={}, questClass={}",
               new Object[]{villagerName, activeQuest.getType(), canComplete, activeQuest.getClass().getSimpleName()}
            );
         if (canComplete) {
            boolean justAccepted = ActiveQuestManager.consumeAlreadyHadItems(player.getUUID());
            String promptText;
            if (justAccepted) {
               String[] alreadyLines = new String[]{
                  "Oh, you've already got one! That was quick.",
                  "Wait, you had it all along? Ha! Can I have it?",
                  "You've got it already! Can I have it, please?",
                  "Oh, you've got it with you! Would you give it to me?"
               };
               promptText = alreadyLines[rng.nextInt(alreadyLines.length)];
            } else if (activeQuest instanceof DialogueQuest) {
               String[] dialogueReadyLines = new String[]{
                  "Did you talk to them? What did they say?", "You're back! How did it go?", "What happened?", "Did you find them?"
               };
               promptText = dialogueReadyLines[rng.nextInt(dialogueReadyLines.length)];
            } else if (activeQuest instanceof MobEventQuest) {
               String[] mobReadyLines = new String[]{
                  "Is it over? Thank you so much!",
                  "You did it! I feel so much safer now.",
                  "You're back, and you're not hurt! Thank goodness.",
                  "It's quiet now. Did you do it?"
               };
               promptText = mobReadyLines[rng.nextInt(mobReadyLines.length)];
            } else if (activeQuest.getSubmissionItem() == null) {
               String[] doneLines = new String[]{
                  "Is it done? Thank you so much!",
                  "You've finished it! That's wonderful.",
                  "You're back! Is it all done?"
               };
               promptText = doneLines[rng.nextInt(doneLines.length)];
            } else {
               String[] readyLines = new String[]{
                  "Did you get it? Let me see!",
                  "Is that it? It looks just right!",
                  "You're back, and you've got it! Thank you.",
                  "Is that for me? It's just what I need!"
               };
               promptText = readyLines[rng.nextInt(readyLines.length)];
            }

            Item needItemForPrompt = activeQuest.getSubmissionItem();
            DialogueScreens.ItemHint submitHint = needItemForPrompt != null
               ? DialogueScreens.ItemHint.need(needItemForPrompt, activeQuest.getSubmissionAmount())
               : null;

            String[] submitVariants;
            if (activeQuest instanceof DialogueQuest) {
               submitVariants = new String[]{"Tell them what happened.", "I talked to them.", "It's done."};
            } else if (activeQuest instanceof MobEventQuest) {
               submitVariants = new String[]{"I've dealt with it.", "It's done.", "You're safe now."};
            } else if (activeQuest.getSubmissionItem() == null) {
               submitVariants = new String[]{"It's done.", "Yes, it's all done!", "I've finished it."};
            } else {
               submitVariants = new String[]{"Here it is.", "Here you go.", "It's yours.", "Take it."};
            }

            String submitText = submitVariants[rng.nextInt(submitVariants.length)];

            String cancelText = this.getCancelText(player.level(), villager, reputation);
            boolean isMisnomerSubmit = activeQuest instanceof MisnomerQuest;
            String quitText;
            if (isMisnomerSubmit) {
               String[] mQuit = new String[]{"Actually, I can't do this.", "No. I've changed my mind.", "I shouldn't have said yes."};
               quitText = mQuit[rng.nextInt(mQuit.length)];
            } else {
               String[] nQuit = new String[]{"I can't finish this. Sorry.", "I have to give up on this one."};
               quitText = nQuit[rng.nextInt(nQuit.length)];
            }

            List<String> actionIds = new ArrayList<>(List.of("submit_quest_items", "abandon_quest", "cancel"));
            this.responseActionIds.put(player.getUUID(), actionIds);
            this.responseIndexMappings.put(player.getUUID(), List.of(-1, -1, -1));
            if (needItemForPrompt != null) {
               // Item turn-ins get a pinned, icon-carrying button (response
               // index 0 = submit, same action mapping) so handing the goods
               // over is impossible to miss; quit/cancel scroll below it
               String turnInItemName = needItemForPrompt
                  .getName(new net.minecraft.world.item.ItemStack(needItemForPrompt)).getString();
               int turnInCount = activeQuest.getSubmissionAmount();
               // A reply is not goods. "Here - the Paper you asked for" is what the
               // generic label made of it.
               String turnInLabel = activeQuest instanceof DialogueQuest
                  ? submitText
                  : "Here, the " + (turnInCount > 1 ? turnInCount + " " : "") + turnInItemName + " you asked for.";
               DialogueScreens.open(player,
                  DialogueScreens.buildScreen(villager.getUUID(), villagerName, profName, promptText,
                     "quest_submit", reputationBand, List.of(quitText, cancelText), actionIds, null,
                     DialogueScreens.TurnIn.of(needItemForPrompt, turnInCount, turnInLabel))
               );
            } else {
               DialogueScreens.open(player,
                  DialogueScreens.buildScreen(villager.getUUID(), villagerName, profName, promptText, "quest_submit", reputationBand, List.of(submitText, quitText, cancelText), actionIds, submitHint)
               );
            }
            return true;
         } else {
            boolean isMisnomer = activeQuest instanceof MisnomerQuest;
            String waitingText;
            if (activeQuest instanceof CreationQuest creationQuest) {
               String hint = creationQuest.getProgressHint(player);
               if (hint != null) {
                  waitingText = hint;
               } else {
                  String[] creationWaitingLines = new String[]{
                     "You haven't started yet, have you? Take your time.",
                     "It isn't finished yet, but I'm sure you'll get there.",
                     "I still need it, but there's no hurry."
                  };
                  waitingText = creationWaitingLines[rng.nextInt(creationWaitingLines.length)];
               }
            } else if (activeQuest instanceof MysteryQuest mysteryWait) {
               if (mysteryWait.getCluesInvestigated() < 3) {
                  String[] mysteryWaitLines = new String[]{
                     "Have you talked to anybody yet? Somebody must know something.",
                     "Go and ask some of the others. One of them must have seen something.",
                     "Please ask around the village. I need to know what happened!",
                     "Haven't you found anything out yet? Keep asking!"
                  };
                  waitingText = mysteryWaitLines[rng.nextInt(mysteryWaitLines.length)];
               } else {
                  String[] mysteryReadyLines = new String[]{
                     "You've asked everybody now. Who do you think did it?", "Did you find out who it was? Tell me!"
                  };
                  waitingText = mysteryReadyLines[rng.nextInt(mysteryReadyLines.length)];
               }
            } else if (activeQuest instanceof MobEventQuest) {
               String[] mobWaitLines = new String[]{
                  "Are they still out there? Be careful!",
                  "They're still there! I can hear them.",
                  "They haven't gone yet. Please hurry!",
                  "I'm too scared to go outside. Please be careful!"
               };
               waitingText = mobWaitLines[rng.nextInt(mobWaitLines.length)];
            } else if (activeQuest instanceof DialogueQuest lost && lost.lostOnTheWay(player)) {
               lost.giveAgain(player);
               waitingText = "Did you lose what I gave you for " + lost.getTargetVillagerName() + "? Never mind, here's another one!";
            } else if (activeQuest instanceof DialogueQuest lost && lost.lostTheReply(player)) {
               waitingText = "Did you lose the reply? Go and see " + lost.getTargetVillagerName() + " again, and they'll write you another one.";
            } else if (activeQuest instanceof DialogueQuest) {
               String[] dialogueWaitLines = new String[]{
                  "Have you talked to them yet? They're waiting for you.",
                  "You haven't been to see them yet! Please go and talk to them.",
                  "Please go and talk to them soon.",
                  "They're expecting you. Go and talk to them!"
               };
               waitingText = dialogueWaitLines[rng.nextInt(dialogueWaitLines.length)];
            } else if (activeQuest.getProgressHint(player) instanceof String hint) {
               waitingText = hint;
            } else if (activeQuest.getSubmissionItem() == null) {
               String[] notDoneLines = new String[]{
                  "It isn't done yet, but there's no rush.",
                  "Is it done? No? That's all right, I'll wait.",
                  "It's not quite finished yet. Keep going!"
               };
               waitingText = notDoneLines[rng.nextInt(notDoneLines.length)];
            } else {
               String[] waitingLines = new String[]{
                  "Haven't you got it yet? That's all right, I'll wait.",
                  "Are you still looking? There's no rush.",
                  "Not yet? I'll be here.",
                  "Did you have any luck? No? Keep trying!",
                  "Have you got it yet? Don't forget about me!"
               };
               waitingText = waitingLines[rng.nextInt(waitingLines.length)];
            }

            if (rng.nextDouble() < 0.5) {
               waitingText = WAITING_OPENERS[rng.nextInt(WAITING_OPENERS.length)] + waitingText;
            }

            String quitText;
            if (isMisnomer) {
               String[] misnomerQuitVariants = new String[]{
                  "I've thought about it, and I can't do this.",
                  "I'm not going to do this. I've changed my mind.",
                  "No. I shouldn't have said yes.",
                  "I can't do it. I'm sorry I said yes."
               };
               quitText = misnomerQuitVariants[rng.nextInt(misnomerQuitVariants.length)];
            } else {
               String[] normalQuitVariants = new String[]{
                  "I can't finish this. Sorry.",
                  "I'm going to have to give up on this one.",
                  "I'm too busy to finish this. Sorry.",
                  "This is too hard for me. Sorry."
               };
               quitText = normalQuitVariants[rng.nextInt(normalQuitVariants.length)];
            }

            String cancelText = this.getCancelText(player.level(), villager, reputation);
            List<String> waitingTexts = new ArrayList<>();
            List<String> waitingActionIds = new ArrayList<>();
            if (activeQuest instanceof MisnomerQuest misnomer) addMisnomerHandovers(player, misnomer, waitingTexts, waitingActionIds);
            waitingTexts.addAll(List.of(quitText, cancelText));
            waitingActionIds.addAll(List.of("abandon_quest", "cancel"));
            this.responseActionIds.put(player.getUUID(), new ArrayList<>(waitingActionIds));
            this.responseIndexMappings.put(player.getUUID(), java.util.Collections.nCopies(waitingActionIds.size(), -1));
            DialogueScreens.open(player,
               DialogueScreens.buildScreen(villager.getUUID(), villagerName, profName, waitingText, "quest_waiting", reputationBand, waitingTexts, waitingActionIds)
            );
            return true;
         }
      } else {
         return false;
      }
   }

   /** What a misnamed quest can be ended with besides walking away: what was asked for, or something better. */
   private static void addMisnomerHandovers(ServerPlayer player, MisnomerQuest misnomer, List<String> texts, List<String> actionIds) {
      if (misnomer.canTeachSafely(player)) {
         texts.add(withItem(misnomer.getTeachSafelyLabel(), misnomer.getSafetyItem()));
         actionIds.add("teach_safely");
      }
      if (misnomer.canDeliverItem(player)) {
         texts.add(withItem(misnomer.getDeliverItemLabel(), misnomer.getDeliveryItem()));
         actionIds.add("deliver_misnomer_item");
      }
   }

   private static String withItem(String label, Item item) {
      return item == null ? label : label + " (" + item.getName(item.getDefaultInstance()).getString() + ")";
   }

   private boolean handleAbsenceEvents(ServerPlayer player, Villager villager, Village village, ServerLevel world, String villagerName) {
      ThreadLocalRandom rng = ThreadLocalRandom.current();
      List<String> absenceEvents = AbsenceEventGenerator.getAbsenceEvents(player, village);
      if (!absenceEvents.isEmpty()) {
         String event = AbsenceEventGenerator.consumeNextEvent(player, village);
         if (event != null) {
            boolean isFirstEvent = !AbsenceEventGenerator.hasPendingEvents(player, village);
            String absenceText;
            if (absenceEvents.size() != 1 && !isFirstEvent) {
               absenceText = "And there's more! " + event;
            } else {
               String[] absenceOpeners = new String[]{
                  "You've been away for a while! ",
                  "Things have happened while you were away. ",
                  "Where have you been? ",
                  "You missed a few things. ",
                  "I haven't seen you for ages! "
               };
               String opener = absenceOpeners[ThreadLocalRandom.current().nextInt(absenceOpeners.length)];
               absenceText = opener + event;
            }

            // One exit, not a menu. The old options graded the player's sympathy
            // (+0/+1/+2) and offered "Go on." with nothing behind it - clicking
            // any of them closed the screen silently. Any further events arrive
            // on the next greeting as "Oh, also --", which was always the real
            // continuation mechanism.
            String[] absenceExits = new String[]{
               "I should have been here.",
               "I'm here now.",
               "I'm sorry I missed that.",
               "I'll stay longer this time.",
               "Thank you for telling me.",
               "I didn't know that."
            };
            Dialogue absenceDialogue = new Dialogue("absence_event", absenceText, -999, 999, Dialogue.DialogueType.GREETING)
               .walkAway(absenceExits[rng.nextInt(absenceExits.length)]);
            this.sendDialogue(player, villager, absenceDialogue);
            return true;
         }
      }

      return false;
   }

   private DialogueManager.GreetingResult selectGreeting(
      ServerPlayer player, Villager villager, Village village, ServerLevel world, int reputation, boolean isChild, boolean isNight
   ) {
      ThreadLocalRandom rng = ThreadLocalRandom.current();
      boolean ownsPlot = false;
      boolean canOfferPlot = false;
      if (VillageQuests.getPlotManager() != null && village != null) {
         ownsPlot = VillageQuests.getPlotManager().ownsPlotInVillage(world, player.getUUID(), village);
         if (!ownsPlot && PlotPurchaseQuest.canOfferPlot(reputation)) {
            List<PlotManager.Plot> availablePlots = VillageQuests.getPlotManager().getAvailablePlots(world, village);
            canOfferPlot = !availablePlots.isEmpty();
         }
      }

      Dialogue greeting;
      boolean hasQuests;
      if (isChild) {
         if (WitnessedDeathTracker.getVillageGriefName() != null && rng.nextDouble() < 0.4) {
            Dialogue deathDialogue = this.getDialogue("village_death_child");
            if (deathDialogue != null) {
               return new DialogueManager.GreetingResult(deathDialogue, false);
            }
         }

         if (rng.nextDouble() < 0.2) {
            Dialogue weatherDialogue = this.getWeatherDialogue(world, villager.blockPosition(), true, reputation);
            if (weatherDialogue != null) {
               return new DialogueManager.GreetingResult(weatherDialogue, false);
            }
         }

         if (isNight && rng.nextDouble() < 0.3) {
            Dialogue nightDialogue = this.getNightSpecialDialogue(reputation, true, "child", player.getUUID(), villager.getUUID());
            greeting = nightDialogue != null ? nightDialogue : this.getChildGreetingDialogue(reputation);
         } else if (rng.nextDouble() < 0.3) {
            Dialogue childIdle = this.getIdleChatDialogue(reputation, true, "child", player.getUUID(), villager.getUUID());
            greeting = childIdle != null ? childIdle : this.getChildGreetingDialogue(reputation);
         } else {
            greeting = this.getChildGreetingDialogue(reputation);
         }

         hasQuests = false;
      } else {
         Set<UUID> playerMet = this.metVillagers.getOrDefault(player.getUUID(), java.util.Collections.emptySet());
         boolean hasMetThisVillager = playerMet.contains(villager.getUUID());
         if (!hasMetThisVillager) {
            greeting = this.getFirstEncounterGreeting();
         } else if (ownsPlot && rng.nextDouble() < 0.3) {
            greeting = this.getPlotOwnerGreeting();
         } else if (canOfferPlot && rng.nextDouble() < 0.2) {
            greeting = this.getDialogue("plot_offer");
         } else if (ownsPlot && rng.nextDouble() < 0.15) {
            greeting = this.getNeighborDialogue(world, villager, player, reputation, rng);
         } else if (village != null && VillagerGatheringSystem.hadRecentGathering(world, village.getId()) && rng.nextDouble() < 0.3) {
            if (VillagerGatheringSystem.didPlayerAttendRecently(world, village.getId(), player.getUUID())) {
               greeting = this.getGatheringAttendedGreeting();
            } else if (VillagerGatheringSystem.didPlayerMissRecently(world, village.getId(), player.getUUID())) {
               greeting = this.getGatheringMissedGreeting();
            } else {
               greeting = this.getGatheringGossip();
            }

            if (greeting == null) {
               greeting = this.getGreetingDialogue(reputation);
            }
         } else if (WitnessedDeathTracker.isGrieving(villager.getUUID()) && rng.nextDouble() < 0.35) {
            String[] deathIds = new String[]{"village_death_1", "village_death_2", "village_death_3", "village_death_4", "village_death_quiet"};
            Dialogue deathDialogue = this.getDialogue(deathIds[rng.nextInt(deathIds.length)]);
            greeting = deathDialogue != null ? deathDialogue : this.getGreetingDialogue(reputation);
         } else if (playerRecentlyReturnedFromDeath(player) && rng.nextDouble() < 0.3) {
            Dialogue reliefDialogue = this.getDialogue("emotional_relief");
            greeting = reliefDialogue != null && reputation >= reliefDialogue.getMinReputation()
               ? reliefDialogue
               : this.getGreetingDialogue(reputation);
         } else if (rng.nextDouble() < 0.2) {
            Dialogue weatherDialogue = this.getWeatherDialogue(world, villager.blockPosition(), false, reputation);
            greeting = weatherDialogue != null ? weatherDialogue : this.getGreetingDialogue(reputation);
         } else if (isNight && rng.nextDouble() < 0.25) {
            Dialogue nightDialogue = this.getNightSpecialDialogue(reputation, false, professionName((VillagerProfession)villager.getVillagerData().profession().value()), player.getUUID(), villager.getUUID());
            greeting = nightDialogue != null ? nightDialogue : this.getGreetingDialogue(reputation);
         } else {
            String impactId = village != null ? QuestImpactTracker.getEligibleImpactDialogue(village.getId()) : null;
            Dialogue impactDialogue = impactId != null ? this.getDialogue(impactId) : null;
            if (impactDialogue != null && reputation >= impactDialogue.getMinReputation()) {
               greeting = impactDialogue;
            } else {
               String greetProfId = professionName((VillagerProfession)villager.getVillagerData().profession().value());
               boolean greetHasProfession = !"none".equals(greetProfId) && !"nitwit".equals(greetProfId);
               double greetRoll = rng.nextDouble();
               if (greetHasProfession && ReputationBand.getBand(reputation).canTrade() && greetRoll < 0.08) {
                  // Rare surplus opener: the villager brings up their own goods
                  Dialogue tradeOffer = this.getTradeOfferDialogue(greetProfId, reputation);
                  greeting = tradeOffer != null ? tradeOffer : this.getGreetingDialogue(reputation);
               } else if (greetRoll < 0.38) {
                  Dialogue idleChat = this.getIdleChatDialogue(reputation, false, greetProfId, player.getUUID(), villager.getUUID());
                  greeting = idleChat != null ? idleChat : this.getGreetingDialogue(reputation);
               } else {
                  greeting = this.getGreetingDialogue(reputation);
               }
            }
         }

         hasQuests = !ActiveQuestManager.hasActiveQuest(player) || canOfferPlot;
      }

      return new DialogueManager.GreetingResult(greeting, hasQuests);
   }

   /**
    * One voice per opening. A villager with something to say says that thing
    * and only that thing; the greeting they would otherwise have given keeps
    * for another day. For a long time every one of these was glued in front of
    * the next, so a villager could open with an accusation, a weather complaint
    * and a question about bees in one breath, and the buttons answered the bees.
    *
    * <p>Candidates are tried in the order a person would raise them: what is
    * between us first (a held reaction, a secret, what you just did, what they
    * remember), then what the village has been through, then the light stuff,
    * then the world, then whatever greeting came up. Every candidate keeps the
    * gate it always had; what changed is that they no longer stack.
    */
   private Openings.Opening chooseOpening(
      ServerPlayer player, Villager villager, Village village, ServerLevel world, int reputation, boolean isChild, boolean firstMeeting,
      String villagerName, Dialogue greeting, ThreadLocalRandom rng
   ) {
      UUID playerId = player.getUUID();
      UUID villagerId = villager.getUUID();
      String profId = professionName((VillagerProfession)villager.getVillagerData().profession().value());
      // Asked up front for its bookkeeping (last seen, absence) whether or not
      // the line is the one used.
      String loreLine = ContextualLoreManager.getContextualLore(villager, player, reputation, village != null ? village.getCenter() : null);

      String clue = this.pendingClueText.remove(playerId);
      if (clue != null) {
         return Openings.of(Openings.Kind.CLUE, clue);
      }

      if (firstMeeting) {
         return Openings.Opening.greeting(greeting, DialogueContent.getFirstMeetingGreeting(villagerName, profId), null);
      }

      // Held since you did the work. Joined only among themselves: one villager
      // on one subject, which is your work.
      List<List<String>> held = justfatlard.village_quests.util.VillagerVoice.drain(player, villagerId);
      if (!held.isEmpty()) {
         List<String> lines = new ArrayList<>();
         held.forEach(lines::addAll);
         return Openings.of(Openings.Kind.HELD, String.join(" ", lines));
      }

      if (!isChild) {
         String probeText = this.getSecretProbe(villager, player, world);
         if (probeText != null) {
            this.pendingSecretProbe.put(playerId, true);
            return Openings.of(Openings.Kind.SECRET, probeText);
         }

         if (reputation >= 75 && !PLAYER_SECRETS.containsKey(playerId) && village != null && rng.nextDouble() < 0.03) {
            String confiding = this.tryConfideSecret(villager, player, world, village);
            if (confiding != null) {
               this.pendingSecretConfide.put(playerId, true);
               return Openings.of(Openings.Kind.SECRET, confiding);
            }
         }

         if (ActiveQuestManager.getQuestTo(player, villagerId, RedirectQuest.class, quest -> true) instanceof RedirectQuest redirectQuest) {
            String referrerName = redirectQuest.getRequesterName();
            String[] referralAcknowledgments = new String[]{
               referrerName + " sent you? That was kind of them!",
               "Oh, " + referrerName + " told you to come? Good! I do need some help.",
               "Oh, did " + referrerName + " send you? Well, since you're here, there is something.",
               referrerName + " told you about me? Good! I could do with some help."
            };
            return Openings.of(Openings.Kind.REFERRAL, referralAcknowledgments[rng.nextInt(referralAcknowledgments.length)]);
         }
      }

      RecentActionsMemory.PlayerAction recent = RecentActionsMemory.mostSignificant(player);
      if (recent != null) {
         Openings.Opening did = Openings.ofAction(recent, rng);
         if (did != null) {
            // A wrong is raised at every door until it is owned. A good turn is
            // news once: the next door has already heard it from this one.
            if (recent.type.getToneModifier() >= 0.0F) {
               RecentActionsMemory.markAddressed(player, recent.type);
            }
            return did;
         }
      }

      VillagerMemory.Remembered remembered = VillagerMemory.getRemembered(villagerId, VillagerMemory.DialogueContext.GREETING);
      if (remembered == null) {
         remembered = this.getRecentMemoryGreeting(villagerId);
      }

      if (remembered != null) {
         Openings.Opening memory = Openings.ofMemory(remembered, rng);
         if (memory != null && (memory.bare() || this.unheard(playerId, memory))) {
            return memory;
         }
      }

      // Something the village has been through outranks small talk about you.
      if (isEventGreeting(greeting)) {
         return Openings.Opening.event(greeting, greeting.getText());
      }

      // From here down it is the light stuff, and the light stuff is shared by
      // the whole village: a kind the player heard at one of the last few doors
      // yields to the next candidate.
      String relationshipGreeting = VillagerMemory.getRelationshipGreeting(playerId, villagerId);
      if (relationshipGreeting != null && this.unheard(playerId, Openings.Kind.RECOGNITION)) {
         return Openings.of(Openings.Kind.RECOGNITION, relationshipGreeting);
      }

      ConversationMemory.Callback callback = ConversationMemory.getConversationCallback(playerId, villagerId);
      if (callback != null) {
         Openings.Opening recalled = Openings.ofCallback(callback);
         if (this.unheard(playerId, recalled)) {
            return recalled;
         }
      }

      String craftRecognition = LessonQuest.greetingFor(world, player, villager, profId);
      if (craftRecognition != null) {
         return Openings.of(Openings.Kind.CRAFT, craftRecognition);
      }

      if (village != null && this.unheard(playerId, Openings.Kind.GOSSIP_ASK)
         && PresenceTracker.getBehavior(player, village).trustedWithSecrets && rng.nextDouble() < 0.1) {
         Villager subject = someoneElseNearby(world, villager, rng);
         if (subject != null) {
            return Openings.of(Openings.Kind.GOSSIP_ASK, DialogueContent.getGossipDialogue(VillageQuests.getNameManager().getName(subject)));
         }
      }

      // The tourist and settled openers were written as exchanges and then never
      // wired: the manager glued a one-line version in front of the greeting
      // instead. They speak for themselves now.
      if (PresenceTracker.isTourist(player, village) && PresenceTracker.getPresenceDensity(player, village) < 2) {
         String touristId = isChild ? "presence_tourist_child" : rng.nextBoolean() ? "presence_tourist" : "presence_tourist_2";
         Dialogue tourist = this.getDialogue(touristId);
         if (tourist != null && reputation >= tourist.getMinReputation() && !this.heardLately.opening(playerId, touristId)) {
            return Openings.Opening.greeting(tourist, tourist.getText(), null);
         }
      }

      if (!isChild && reputation >= 75 && this.unheard(playerId, Openings.Kind.CONFIDENCE)) {
         if (reputation >= 100 && rng.nextDouble() < 0.2) {
            return Openings.of(Openings.Kind.CONFIDENCE, DialogueContent.getElderFriendMicroIntimacy());
         }

         if (reputation < 100 && rng.nextDouble() < 0.15) {
            return Openings.of(Openings.Kind.CONFIDENCE, DialogueContent.getMicroIntimacy());
         }
      }

      if (reputation >= 25 && this.unheard(playerId, Openings.Kind.PRAISE) && rng.nextDouble() < 0.1) {
         String playerGossip = this.getPlayerGossip(player, villager, village, world);
         if (playerGossip != null) {
            return Openings.of(Openings.Kind.PRAISE, playerGossip);
         }
      }

      if (!isChild && reputation >= 25 && this.unheard(playerId, Openings.Kind.AFFINITY)) {
         String affinityHint = DialogueContent.getAffinityHint(getGiftItemName(getVillagerAffinity(villagerId, profId)), reputation >= 50);
         if (affinityHint != null) {
            return Openings.of(Openings.Kind.AFFINITY, affinityHint);
         }
      }

      if (reputation >= 5 && this.unheard(playerId, Openings.Kind.PRESENCE) && rng.nextDouble() < 0.08) {
         Dialogue settled = !isChild && reputation >= 75 && rng.nextBoolean()
            ? this.getDialogue("presence_settled_2")
            : !isChild && reputation >= 50 ? this.getDialogue("presence_settled") : null;
         if (settled != null && !this.heardLately.opening(playerId, settled.getId())) {
            return Openings.Opening.greeting(settled, settled.getText(), null);
         }

         String presenceLine = reputation >= 75
            ? DialogueContent.getDeepPresenceLine()
            : reputation >= 25 ? DialogueContent.getEstablishedPresenceLine() : DialogueContent.getEarlyPresenceLine();
         return Openings.of(Openings.Kind.PRESENCE, presenceLine);
      }

      if (this.unheard(playerId, Openings.Kind.ODDITY) && rng.nextDouble() < 0.15) {
         String potionLine = potionLine(player, rng);
         if (potionLine != null) {
            return Openings.of(Openings.Kind.ODDITY, potionLine);
         }
      }

      String hourLine = this.unheard(playerId, Openings.Kind.HOUR) ? hourLine(isChild, profId, rng) : null;
      if (hourLine != null) {
         return Openings.of(Openings.Kind.HOUR, hourLine);
      }

      if (!isChild && "nitwit".equals(profId) && this.unheard(playerId, Openings.Kind.NITWIT) && rng.nextDouble() < 0.25) {
         String nitwitObs = DeepQuestDialogues.getNitwitObservation(world, village, villager, player);
         if (nitwitObs != null) {
            return Openings.of(Openings.Kind.NITWIT, nitwitObs);
         }
      }

      Dialogue moodNode = this.moodOpening(villager, world, player, rng);
      if (moodNode != null) {
         return Openings.Opening.event(moodNode, moodNode.getText());
      }

      String weatherLine = this.unheard(playerId, Openings.Kind.WEATHER) ? DialogueContent.getWeatherGreeting(world, villager.blockPosition()) : null;
      if (weatherLine != null) {
         return Openings.of(Openings.Kind.WEATHER, weatherLine);
      }

      if (village != null) {
         if (this.unheard(playerId, Openings.Kind.OBSERVATION) && rng.nextDouble() < 0.08) {
            String observation = this.getAmbientObservation(world, village, villager);
            if (observation != null) {
               return Openings.of(Openings.Kind.OBSERVATION, observation);
            }
         }

         if (this.unheard(playerId, Openings.Kind.FIXED) && rng.nextDouble() < 0.05) {
            String fixAck = this.getObservationFixAcknowledgment(world, village);
            if (fixAck != null) {
               return Openings.of(Openings.Kind.FIXED, fixAck);
            }
         }

         String memorialGossip = DeepQuestDialogues.getMemorialGossip(village.getId());
         if (memorialGossip != null && this.unheard(playerId, Openings.Kind.GRIEF)) {
            return Openings.of(Openings.Kind.GRIEF, memorialGossip);
         }
      }

      if (loreLine != null && this.unheard(playerId, Openings.Kind.LORE) && rng.nextDouble() < 0.15) {
         return Openings.of(Openings.Kind.LORE, loreLine);
      }

      return Openings.Opening.greeting(greeting, greeting.getText(), null);
   }

   private boolean unheard(UUID playerId, Openings.Kind kind) {
      return !this.heardLately.opening(playerId, kind.id);
   }

   private boolean unheard(UUID playerId, Openings.Opening opening) {
      return !this.heardLately.opening(playerId, opening.node().getId());
   }

   /** A greeting about something that happened to the village, not a line about the weather. */
   private static boolean isEventGreeting(Dialogue greeting) {
      if (greeting.getMemoryTopic() != null || greeting.getType() == Dialogue.DialogueType.NIGHT_SPECIAL) {
         return true;
      }

      String id = greeting.getId();
      return id.startsWith("village_death")
         || id.startsWith("gathering_")
         || id.startsWith("gossip_gathering")
         || id.startsWith("plot_")
         || id.startsWith("neighbor_")
         || id.startsWith("emotional_relief")
         || id.startsWith("quest_impact");
   }

   /**
    * How the line is said, before what is said: a yawn, a glance around, "Oh,
    * you're back." At most one, never before something heavy, and never when
    * the opening already begins with the body doing something.
    */
   private String chooseManner(ServerPlayer player, Villager villager, Village village, Openings.Opening opening, ThreadLocalRandom rng) {
      if (opening.text().startsWith("*")) {
         return null;
      }

      ServerLevel world = player.level();
      VillagerMoodManager.Mood mood = VillagerMoodManager.getMood(villager, world, player);
      // Withdrawn is a whole opening (mood_withdrawn), not a way of saying something else.
      if (mood == VillagerMoodManager.Mood.WITHDRAWN) {
         return null;
      }

      int density = PresenceTracker.getPresenceDensity(player, village);
      if ((density == 1 || density == 2) && rng.nextDouble() < 0.3) {
         String presence = PresenceTracker.getPresenceDialoguePrefix(player, village).trim();
         if (!presence.isEmpty()) {
            return presence;
         }
      }

      if (!villager.isBaby() && this.isSecondVisit(player.getUUID(), villager.getUUID()) && rng.nextDouble() < 0.3) {
         return DialogueContent.getRecognitionLine();
      }

      String moodPrefix = VillagerMoodManager.getMoodDialoguePrefix(mood, null);
      if (moodPrefix != null) {
         return moodPrefix;
      }

      String avoidance = VillagerMoodManager.getTopicAvoidance(villager.getUUID());
      if (avoidance != null) {
         return avoidance;
      }

      String crowd = DialogueContent.getCrowdPrivacyPrefix(villager, player);
      if (crowd != null) {
         return crowd;
      }

      return VillagerPersonality.getPersonalityGreetingPrefix(villager.getUUID());
   }

   /** The registered mood exchanges, when the mood and the hour match what they were written for. */
   private Dialogue moodOpening(Villager villager, ServerLevel world, ServerPlayer player, ThreadLocalRandom rng) {
      VillagerMoodManager.Mood mood = VillagerMoodManager.getMood(villager, world, player);
      long timeOfDay = world.getOverworldClockTime() % 24000L;
      String id = switch (mood) {
         case ANXIOUS -> world.isThundering() && rng.nextDouble() < 0.25 ? "mood_anxious_storm" : null;
         case TIRED -> timeOfDay < 2000L && rng.nextDouble() < 0.25 ? "mood_tired_dawn" : null;
         case WITHDRAWN -> rng.nextDouble() < 0.3 ? "mood_withdrawn" : null;
         default -> null;
      };
      return id == null ? null : this.getDialogue(id);
   }

   private static Villager someoneElseNearby(ServerLevel world, Villager villager, ThreadLocalRandom rng) {
      List<Villager> nearby = world.getEntities(EntityTypeTest.forClass(Villager.class), new AABB(villager.blockPosition()).inflate(48.0), v -> !v.getUUID().equals(villager.getUUID()) && !v.isBaby()
      );
      return nearby.isEmpty() ? null : nearby.get(rng.nextInt(nearby.size()));
   }

   private static String potionLine(ServerPlayer player, ThreadLocalRandom rng) {
      if (player.getActiveEffects().isEmpty()) {
         return null;
      }

      String potionLine = null;
      if (player.hasEffect(MobEffects.INVISIBILITY)) {
         String[] lines = new String[]{
            "I can hear you, but I can't see you! Where are you?",
            "Is somebody there? I can't see anybody!",
            "I know you're there! I can see your footprints.",
            "Hello? I heard somebody walking, but there's nobody here!",
            "Something just bumped into me! Is that you?",
            "Are you invisible? You made me jump!"
         };
         potionLine = lines[rng.nextInt(lines.length)];
      } else if (player.hasEffect(MobEffects.GLOWING)) {
         String[] lines = new String[]{
            "You're glowing! Did you know?",
            "Why are you glowing? Does it hurt?",
            "You're so bright! What did you eat?",
            "I could see you coming from right over there! You're all lit up.",
            "The children think you're a lantern!",
            "I could see you glowing through the wall just now!"
         };
         potionLine = lines[rng.nextInt(lines.length)];
      } else if (player.hasEffect(MobEffects.SPEED)) {
         String[] lines = new String[]{
            "Slow down! You're making me dizzy.",
            "You're so fast today! Are you all right?",
            "What's the rush?",
            "How did you get here so quickly?",
            "Please stand still! I can't keep up.",
            "Did you run all the way here? You're so fast!"
         };
         potionLine = lines[rng.nextInt(lines.length)];
      } else if (player.hasEffect(MobEffects.STRENGTH)) {
         String[] lines = new String[]{
            "You look really strong today! What have you been eating?",
            "You look stronger than you did yesterday.",
            "You look like you could knock a wall down! Please don't.",
            "I bet you could beat a zombie with one punch today!",
            "What did you drink? I'd like to be that strong!",
            "Could you help me move my anvil? You look strong enough!"
         };
         potionLine = lines[rng.nextInt(lines.length)];
      } else if (player.hasEffect(MobEffects.NIGHT_VISION)) {
         String[] lines = new String[]{
            "Your eyes look funny. Are they always that color?",
            "Can you see in the dark? I wish I could!",
            "Your eyes are shining! Did you drink something?",
            "What are you looking at over there? It's too dark for me to see.",
            "Your eyes are huge! Are you all right?",
            "I bet you don't need a torch tonight."
         };
         potionLine = lines[rng.nextInt(lines.length)];
      } else if (player.hasEffect(MobEffects.FIRE_RESISTANCE)) {
         String[] lines = new String[]{
            "You smell of smoke, but you're not burned! How did you do that?",
            "You walked right through that fire! Didn't it hurt?",
            "You were standing on the campfire, and you didn't even notice!",
            "Can you really swim in lava? Please don't show me!"
         };
         potionLine = lines[rng.nextInt(lines.length)];
      } else if (player.hasEffect(MobEffects.JUMP_BOOST)) {
         String[] lines = new String[]{
            "How high did you just jump?",
            "You're so bouncy today!",
            "Stop jumping! You're scaring the chickens.",
            "You jumped right over that fence! I need to open the gate.",
            "I saw you jump onto a roof! How did you do that?",
            "The children want to know how you jump so high. So do I!"
         };
         potionLine = lines[rng.nextInt(lines.length)];
      } else if (player.hasEffect(MobEffects.SLOW_FALLING)) {
         String[] lines = new String[]{
            "I saw you fall off a roof, and you just floated down!",
            "You came down so slowly! Are you as light as a feather?",
            "You floated down like a chicken! How did you do that?",
            "The children are trying to float like you. Please don't let them jump off anything!"
         };
         potionLine = lines[rng.nextInt(lines.length)];
      } else if (player.hasEffect(MobEffects.POISON) || player.hasEffect(MobEffects.WITHER)) {
         String[] lines = new String[]{
            "You don't look very well. Are you all right?",
            "You look awful! Sit down for a minute.",
            "Oh dear, you look terrible! What happened to you?",
            "You've gone green! You should drink some milk.",
            "You look really ill! Drink some milk, it helps.",
            "You don't look well at all! Go and see the cleric."
         };
         potionLine = lines[rng.nextInt(lines.length)];
      }

      return potionLine;
   }

   /** Real-clock easter eggs: the small hours, 11:11, and a nitwit at twenty past four. */
   private static String hourLine(boolean isChild, String profId, ThreadLocalRandom rng) {
      LocalTime now = LocalTime.now();
      if (!isChild && "nitwit".equals(profId) && now.getHour() == 16 && now.getMinute() >= 20 && now.getMinute() <= 22 && rng.nextDouble() < 0.6) {
         String[] highLines = new String[]{
            "Hello! Have you ever really looked at a pig? They're so pink!",
            "Ha ha! Oh, hello. What were we talking about?",
            "I had the best idea just now, and I've forgotten it!",
            "That cloud looks like a creeper. They all look like creepers!",
            "Why do we all go to the bell every day? We just stand there!",
            "I'm so hungry! I could eat a whole cake. Two cakes!",
            "You've got a very nice face. Did you know?",
            "Shh! Listen. I can't hear anything. Isn't it nice?",
            "If a tree falls over and nobody's there, does it make a sound? Trees here don't even fall over!",
            "Bread comes from wheat, and wheat comes from the ground. So bread is just dirt!",
            "Do you think the iron golem ever sleeps? I've never seen it lie down.",
            "Do you think fish know they're wet?",
            "I tried to count all the blocks in my house. I got to twelve and forgot what comes next!",
            "What if this is all a dream, and I'm still in bed?",
            "Isn't a door just a bit of wall that moves?"
         };
         return highLines[rng.nextInt(highLines.length)];
      }

      if (rng.nextDouble() < 0.5) {
         if (now.getHour() == 11 && now.getMinute() == 11) {
            return "I feel lucky today! I don't know why.";
         }

         if (now.getHour() == 23 && now.getMinute() == 11) {
            return "I'm so happy today, and I don't know why!";
         }
      }

      if (now.getHour() >= 3 && now.getHour() < 6 && rng.nextDouble() < 0.25) {
         String[] dawnLines = new String[]{
            "I'm sure I just heard a bird! At this time of night?",
            "You're up late! Or are you up early?",
            "I can hear the crickets. Can you?",
            "Everything sounds louder at night, doesn't it?",
            "I'm so sleepy! Why are we both still awake?",
            "It's so quiet out there tonight.",
            "I can't sleep. I keep hearing noises outside."
         };
         return dawnLines[rng.nextInt(dawnLines.length)];
      }

      return null;
   }

   private String getPlayerGossip(ServerPlayer player, Villager villager, Village village, ServerLevel world) {
      if (village == null) {
         return null;
      } else {
         List<Villager> nearbyVillagers = world.getEntities(EntityTypeTest.forClass(Villager.class), new AABB(villager.blockPosition()).inflate(48.0), v -> !v.getUUID().equals(villager.getUUID()) && !v.isBaby()
         );
         if (nearbyVillagers.isEmpty()) {
            return null;
         } else {
            ThreadLocalRandom rng = ThreadLocalRandom.current();
            Villager other = nearbyVillagers.get(rng.nextInt(nearbyVillagers.size()));
            String otherName = VillageQuests.getNameManager().getName(other);
            String[] gossipLines = new String[]{
               "I heard what you did for " + otherName + ". That was so kind!",
               otherName + " never stops talking about you!",
               otherName + " says you've been so helpful. They tell everybody!",
               otherName + " says they feel safer when you sleep here.",
               "I heard that you've been helping " + otherName + ". Is that true?"
            };
            return gossipLines[rng.nextInt(gossipLines.length)];
         }
      }
   }

   private DialogueManager.FilteredResponses buildFilteredResponses(
      Dialogue greeting, Villager villager, ServerPlayer player, Village village, ServerLevel world, int reputation, boolean hadClueText,
      boolean answersOpening, String walkAwayOverride
   ) {
      VillagerProfession villageProfession = (VillagerProfession)villager.getVillagerData().profession().value();
      Identifier profKey2 = BuiltInRegistries.VILLAGER_PROFESSION.getKey(villageProfession);
      String professionId = profKey2 != null ? profKey2.getPath() : "none";
      boolean hasProfession = !"none".equals(professionId) && !"nitwit".equals(professionId);
      WorkRequestManager workManager = VillageQuests.getWorkRequestManager();
      boolean cooldownActive = !workManager.canRequestWork(world, player.getUUID(), villager.getUUID());
      ReputationBand band = ReputationBand.getBand(reputation);
      boolean isFirstEncounter = greeting.getId().startsWith("first_encounter");
      // A first meeting always gets the full set: it is the one conversation that
      // introduces the villager, and spending the day's allowance on a greeting the
      // player has never seen would be a strange welcome.
      boolean richTalkSpent = !isFirstEncounter
         && InteractionLimiter.hasUsedToday(player.getUUID(), villager.getUUID(), "talk");
      boolean spentRichTalkNow = false;
      List<String> responseTexts = new ArrayList<>();
      List<Integer> originalIndices = new ArrayList<>();
      List<String> customOptionIds = new ArrayList<>();
      List<String> actionIds = new ArrayList<>();
      Boolean secretConfided = this.pendingSecretConfide.remove(player.getUUID());
      if (secretConfided != null && secretConfided) {
         ThreadLocalRandom confRng = ThreadLocalRandom.current();
         String[] ackLabels = new String[]{
            "I won't tell anybody.", "I won't say anything.", "Your secret's safe with me.", "I'll keep it to myself."
         };
         responseTexts.add(ackLabels[confRng.nextInt(ackLabels.length)]);
         originalIndices.add(-1);
         actionIds.add("cancel");
         // Recorded only when small talk was actually offered, so a villager with
         // nothing to say does not burn the day's conversation.
         if (spentRichTalkNow) {
            InteractionLimiter.recordUsed(player.getUUID(), villager.getUUID(), "talk");
         }

         return new DialogueManager.FilteredResponses(responseTexts, originalIndices, customOptionIds, actionIds).ordered();
      } else {
         boolean hasActiveQuest = ActiveQuestManager.hasActiveQuest(player);
         boolean hasRedirectToThisVillager = ActiveQuestManager.getQuestTo(player, villager.getUUID(), RedirectQuest.class, quest -> true) != null;
         boolean canTradeHere = hasProfession && band.canTrade();
         boolean canAskForWork = !isFirstEncounter
            && !villager.isBaby()
            && band.canRequestWork()
            && !cooldownActive
            && !hasActiveQuest
            && !InteractionLimiter.hasUsedToday(player.getUUID(), villager.getUUID(), "work");
         boolean tradeOptionAdded = false;
         boolean workOptionAdded = false;

         // The greeting's own scripted replies come first: they are the player-voice
         // answers written against this exact villager line. Trade/work replies
         // authored on the greeting are gated by the same rules as the generated
         // options; plain conversational replies always show.
         boolean tradeOfferGreeting = greeting.getType() == Dialogue.DialogueType.TRADE_OFFER;
         {
            List<Dialogue.DialogueResponse> ownResponses = greeting.getResponses();

            // Every authored reply to a trade offer opens the trade screen, so they
            // are several spellings of one action rather than several actions. Most
            // trade greetings carry two, which showed as two buttons doing exactly
            // the same thing, and "What do you need?" sitting beside "Let me see
            // what I have" implies a conversation the button does not have. One is
            // chosen per conversation, so the phrasing still varies without the
            // choice being fake.
            int tradePick = tradeOfferGreeting && !ownResponses.isEmpty()
               ? ThreadLocalRandom.current().nextInt(ownResponses.size())
               : -1;

            // Accepting a quest is one option, and standing picks its voice.
            //
            // These were written as an eagerness scale. "What's the pay?" through
            // "I'll make time.", and offering the whole scale at once let a
            // stranger be as warm as an old friend just by clicking the warm one.
            // Reputation is supposed to be the relationship; you do not choose your
            // rapport, you have already earned it. The accept variants are AUTHORED
            // transactional-first (the ordering contract for multi-accept nodes),
            // indexed by the band you are in: shunned gets the transactional line,
            // an elder friend gets the eager one. This used to sort by each
            // option's reputation value; authored order replaced that so the rep
            // numbers stop doing secret double duty.
            int questAcceptPick = -1;
            List<Integer> acceptIndices = new java.util.ArrayList<>();
            for (int i = 0; i < ownResponses.size(); i++) {
               if (ownResponses.get(i).offersQuest()) {
                  acceptIndices.add(i);
               }
            }
            if (acceptIndices.size() > 1) {
               int bands = justfatlard.village_quests.reputation.ReputationBand.values().length - 1;
               int position = Math.round(
                  (float) band.ordinal() / bands * (acceptIndices.size() - 1));
               questAcceptPick = acceptIndices.get(
                  Math.max(0, Math.min(acceptIndices.size() - 1, position)));
            }

            // Replies that change nothing are the same reply written three ways:
            // whichever you pick, the villager says one line, the conversation ends,
            // and the village thinks exactly what it thought before. Show one, and
            // not the one the player was just offered at the last door.
            //
            // This only fires when EVERY conversational reply is inert. Where one
            // close carries standing or the talk branches on, the choice is real,
            // an invisible choice is still a choice, and all of them stay.
            int flavourPick = tradeOfferGreeting ? -1 : this.pickFlavour(player.getUUID(), ownResponses);

            for (int i = 0; i < ownResponses.size(); i++) {
               Dialogue.DialogueResponse ownResponse = ownResponses.get(i);
               if (tradeOfferGreeting) {
                  if (i != tradePick) {
                     continue;
                  }
                  if (!canTradeHere) {
                     break;
                  }

                  responseTexts.add(ownResponse.getText());
                  originalIndices.add(-1);
                  actionIds.add("open_trade");
                  tradeOptionAdded = true;
                  continue;
               }

               String next = ownResponse.getNextDialogueId();
               // What the button leads to, kept apart from what dispatch matches on.
               // These authored replies route through the index path so their authored
               // reputation change still lands; the generated shortcuts use the bare
               // "open_trade"/"work_inquiry" ids and skip it.
               String routedAction = null;
               if ("open_trade".equals(next)) {
                  if (!canTradeHere || tradeOptionAdded) {
                     continue;
                  }

                  tradeOptionAdded = true;
                  routedAction = "dialogue_response_trade";
               } else if ("work_inquiry".equals(next)) {
                  if (!canAskForWork || workOptionAdded || hasRedirectToThisVillager) {
                     continue;
                  }

                  workOptionAdded = true;
                  routedAction = "dialogue_response_work";
               } else if (ownResponse.offersQuest() && hasActiveQuest) {
                  continue;
               }

               if (flavourPick >= 0 && i != flavourPick && routedAction == null && !ownResponse.offersQuest()) {
                  continue;
               }

               if (questAcceptPick >= 0 && ownResponse.offersQuest() && i != questAcceptPick) {
                  continue;
               }

               // Conversation is once a day per villager. Around half of these
               // replies carry a reputation change, so re-opening the screen with
               // the same villager was a way to earn standing by clicking, which is
               // the exact opposite of what reputation is supposed to measure. After
               // the first talk they still trade, still hand over a finished quest,
               // still take a new one, the necessities, but the small talk that
               // pays is spent until tomorrow.
               // An answer to something the villager raised is not small talk, and
               // its closes carry no standing to farm; the once-a-day rule is for
               // the replies that do.
               if (richTalkSpent && !ownResponse.offersQuest() && !answersOpening) {
                  continue;
               }

               // A reply that leads nowhere, costs nothing and offers nothing is a
               // goodbye, and the writing knows it: the pools are full of "*nods*",
               // "I should go." and "*leaves quietly*". The generated cancel below is
               // drawn from that same vocabulary, so keeping both put two ways to
               // leave on almost every screen. The cancel wins because it is the one
               // actually wired to ending the conversation.
               if (!ownResponse.offersQuest()
                  && ownResponse.getNextDialogueId() == null
                  && ownResponse.getReputationChange() == 0) {
                  continue;
               }

               if (!ownResponse.offersQuest()) {
                  spentRichTalkNow = true;
               }

               responseTexts.add(ownResponse.getText());
               originalIndices.add(i);
               // Taking on a quest is the most consequential thing on the screen and
               // was ranked as small talk, so on a quest offer the accept could sit
               // below the fold. The handler never matches this id by equality; it
               // falls through to the same index-driven path as any other reply.
               actionIds.add(routedAction != null
                  ? routedAction
                  : ownResponse.offersQuest() ? "dialogue_response_quest" : answersOpening ? "dialogue_response_answer" : "dialogue_response");
            }
         }

         if (canTradeHere && !tradeOptionAdded) {
            responseTexts.add(DialogueContent.generateTradeText(villager, player, reputation));
            originalIndices.add(-1);
            actionIds.add("open_trade");
         }

         if (hasRedirectToThisVillager) {
            // Answers the greeting instead of repeating it. This villager opens with
            // "X sent you? Good, I do need a hand" (see the referral acknowledgment
            // above), so a button saying "X sent me your way" has the player
            // announcing what they were just told, and reads as though the game
            // forgot the last line. The player's move here is to accept.
            ThreadLocalRandom btnRng = ThreadLocalRandom.current();
            String[] redirectLabels = new String[]{
               "What do you need?",
               "Yes, what is it?",
               "I'm happy to help. What is it?",
               "What would you like me to do?"
            };
            responseTexts.add(redirectLabels[btnRng.nextInt(redirectLabels.length)]);
            originalIndices.add(-1);
            actionIds.add("work_inquiry");
         } else if (canAskForWork && !workOptionAdded) {
            responseTexts.add(DialogueContent.generateWorkInquiryText(villager, player, reputation, false, 0L));
            originalIndices.add(-1);
            actionIds.add("work_inquiry");
         }

         VillagerQuest activeQuest = ActiveQuestManager.getQuestOfType(player, MysteryQuest.class);
         if (!isFirstEncounter
            && activeQuest instanceof MysteryQuest mysteryQ
            && !mysteryQ.getVillagerUuid().equals(villager.getUUID())
            && mysteryQ.getCluesInvestigated() < 3
            && !hadClueText) {
            String targetDesc = mysteryQ.getTargetDescription();
            ThreadLocalRandom mqRng = ThreadLocalRandom.current();
            String[] inquiryLabels = new String[]{
               "Have you heard anything about " + targetDesc + "?",
               "Do you know anything about " + targetDesc + "?",
               "Can I ask you about " + targetDesc + "?"
            };
            responseTexts.add(inquiryLabels[mqRng.nextInt(inquiryLabels.length)]);
            originalIndices.add(-1);
            actionIds.add("mystery_inquiry");
         }

         String careText = null;
         if (!isFirstEncounter && !hasActiveQuest) {
            careText = this.getCaretakingOpportunity(villager, player);
            if (careText != null) {
               Item careItem = this.pendingCareItem.get(player.getUUID());
               if (careItem != null) {
                  careText = careText + " (" + careItem.getName(careItem.getDefaultInstance()).getString() + ")";
               }

               responseTexts.add(careText);
               originalIndices.add(-1);
               actionIds.add("caretaking_gift");
            }
         }

         if (!isFirstEncounter && !villager.isBaby() && !hasActiveQuest && careText == null && responseTexts.size() <= 2) {
            String giftText = this.getGiftOpportunity(villager, player, world);
            if (giftText != null) {
               Item giftItem = this.pendingGiftItem.get(player.getUUID());
               if (giftItem != null) {
                  giftText = giftText + " (" + giftItem.getName(giftItem.getDefaultInstance()).getString() + ")";
               }

               responseTexts.add(giftText);
               originalIndices.add(-1);
               actionIds.add("gift_item");
            }
         }

         if (!isFirstEncounter && this.pendingSecretProbe.remove(player.getUUID()) != null) {
            ThreadLocalRandom secRng = ThreadLocalRandom.current();
            String[] silenceLabels = new String[]{"I haven't noticed anything.", "No, I haven't.", "I don't think so.", "No, sorry."};
            responseTexts.add(silenceLabels[secRng.nextInt(silenceLabels.length)]);
            originalIndices.add(-1);
            actionIds.add("secret_silence");
            String[] revealLabels = new String[]{
               "Yes, I heard something.", "Well, there is one thing.", "Can you keep a secret?", "I shouldn't tell you this, but I will."
            };
            responseTexts.add(revealLabels[secRng.nextInt(revealLabels.length)]);
            originalIndices.add(-1);
            actionIds.add("secret_reveal");
         }

         List<DialogueRegistry.DialogueOption> customOptions = DialogueRegistry.getDialogueOptions(villager, player, reputation);
         Set<String> seenTexts = new HashSet<>(responseTexts);

         for (DialogueRegistry.DialogueOption option : customOptions) {
            String optionText = option.displayText.getString();
            if (seenTexts.add(optionText)) {
               responseTexts.add(optionText);
               originalIndices.add(-1);
               actionIds.add("custom:" + option.id);
               customOptionIds.add(option.id);
            }
         }

         String greetingId = greeting.getId();
         boolean emotionalContext = hadClueText
            || greetingId.contains("deep")
            || greetingId.contains("emotional")
            || greetingId.contains("grief")
            || greetingId.contains("death");
         // Always present, and deliberately the only one. This is the option wired
         // to endDialogue; an authored dead-end reply just sits there, so the exit
         // has to be this one rather than a line that happens to read like goodbye.
         // An authored walk-away on the greeting outranks the generated goodbye:
         // same wiring, but the label was written for this scene.
         responseTexts.add(walkAwayOverride != null
            ? walkAwayOverride
            : greeting.getWalkAwayLabel() != null ? greeting.getWalkAwayLabel() : this.getCancelText(world, villager, reputation, emotionalContext));
         originalIndices.add(-1);
         actionIds.add("cancel");
         // Recorded only when small talk was actually offered, so a villager with
         // nothing to say does not burn the day's conversation.
         if (spentRichTalkNow) {
            InteractionLimiter.recordUsed(player.getUUID(), villager.getUUID(), "talk");
         }

         return new DialogueManager.FilteredResponses(responseTexts, originalIndices, customOptionIds, actionIds).ordered();
      }
   }

   /**
    * The index of the one conversational reply worth keeping, or -1 when the
    * choice between them is real. A reply is real when it carries standing, or
    * reaches a close that does or that talks on; quest, trade and work routes
    * are not conversation and are left to their own rules.
    */
   private int pickFlavour(UUID playerId, List<Dialogue.DialogueResponse> responses) {
      List<Integer> candidates = new ArrayList<>();
      int conversational = 0;
      for (int i = 0; i < responses.size(); i++) {
         Dialogue.DialogueResponse response = responses.get(i);
         String next = response.getNextDialogueId();
         if (response.offersQuest() || "open_trade".equals(next) || "work_inquiry".equals(next)) {
            continue;
         }

         conversational++;
         if (response.getReputationChange() != 0) {
            return -1;
         }

         // A reply that leads nowhere is a goodbye, dropped further down in
         // favour of the generated leave, so it is never the one kept.
         if (next == null) {
            continue;
         }

         Dialogue close = this.getDialogue(next);
         if (close != null && (close.getArrivalReputation() != 0 || !close.getResponses().isEmpty())) {
            return -1;
         }

         candidates.add(i);
      }

      if (conversational < 2 || candidates.isEmpty()) {
         return -1;
      }

      List<Integer> unheard = candidates.stream().filter(i -> !this.heardLately.label(playerId, responses.get(i).getText())).toList();
      List<Integer> pool = unheard.isEmpty() ? candidates : unheard;
      return pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
   }

   public void handleResponse(ServerPlayer player, Villager villager, String dialogueId, int responseIndex) {
      List<String> actionIds = this.responseActionIds.remove(player.getUUID());
      if (actionIds != null && responseIndex >= 0 && responseIndex < actionIds.size()) {
         String actionId = actionIds.get(responseIndex);
         ServerLevel world = player.level();
         // "walk_away" is the authored terminal button; "cancel" the generated
         // one. Same exit, different provenance.
         if ("cancel".equals(actionId) || "walk_away".equals(actionId)) {
            DialogueStateManager.endDialogue(villager.getUUID());
            this.customDialogueOptions.remove(player.getUUID());
            this.responseIndexMappings.remove(player.getUUID());
            this.pendingRichReplies.remove(player.getUUID());
            return;
         }

         if ("decline_work".equals(actionId)) {
            this.pendingWorkQuests.remove(player.getUUID());
            DialogueStateManager.endDialogue(villager.getUUID());
            this.customDialogueOptions.remove(player.getUUID());
            this.responseIndexMappings.remove(player.getUUID());
            return;
         }

         if ("work_show_payment".equals(actionId)) {
            this.responseIndexMappings.remove(player.getUUID());
            this.customDialogueOptions.remove(player.getUUID());
            this.sendNegotiationBeat(player, villager, "work_payment");
            return;
         }

         if ("work_show_negotiation".equals(actionId)) {
            List<Integer> negotiationMapping = this.responseIndexMappings.remove(player.getUUID());
            int pressIndex = negotiationMapping != null && responseIndex < negotiationMapping.size()
               ? negotiationMapping.get(responseIndex)
               : responseIndex;
            // "That's a bit vague." carries its authored haggling cost
            this.applyResponseReputation(player, villager, world, dialogueId, pressIndex);
            this.customDialogueOptions.remove(player.getUUID());
            this.sendNegotiationBeat(player, villager, "work_negotiation");
            return;
         }

         if ("accept_pending_work".equals(actionId)) {
            List<Integer> acceptMapping = this.responseIndexMappings.remove(player.getUUID());
            int acceptIndex = acceptMapping != null && responseIndex < acceptMapping.size()
               ? acceptMapping.get(responseIndex)
               : responseIndex;
            this.applyResponseReputation(player, villager, world, dialogueId, acceptIndex);
            VillagerQuest pendingQuest = this.pendingWorkQuests.remove(player.getUUID());
            Village village = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
            this.customDialogueOptions.remove(player.getUUID());
            if (pendingQuest != null && village != null) {
               this.takeOn(player, villager, pendingQuest, village);
            } else {
               this.sendHeldClose(player, villager);
            }
            return;
         }

         if ("open_trade".equals(actionId)) {
            this.handleTradeResponse(player, villager);
            this.customDialogueOptions.remove(player.getUUID());
            this.responseIndexMappings.remove(player.getUUID());
            return;
         }

         if ("work_inquiry".equals(actionId)) {
            InteractionLimiter.recordUsed(player.getUUID(), villager.getUUID(), "work");
            Village village = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
            boolean sentHere = false;
            if (ActiveQuestManager.getQuestTo(player, villager.getUUID(), RedirectQuest.class, quest -> true) instanceof RedirectQuest rq) {
               sentHere = true;
               rq.markAskedTarget();
               ActiveQuestManager.completeQuest(player, rq, village, rq.getReputationShift());
            }

            this.handleWorkInquiryResponse(player, villager, world, village, sentHere);
            this.customDialogueOptions.remove(player.getUUID());
            this.responseIndexMappings.remove(player.getUUID());
            return;
         }

         if (DELIVER_DIALOGUE_ITEM.equals(actionId)) {
            DialogueQuest dq = deliveryTo(player, villager);
            if (dq != null && dq.hasDeliveryItem(player)) {

               dq.consumeDeliveryItem(player);
               dq.deliverMessage();
               // The reply is a thing, so the walk back is carrying something too
               // and the quest ends with a second handover rather than a proximity
               // check nobody sees.
               InventoryHelper.give(player, dq.replyToken());

               String targetName = VillageQuests.getNameManager().getName(villager);
               String profN = villager.isBaby()
                  ? "child"
                  : professionName((VillagerProfession)villager.getVillagerData().profession().value());
               int rep = VillageQuests.getReputationManager()
                  .getReputation(player, VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition()));
               String repBand = VillageQuests.getReputationManager().getReputationLevel(rep);
               String cancelText = this.getCancelText(world, villager, rep);
               this.responseActionIds.put(player.getUUID(), new ArrayList<>(List.of("cancel")));
               this.responseIndexMappings.put(player.getUUID(), List.of(-1));
               DialogueScreens.open(player,
                  DialogueScreens.buildScreen(villager.getUUID(), targetName, profN,
                     dq.getDeliveryReaction(), "delivery_reaction", repBand, List.of(cancelText), List.of("cancel"))
               );
            }
            return;
         }

         if ("submit_quest_items".equals(actionId) || HAND_TO_RECIPIENT.equals(actionId)) {
            VillagerQuest activeQuest = HAND_TO_RECIPIENT.equals(actionId)
               ? goodsTo(player, villager)
               : ActiveQuestManager.getQuestFrom(player, villager.getUUID());
            if (activeQuest != null && activeQuest.canHandInTo(player, villager.getUUID())) {
               Village village = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
               Item submissionItem = activeQuest.getSubmissionItem();
               boolean foodHandover = submissionItem != null
                  && (
                     submissionItem.components().has(net.minecraft.core.component.DataComponents.FOOD)
                        || submissionItem.components().has(net.minecraft.core.component.DataComponents.VILLAGER_FOOD)
                        || submissionItem == Items.WHEAT
                  );
               ActiveQuestManager.completeQuest(player, activeQuest, village, activeQuest.getReputationShift());
               this.customDialogueOptions.remove(player.getUUID());
               this.responseIndexMappings.remove(player.getUUID());
               // The quest's own words for the handover outrank the generic pool.
               // They were queued for the next visit, which meant a generic thanks
               // now and the specific one tomorrow, as if the villager had only
               // just noticed. The moment they were written for is this one.
               if (this.sendHeldClose(player, villager)) {
                  return;
               }

               // The villager reacts to the handover instead of the screen just
               // closing. Reaction pool is reputation-banded; responses carry
               // their own small deltas through the dialogue_response fallback.
               int reactRep = VillageQuests.getReputationManager().getReputation(player, village);
               Dialogue reaction = this.getQuestCompleteDialogue(reactRep);
               if (reaction != null && !foodHandover && "quest_complete_high".equals(reaction.getId())) {
                  // "The children will eat tonight" presumes food changed hands;
                  // don't say it after e.g. a tool repair or clearing mobs
                  reaction = this.getDialogue("quest_complete");
               }

               if (reaction != null) {
                  this.sendDialogue(player, villager, reaction);
               }

               return;
            } else if (activeQuest != null) {
               // The items left the inventory between screen-open and click:
               // refuse gracefully, quest stays ready for next time
               this.sendBeats(player, villager, List.of("You had it a moment ago! Come back when you've got it with you."));
            }

            this.customDialogueOptions.remove(player.getUUID());
            this.responseIndexMappings.remove(player.getUUID());
            return;
         }

         if ("abandon_quest".equals(actionId)) {
            Village village = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
            int currentRep = VillageQuests.getReputationManager().getReputation(player, village);
            if (currentRep >= 50) {
               String villagerName = VillageQuests.getNameManager().getName(villager);
               String reputationBand = VillageQuests.getReputationManager().getReputationLevel(currentRep);
               VillagerProfession prof = (VillagerProfession)villager.getVillagerData().profession().value();
               String profName = professionName(prof);
               String warnText = villagerName + " is counting on you. If you give up on this, they'll like you less.";
               List<String> warnResponses = List.of("Give up on it anyway.", "You're right. I'll finish it.");
               List<String> warnActions = new ArrayList<>(List.of("abandon_work_confirmed", "cancel"));
               this.responseActionIds.put(player.getUUID(), warnActions);
               this.responseIndexMappings.put(player.getUUID(), List.of(-1, -1));
               DialogueScreens.open(player,
                  DialogueScreens.buildScreen(villager.getUUID(), villagerName, profName, warnText, "abandon_confirm", reputationBand, warnResponses, warnActions)
               );
               this.customDialogueOptions.remove(player.getUUID());
               return;
            }
            this.doAbandonQuest(player, villager, world, village);
            this.customDialogueOptions.remove(player.getUUID());
            this.responseIndexMappings.remove(player.getUUID());
            this.sendHeldClose(player, villager);
            return;
         }

         if ("abandon_work_confirmed".equals(actionId)) {
            Village village = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
            this.doAbandonQuest(player, villager, world, village);
            this.customDialogueOptions.remove(player.getUUID());
            this.responseIndexMappings.remove(player.getUUID());
            this.sendHeldClose(player, villager);
            return;
         }

         if ("teach_safely".equals(actionId)) {
            if (ActiveQuestManager.getQuestFrom(player, villager.getUUID()) instanceof MisnomerQuest misnomerSafe && misnomerSafe.canTeachSafely(player)) {
               misnomerSafe.teachSafely(player);
               Village village = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
               if (misnomerSafe.checkCompletion(player)) {
                  ActiveQuestManager.completeQuest(player, misnomerSafe, village, misnomerSafe.getReputationShift());
               }
            }

            this.customDialogueOptions.remove(player.getUUID());
            this.responseIndexMappings.remove(player.getUUID());
            // Handing someone bread instead of a plan to steal it is the scene;
            // the screen used to close on it without a word.
            this.sendHeldClose(player, villager);
            return;
         }

         if ("deliver_misnomer_item".equals(actionId)) {
            if (ActiveQuestManager.getQuestFrom(player, villager.getUUID()) instanceof MisnomerQuest misnomer && misnomer.isItemDeliveryMisnomer()) {
               misnomer.deliverItem();
               Village village = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
               if (misnomer.checkCompletion(player)) {
                  ActiveQuestManager.completeQuest(player, misnomer, village, misnomer.getReputationShift());
               }
            }

            this.customDialogueOptions.remove(player.getUUID());
            this.responseIndexMappings.remove(player.getUUID());
            this.sendHeldClose(player, villager);
            return;
         }

         if ("mystery_accuse".equals(actionId)) {
            if (ActiveQuestManager.getQuestFrom(player, villager.getUUID()) instanceof MysteryQuest mysteryAccQ) {
               // Map the screen button index back to the accusation-option index
               // through the stored mapping rather than trusting screen order
               List<Integer> accuseMapping = this.responseIndexMappings.get(player.getUUID());
               int accusedOption = accuseMapping != null && responseIndex < accuseMapping.size()
                  ? accuseMapping.get(responseIndex)
                  : responseIndex;
               mysteryAccQ.makeAccusation(accusedOption);
               Village village = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
               if (village != null) {
                  ActiveQuestManager.completeQuest(player, mysteryAccQ, village, mysteryAccQ.getReputationShift());
               }
            }

            this.customDialogueOptions.remove(player.getUUID());
            this.responseIndexMappings.remove(player.getUUID());
            this.sendHeldClose(player, villager);
            return;
         }

         if ("mystery_protect_secret".equals(actionId)) {
            if (ActiveQuestManager.getQuestFrom(player, villager.getUUID()) instanceof MysteryQuest mysteryProtQ) {
               mysteryProtQ.protectSecret();
               Village village = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
               if (village != null) {
                  ActiveQuestManager.completeQuest(player, mysteryProtQ, village, 0);
               }
            }

            this.customDialogueOptions.remove(player.getUUID());
            this.responseIndexMappings.remove(player.getUUID());
            this.sendHeldClose(player, villager);
            return;
         }

         if ("mystery_inquiry".equals(actionId)) {
            if (ActiveQuestManager.getQuestOfType(player, MysteryQuest.class) instanceof MysteryQuest mq && mq.getCluesInvestigated() < 3) {
               String witnessName = VillageQuests.getNameManager().getName(villager);
               int clueNumber = mq.getCluesInvestigated() + 1;
               String clueLine = MysteryQuest.getClueDialogue(mq.getMysteryType(), clueNumber, mq.getTargetDescription(), mq.getCulpritName(), witnessName);
               mq.investigateClue();
               // The witness answers the question they were just asked, on screen.
               // This used to print to chat in aqua while the screen closed, so the
               // clue read as a system notice rather than something a person said.
               List<String> beats = new ArrayList<>();
               beats.add(stripNamePrefix(clueLine, witnessName));
               if (mq.getCluesInvestigated() >= 3) {
                  beats.add("That's all I know. Go and tell " + mq.getRequesterName() + ".");
               }

               this.customDialogueOptions.remove(player.getUUID());
               this.responseIndexMappings.remove(player.getUUID());
               this.sendBeats(player, villager, beats);
               return;
            }

            DialogueStateManager.endDialogue(villager.getUUID());
            this.customDialogueOptions.remove(player.getUUID());
            this.responseIndexMappings.remove(player.getUUID());
            return;
         }

         if ("caretaking_gift".equals(actionId)) {
            this.handleCaretakingGift(player, villager, world);
            DialogueStateManager.endDialogue(villager.getUUID());
            this.customDialogueOptions.remove(player.getUUID());
            this.responseIndexMappings.remove(player.getUUID());
            return;
         }

         if ("gift_item".equals(actionId)) {
            this.handleGiftItem(player, villager, world);
            DialogueStateManager.endDialogue(villager.getUUID());
            this.customDialogueOptions.remove(player.getUUID());
            this.responseIndexMappings.remove(player.getUUID());
            return;
         }

         if ("secret_silence".equals(actionId)) {
            this.handleSecretSilence(player, villager, world);
            DialogueStateManager.endDialogue(villager.getUUID());
            this.customDialogueOptions.remove(player.getUUID());
            this.responseIndexMappings.remove(player.getUUID());
            return;
         }

         if ("secret_reveal".equals(actionId)) {
            this.handleSecretReveal(player, villager, world);
            DialogueStateManager.endDialogue(villager.getUUID());
            this.customDialogueOptions.remove(player.getUUID());
            this.responseIndexMappings.remove(player.getUUID());
            return;
         }

         if (actionId.startsWith("rich:")) {
            List<DialogueRegistry.ReplyOption> pending = this.pendingRichReplies.remove(player.getUUID());
            int richIndex;
            try {
               richIndex = Integer.parseInt(actionId.substring(5));
            } catch (NumberFormatException e) {
               richIndex = -1;
            }

            if (pending != null && richIndex >= 0 && richIndex < pending.size()) {
               DialogueRegistry.ReplyOption picked = pending.get(richIndex);
               DialogueRegistry.Reply next;
               try {
                  next = picked.handler.handle(villager, player, actionId);
               } catch (Exception | LinkageError e) {
                  next = null;
               }

               if (next != null) {
                  this.sendRichReply(player, villager, next);
                  return;
               }
            }

            DialogueStateManager.endDialogue(villager.getUUID());
            this.customDialogueOptions.remove(player.getUUID());
            this.responseIndexMappings.remove(player.getUUID());
            return;
         }

         if (actionId.startsWith("custom:")) {
            String optionId = actionId.substring(7);
            DialogueRegistry.Reply richReply = DialogueRegistry.handleRichDialogueOption(villager, player, optionId);
            if (richReply != null) {
               this.customDialogueOptions.remove(player.getUUID());
               this.responseIndexMappings.remove(player.getUUID());
               this.sendRichReply(player, villager, richReply);
               return;
            }

            Component result = DialogueRegistry.handleDialogueOption(villager, player, optionId);
            if (result != null) {
               // Said in the conversation you are already in. This used to print to
               // chat as the screen closed, so another mod's villager line flashed
               // past behind the closing dialogue.
               String vName = VillageQuests.getNameManager().getName(villager);
               String prof = villager.isBaby() ? "child" : professionName(villager.getVillagerData().profession().value());
               Village cVillage = VillageQuests.getVillageManager().findNearestVillage(player.level(), villager.blockPosition());
               int cRep = cVillage != null ? VillageQuests.getReputationManager().getReputation(player, cVillage) : 0;
               String[] customCloseExits = new String[]{"I see.", "Good to know.", "Oh, really?", "Thanks for telling me."};
               DialogueScreens.open(player, DialogueScreens.buildScreen(
                  villager.getUUID(), vName, prof, result.getString(),
                  "custom_reply", VillageQuests.getReputationManager().getReputationLevel(cRep),
                  java.util.List.of(customCloseExits[ThreadLocalRandom.current().nextInt(customCloseExits.length)]),
                  java.util.List.of("cancel")));
               this.responseActionIds.put(player.getUUID(), java.util.List.of("cancel"));
               this.customDialogueOptions.remove(player.getUUID());
               this.responseIndexMappings.remove(player.getUUID());
               return;
            }

            DialogueStateManager.endDialogue(villager.getUUID());
            this.customDialogueOptions.remove(player.getUUID());
            this.responseIndexMappings.remove(player.getUUID());
            return;
         }
      }

      Dialogue dialogue = this.getDialogue(dialogueId);
      if (dialogue == null) {
         this.customDialogueOptions.remove(player.getUUID());
         this.responseIndexMappings.remove(player.getUUID());
      } else {
         List<Integer> indexMapping = this.responseIndexMappings.remove(player.getUUID());
         int originalIndex;
         if (indexMapping != null && responseIndex >= 0 && responseIndex < indexMapping.size()) {
            originalIndex = indexMapping.get(responseIndex);
         } else {
            if (indexMapping != null) {
               this.customDialogueOptions.remove(player.getUUID());
               return;
            }

            originalIndex = responseIndex;
         }

         int internalResponseCount = dialogue.getResponses().size();
         if (originalIndex >= internalResponseCount) {
            List<String> customIds = this.customDialogueOptions.getOrDefault(player.getUUID(), Collections.emptyList());
            int customIndex = originalIndex - internalResponseCount;
            if (customIndex >= 0 && customIndex < customIds.size()) {
               String optionId = customIds.get(customIndex);
               Component response = DialogueRegistry.handleDialogueOption(villager, player, optionId);
               this.customDialogueOptions.remove(player.getUUID());

               // Answered in the conversation, not shouted into chat behind it.
               //
               // Every option a mod registers came through here - "Any mail for me?", the
               // batbox, the garden - and every one of them printed its reply to chat and hung
               // up. You asked a villager a question, the screen vanished, and the answer
               // turned up in the corner as though somebody else had said it. Mod options are
               // the same kind of thing as the built-in ones and now end the same way: the
               // reply on the villager's own screen, with a way to close it.
               //
               // The reply is not a registered dialogue, which is deliberate and safe: the
               // response handler treats an unknown id as "nothing more here" and closes
               // cleanly, which is exactly what its one button should do.
               if (response != null) {
                  String[] customExits = new String[]{"I see.", "Good to know.", "Oh, really?", "Thanks for telling me."};
                  this.sendDialogue(player, villager,
                     new Dialogue("custom_option_reply", response.getString(), -999, 999,
                        Dialogue.DialogueType.IDLE_CHAT)
                        .walkAway(customExits[ThreadLocalRandom.current().nextInt(customExits.length)]));
               } else {
                  DialogueStateManager.endDialogue(villager.getUUID());
               }
            }
         } else {
            List<Dialogue.DialogueResponse> responses = dialogue.getResponses();
            if (originalIndex >= 0 && originalIndex < responses.size()) {
               Dialogue.DialogueResponse response = responses.get(originalIndex);
               ServerLevel worldx = player.level();
               Village village = VillageQuests.getVillageManager().findNearestVillage(worldx, villager.blockPosition());
               if (village != null) {
                  VillageQuests.getReputationManager().modifyReputation(player, village, response.getReputationChange());
               }

               if ("misnomer_offer".equals(dialogueId)) {
                  VillagerQuest pendingQuest = this.pendingWorkQuests.remove(player.getUUID());
                  if (pendingQuest instanceof MisnomerQuest misnomerQuest) {
                     if (originalIndex == 3) {
                        // Nothing decided, nothing recorded. They may ask again.
                        this.sendBeats(player, villager, List.of(pickOne(ThreadLocalRandom.current(),
                           "All right, but don't take too long.", "That's all right. I can wait.", "Think about it. I'll be here.")));
                        return;
                     }

                     if (originalIndex == 0) {
                        this.takeOn(player, villager, misnomerQuest, village);
                     } else if (originalIndex == 2
                        && (
                           misnomerQuest.getMisnomerType() == MisnomerQuest.MisnomerType.SUBSTANCE
                              || misnomerQuest.getMisnomerType() == MisnomerQuest.MisnomerType.VIOLENCE
                              || misnomerQuest.getMisnomerType() == MisnomerQuest.MisnomerType.THEFT
                              || misnomerQuest.getMisnomerType() == MisnomerQuest.MisnomerType.POISON_DELIVERY
                        )) {
                        misnomerQuest.refuseColdly(player);
                        if (village != null) {
                           QuestImpactTracker.recordMisnomerRefusal(village.getId());
                        }
                     } else {
                        misnomerQuest.refuse(player, "refused");
                        if (village != null) {
                           QuestImpactTracker.recordMisnomerRefusal(village.getId());
                        }
                     }

                     // Refusing is the mod's whole teaching, and the villager's answer
                     // to it used to wait for the next visit while the screen closed on
                     // the player's "No." They answer now, and the player leaves last.
                     if (originalIndex != 0) {
                        this.sendHeldClose(player, villager);
                     }
                  }
               } else if (!"work_available_direct".equals(dialogueId)) {
                  if (response.offersQuest() && response.getQuestId() != null) {
                     String villagerName = VillageQuests.getNameManager().getName(villager);
                     int reputation = village != null ? VillageQuests.getReputationManager().getReputation(player, village) : 0;
                     VillagerQuest quest = VillagerQuest.generateQuest(villager, villagerName, reputation, ThreadLocalRandom.current());
                     if (quest != null && village != null) {
                        this.takeOn(player, villager, quest, village);
                     }
                  }

                  if (response.getNextDialogueId() != null) {
                     if ("open_trade".equals(response.getNextDialogueId())) {
                        this.handleTradeResponse(player, villager);
                        return;
                     }

                     if ("work_inquiry".equals(response.getNextDialogueId())) {
                        InteractionLimiter.recordUsed(player.getUUID(), villager.getUUID(), "work");
                        this.handleWorkInquiryResponse(player, villager, worldx, village, false);
                        return;
                     }

                     Dialogue nextDialogue = this.getDialogue(response.getNextDialogueId());
                     if (nextDialogue != null) {
                        Openings.onArrival(player, nextDialogue.getId());
                        if (nextDialogue.getArrivalReputation() != 0 && village != null) {
                           VillageQuests.getReputationManager().modifyReputation(player, village, nextDialogue.getArrivalReputation());
                        }

                        this.sendDialogue(player, villager, nextDialogue);
                     }
                  }
               } else {
                  VillagerQuest pendingQuest = this.pendingWorkQuests.remove(player.getUUID());
                  String vName = VillageQuests.getNameManager().getName(villager);
                  ThreadLocalRandom workRng = ThreadLocalRandom.current();
                  if (pendingQuest != null && originalIndex == 0) {
                     this.takeOn(player, villager, pendingQuest, village);
                  }
               }
            } else {
               this.customDialogueOptions.remove(player.getUUID());
            }
         }
      }
   }

   private void doAbandonQuest(ServerPlayer player, Villager villager, ServerLevel world, Village village) {
      VillagerQuest aq = ActiveQuestManager.getQuestFrom(player, villager.getUUID());
      if (aq != null && aq.getVillagerUuid().equals(villager.getUUID())) {
         String vName = VillageQuests.getNameManager().getName(villager);
         if (aq instanceof MisnomerQuest misnomer && !misnomer.isCompleted()) {
            misnomer.refuse(player, "changed mind");
            ActiveQuestManager.abandonQuest(player, aq, (Village)null);
            if (village != null) {
               QuestImpactTracker.recordMisnomerRefusal(village.getId());
            }
            ThreadLocalRandom abandonRng = ThreadLocalRandom.current();
            String[] misnomerAbandonMsgs = new String[]{
               "All right. I think you're right, really.",
               "You said yes, and now you're saying no? I'm glad, actually.",
               "I thought you'd really do it. I'm glad you didn't."
            };
            justfatlard.village_quests.util.VillagerVoice.queue(player, villager.getUUID(), vName,
               misnomerAbandonMsgs[abandonRng.nextInt(misnomerAbandonMsgs.length)]);
         } else {
            ActiveQuestManager.abandonQuest(player, aq, village);
         }
      }
   }

   private String getCancelText(ServerLevel world, Villager villager, int reputation) {
      return this.getCancelText(world, villager, reputation, false);
   }

   private String getCancelText(ServerLevel world, Villager villager, int reputation, boolean emotionalContext) {
      ThreadLocalRandom rng = ThreadLocalRandom.current();
      if (emotionalContext) {
         String[] empathetic = new String[]{
            "I'm so sorry.",
            "I'll leave you alone now.",
            "Look after yourself.",
            "I'm sorry. I'll go.",
            "I'll come back another day.",
            "I won't keep you.",
            "I understand. I'll go.",
            "Take all the time you need."
         };
         return empathetic[rng.nextInt(empathetic.length)];
      } else {
         long timeOfDay = world.getOverworldClockTime() % 24000L;
         boolean isRaining = Skies.isRaining(world, villager.blockPosition());
         boolean isThundering = world.isThundering();
         boolean isNight = timeOfDay >= 13000L && timeOfDay < 23000L;
         boolean isMorning = timeOfDay < 4000L;
         if (rng.nextDouble() < 0.6) {
            if (isThundering) {
               String[] storm = new String[]{
                  "I should get inside.", "Get inside before the lightning gets worse!", "I'm going indoors.", "I'd better go. This storm's getting bad!"
               };
               return storm[rng.nextInt(storm.length)];
            }

            if (isRaining) {
               String[] rain = new String[]{"I'll let you get out of the rain.", "I need to get dry.", "Stay dry!"};
               return rain[rng.nextInt(rain.length)];
            }

            if (isNight) {
               String[] night = new String[]{"I should get indoors.", "Stay safe tonight!", "I won't keep you up.", "It's getting late. I'll go."};
               return night[rng.nextInt(night.length)];
            }

            if (isMorning) {
               String[] morning = new String[]{"I'll let you start your day.", "It's still early. I'll come back later.", "Have a good morning!"};
               return morning[rng.nextInt(morning.length)];
            }

            if (reputation >= 50) {
               String[] warm = new String[]{"It was good to see you.", "See you soon!", "Look after yourself!", "See you tomorrow, maybe."};
               return warm[rng.nextInt(warm.length)];
            }

            if (reputation < 0) {
               String[] cold = new String[]{"Goodbye.", "Never mind.", "I'm leaving."};
               return cold[rng.nextInt(cold.length)];
            }
         }

         String[] generic = new String[]{
            "I should go.",
            "Anyway.",
            "I'll let you get on with your work.",
            "Later.",
            "That's all, thanks.",
            "I'll come back later.",
            "Goodbye.",
            "Right.",
            "I just came to say hello."
         };
         return generic[rng.nextInt(generic.length)];
      }
   }

   private void handleTradeResponse(ServerPlayer player, Villager villager) {
      villager.setTradingPlayer(player);
      Component title = villager.getDisplayName();
      int level = villager.getVillagerData().level();
      villager.openTradingScreen(player, title, level);
      String tradeVillagerName = VillageQuests.getNameManager().getName(villager);
      RecentActionsMemory.recordAction(player, RecentActionsMemory.ActionType.TRADED, villager.blockPosition(), tradeVillagerName);
      DialogueStateManager.endDialogue(villager.getUUID());
   }

   /** @param sentHere whether another villager sent the player, having said this one needs help */
   private void handleWorkInquiryResponse(ServerPlayer player, Villager villager, ServerLevel world, Village village, boolean sentHere) {
      VillageQuests.getWorkRequestManager().recordWorkRequest(world, player.getUUID(), villager.getUUID());
      String villagerName = VillageQuests.getNameManager().getName(villager);
      int reputation = village != null ? VillageQuests.getReputationManager().getReputation(player, village) : 0;
      ThreadLocalRandom workRng = ThreadLocalRandom.current();
      if (!sentHere && VillagerMemory.isSelfSufficient(villager) && workRng.nextFloat() < 0.3F) {
         String declineText = this.getSelfSufficientDecline(villagerName, reputation, villager.getUUID());
         String reputationBand = VillageQuests.getReputationManager().getReputationLevel(reputation);
         VillagerProfession prof = (VillagerProfession)villager.getVillagerData().profession().value();
         String profName = professionName(prof);
         String cancelText = this.getCancelText(world, villager, reputation, false);
         VillagerMemory.recordMemory(villager.getUUID(), VillagerMemory.MemoryType.INDEPENDENCE_RESPECTED);
         List<String> actionIds = new ArrayList<>(List.of("cancel"));
         this.responseActionIds.put(player.getUUID(), actionIds);
         this.responseIndexMappings.put(player.getUUID(), List.of(-1));
         DialogueScreens.open(player,
            DialogueScreens.buildScreen(villager.getUUID(), villagerName, profName, declineText, "no_work_available", reputationBand, List.of(cancelText), actionIds)
         );
      } else {
         VillagerQuest quest;
         if (sentHere) {
            quest = VillagerQuest.generateOwnWork(
               villager, villagerName, reputation, workRng, village != null ? village.getBiomeType() : "plains", player.getUUID()
            );
         } else if (workRng.nextDouble() < 0.15) {
            quest = null;
         } else {
            quest = VillagerQuest.generateQuest(
               villager, villagerName, reputation, workRng, village != null ? village.getBiomeType() : "plains", player.getUUID()
            );
         }

         if (quest != null) {
            this.pendingWorkQuests.put(player.getUUID(), quest);
            if (quest instanceof MisnomerQuest misnomerQuest) {
               this.sendMisnomerOffer(player, villager, misnomerQuest);
            } else {
               this.sendWorkOffer(player, villager, quest);
            }
         } else {
            ThreadLocalRandom rng = ThreadLocalRandom.current();
            String[] noWorkTexts = new String[]{
               "I haven't got anything for you today. Try asking somebody else.",
               "I don't need any help, thank you. Ask the others!",
               "Not today, thank you. I've got everything done.",
               "There's nothing to do today!",
               "No, thank you. I can manage.",
               "No, I've finished everything! I can hardly believe it."
            };
            String noWorkText = noWorkTexts[rng.nextInt(noWorkTexts.length)];
            if (rng.nextDouble() < 0.15 && village != null) {
               List<Villager> nearbyVillagers = world.getEntities(EntityTypeTest.forClass(Villager.class), new AABB(villager.blockPosition()).inflate(48.0), v -> !v.getUUID().equals(villager.getUUID()) && !v.isBaby()
               );
               String hintVillagerName = !nearbyVillagers.isEmpty()
                  ? VillageQuests.getNameManager().getName(nearbyVillagers.get(rng.nextInt(nearbyVillagers.size())))
                  : "someone";
               List<String> availableHints = new ArrayList<>();
               if (reputation >= 25) {
                  availableHints.add("I haven't got anything. But " + hintVillagerName + " told me about something strange this morning. Go and ask them!");
               }

               availableHints.add("I don't need anything. You could always put some torches up, if you're bored!");
               if (reputation >= 50) {
                  availableHints.add("Not today, thank you. But go and say hello to the others! They like it when you talk to them.");
               }

               if (!availableHints.isEmpty()) {
                  noWorkText = availableHints.get(rng.nextInt(availableHints.size()));
               }
            }

            String cancelText = this.getCancelText(world, villager, reputation, false);
            VillagerProfession prof = (VillagerProfession)villager.getVillagerData().profession().value();
            String profName = professionName(prof);
            boolean noWorkHasProfession = !"none".equals(profName) && !"nitwit".equals(profName);
            String repBand = VillageQuests.getReputationManager().getReputationLevel(reputation);
            List<String> noWorkButtons;
            List<String> noWorkActionIds;
            List<Integer> noWorkIndices;
            if (noWorkHasProfession) {
               String tradeText = DialogueContent.generateTradeText(villager, player, reputation);
               noWorkButtons = List.of(tradeText, cancelText);
               noWorkActionIds = new ArrayList<>(List.of("open_trade", "cancel"));
               noWorkIndices = List.of(-1, -1);
            } else {
               noWorkButtons = List.of(cancelText);
               noWorkActionIds = new ArrayList<>(List.of("cancel"));
               noWorkIndices = List.of(-1);
            }

            this.responseActionIds.put(player.getUUID(), noWorkActionIds);
            this.responseIndexMappings.put(player.getUUID(), noWorkIndices);
            DialogueScreens.open(player,
               DialogueScreens.buildScreen(villager.getUUID(), villagerName, profName, noWorkText, "no_work_available", repBand, noWorkButtons, noWorkActionIds)
            );
         }
      }
   }

   private void sendMisnomerOffer(ServerPlayer player, Villager villager, MisnomerQuest misnomerQuest) {
      ServerLevel world = player.level();
      Village village = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
      String villagerName = VillageQuests.getNameManager().getName(villager);
      int reputation = VillageQuests.getReputationManager().getReputation(player, village);
      String reputationBand = VillageQuests.getReputationManager().getReputationLevel(reputation);
      VillagerProfession profession = (VillagerProfession)villager.getVillagerData().profession().value();
      String professionName = professionName(profession);
      String dialogueText = misnomerQuest.getDescription();
      ThreadLocalRandom rng = ThreadLocalRandom.current();
      String refuseLabel = MisnomerQuest.getMisnomerRefuseLabel(misnomerQuest.getMisnomerType(), rng);
      String acceptLabel = MisnomerQuest.getMisnomerAcceptLabel(misnomerQuest.getMisnomerType(), rng);
      MisnomerQuest.MisnomerType mType = misnomerQuest.getMisnomerType();
      List<String> responseTexts;
      if (mType != MisnomerQuest.MisnomerType.SUBSTANCE
         && mType != MisnomerQuest.MisnomerType.VIOLENCE
         && mType != MisnomerQuest.MisnomerType.THEFT
         && mType != MisnomerQuest.MisnomerType.POISON_DELIVERY) {
         responseTexts = List.of(acceptLabel, refuseLabel);
      } else {
         String coldRefuseLabel = MisnomerQuest.getMisnomerColdRefuseLabel(mType, rng);
         responseTexts = List.of(acceptLabel, refuseLabel, coldRefuseLabel);
      }

      // Fresh mappings: index order here (0=accept, 1=refuse, 2=cold refuse, 3=not
      // yet) is the contract the "misnomer_offer" branch in handleResponse resolves
      // against. Not every type has a cold refusal, so the indices are explicit.
      List<String> misnomerActionIds = new ArrayList<>();
      List<Integer> misnomerIndices = new ArrayList<>();

      for (int i = 0; i < responseTexts.size(); i++) {
         misnomerActionIds.add("dialogue_response");
         misnomerIndices.add(i);
      }

      // Delay is an answer too. The ethos names it beside refusal, and a screen
      // with only yes and no was forcing a verdict on the spot.
      responseTexts = new ArrayList<>(responseTexts);
      responseTexts.add(pickOne(rng, "I need to think about it.", "Not tonight. Ask me again tomorrow.", "Let me sleep on it."));
      misnomerActionIds.add("dialogue_response");
      misnomerIndices.add(3);

      this.responseActionIds.put(player.getUUID(), misnomerActionIds);
      this.responseIndexMappings.put(player.getUUID(), misnomerIndices);
      this.customDialogueOptions.remove(player.getUUID());
      DialogueScreens.open(player,
         DialogueScreens.buildScreen(villager.getUUID(), villagerName, professionName, dialogueText, "misnomer_offer", reputationBand, responseTexts, misnomerActionIds)
      );
   }

   private void sendMysteryAccusation(ServerPlayer player, Villager villager, MysteryQuest mysteryQuest) {
      ServerLevel world = player.level();
      Village village = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
      String villagerName = VillageQuests.getNameManager().getName(villager);
      int reputation = VillageQuests.getReputationManager().getReputation(player, village);
      String reputationBand = VillageQuests.getReputationManager().getReputationLevel(reputation);
      VillagerProfession profession = (VillagerProfession)villager.getVillagerData().profession().value();
      String professionName = professionName(profession);
      boolean collision = MysteryQuest.checkSecretCollision(player, mysteryQuest);
      ThreadLocalRandom rng = ThreadLocalRandom.current();
      String dialogueText;
      if (collision) {
         String[] collisionPrompts = new String[]{
            "You've asked everybody now. Who do you think did it?",
            "Do you know who it was? Please tell me!",
            "You've talked to everybody. Who was it?"
         };
         dialogueText = collisionPrompts[rng.nextInt(collisionPrompts.length)];
      } else {
         String[] accusationPrompts = new String[]{
            "You've been asking around. Who do you think did it?",
            "Thank you for asking everybody. So who did it?",
            "Did you find out who it was?",
            "What did people tell you? Who was it?"
         };
         dialogueText = accusationPrompts[rng.nextInt(accusationPrompts.length)];
      }

      String[] options = mysteryQuest.getAccusationOptions();
      List<String> responseTexts = new ArrayList<>();
      List<String> actionIds = new ArrayList<>();
      List<Integer> indexMapping = new ArrayList<>();
      String[][] accusationFormats = new String[][]{{"It was %s.", "I think it was %s.", "I'm sure it was %s.", "It must have been %s."}};

      for (int i = 0; i < options.length; i++) {
         String[] formats = accusationFormats[0];
         responseTexts.add(String.format(formats[rng.nextInt(formats.length)], options[i]));
         actionIds.add("mystery_accuse");
         indexMapping.add(i);
      }

      if (collision) {
         String[] silenceTexts = new String[]{"I know, but I promised not to say.", "I can't tell you.", "I'm not going to say."};
         responseTexts.add(silenceTexts[rng.nextInt(silenceTexts.length)]);
         actionIds.add("mystery_protect_secret");
         indexMapping.add(options.length);
      }

      responseTexts.add("I'm not sure yet. I need more time.");
      actionIds.add("cancel");
      indexMapping.add(-1);
      this.responseIndexMappings.put(player.getUUID(), indexMapping);
      this.responseActionIds.put(player.getUUID(), actionIds);
      DialogueScreens.open(player,
         DialogueScreens.buildScreen(villager.getUUID(), villagerName, professionName, dialogueText, "mystery_accusation", reputationBand, responseTexts, actionIds)
      );
   }

   private void sendWorkOffer(ServerPlayer player, Villager villager, VillagerQuest quest) {
      ServerLevel world = player.level();
      Village village = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
      int reputation = VillageQuests.getReputationManager().getReputation(player, village);
      String villagerName = VillageQuests.getNameManager().getName(villager);
      String reputationBand = VillageQuests.getReputationManager().getReputationLevel(reputation);
      VillagerProfession profession = (VillagerProfession)villager.getVillagerData().profession().value();
      String professionName = professionName(profession);
      ThreadLocalRandom rng = ThreadLocalRandom.current();
      String dialogueText = stripNamePrefix(quest.getDescription(), villagerName);
      Item giveItem = quest.getGiveItem();
      Item needItem = quest.getSubmissionItem();
      DialogueScreens.ItemHint itemHint = null;
      if (giveItem != null) {
         itemHint = DialogueScreens.ItemHint.give(giveItem, quest.getGiveAmount());
      } else if (needItem != null) {
         itemHint = DialogueScreens.ItemHint.need(needItem, quest.getSubmissionAmount());
      }

      if (rng.nextDouble() < 0.4) {
         dialogueText = WORK_OFFER_BRIDGES[rng.nextInt(WORK_OFFER_BRIDGES.length)] + dialogueText;
      }

      String[] acceptVariants = new String[]{
         "I'll do it.", "Of course I will.", "Leave it to me.", "No problem!", "I can do that.", "All right.", "I'll sort it out.", "All right, I'll start now."
      };
      String acceptText = acceptVariants[rng.nextInt(acceptVariants.length)];
      boolean hasActiveQuest = ActiveQuestManager.hasActiveQuest(player);
      String declineText;
      if (hasActiveQuest) {
         String[] busyVariants = new String[]{
            "I'm already helping somebody else.",
            "I've got too much to do at the moment.",
            "I'm in the middle of something.",
            "Ask me again when I've finished my other job.",
            "I've got to finish something else first.",
            "I'd like to, but not right now."
         };
         declineText = busyVariants[rng.nextInt(busyVariants.length)];
      } else {
         long timeOfDay = world.getOverworldClockTime() % 24000L;
         boolean isNight = timeOfDay >= 13000L;
         if (isNight) {
            String[] nightDecline = new String[]{"Not tonight.", "It's too dark for that.", "Maybe in the morning."};
            declineText = nightDecline[rng.nextInt(nightDecline.length)];
         } else if (Skies.isRaining(world, villager.blockPosition())) {
            String[] rainDecline = new String[]{"Not in this weather.", "Maybe when the rain stops.", "I'd rather stay dry."};
            declineText = rainDecline[rng.nextInt(rainDecline.length)];
         } else {
            String[] genericDecline = new String[]{"Not today.", "Maybe another time.", "I'm too busy, sorry.", "I can't right now.", "Not this time."};
            declineText = genericDecline[rng.nextInt(genericDecline.length)];
         }
      }

      List<String> responseTexts = new ArrayList<>(List.of(acceptText, declineText));
      List<String> offerActionIds = new ArrayList<>(List.of("accept_work", "decline_work"));
      List<Integer> offerIndices = new ArrayList<>(List.of(0, 1));
      // Occasional second beat: asking about payment routes through the
      // work_payment / work_negotiation dialogues before committing.
      if (!hasActiveQuest && rng.nextDouble() < 0.25 && this.getDialogue("work_payment") != null) {
         responseTexts.add("What will you give me for it?");
         offerActionIds.add("work_show_payment");
         offerIndices.add(-1);
      }

      this.responseActionIds.put(player.getUUID(), offerActionIds);
      this.responseIndexMappings.put(player.getUUID(), offerIndices);
      DialogueScreens.open(player,
         DialogueScreens.buildScreen(villager.getUUID(), villagerName, professionName, dialogueText, "work_available_direct", reputationBand, responseTexts, offerActionIds, itemHint)
      );
   }

   /**
    * The haggling interlude ("work_payment" then optionally "work_negotiation").
    * Screen labels and villager text come straight from the registered
    * dialogues; actions are resolved from each response's authored metadata
    * (offersQuest -> accept the PENDING quest, next id work_negotiation ->
    * press further, anything else -> walk away). The registry fallback can't
    * be used here: its offersQuest path would generate a fresh random quest
    * instead of the one this villager just described.
    */
   private void sendNegotiationBeat(ServerPlayer player, Villager villager, String dialogueId) {
      Dialogue dialogue = this.getDialogue(dialogueId);
      if (dialogue == null) {
         DialogueStateManager.endDialogue(villager.getUUID());
      } else {
         ServerLevel world = player.level();
         Village village = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
         int reputation = VillageQuests.getReputationManager().getReputation(player, village);
         String villagerName = VillageQuests.getNameManager().getName(villager);
         String reputationBand = VillageQuests.getReputationManager().getReputationLevel(reputation);
         String profName = professionName((VillagerProfession)villager.getVillagerData().profession().value());
         List<String> responseTexts = new ArrayList<>();
         List<String> beatActionIds = new ArrayList<>();
         List<Integer> beatIndices = new ArrayList<>();

         for (int i = 0; i < dialogue.getResponses().size(); i++) {
            Dialogue.DialogueResponse response = dialogue.getResponses().get(i);
            String action;
            if (response.offersQuest()) {
               action = "accept_pending_work";
            } else if ("work_negotiation".equals(response.getNextDialogueId())) {
               action = "work_show_negotiation";
            } else {
               action = "decline_work";
            }

            responseTexts.add(response.getText());
            beatActionIds.add(action);
            beatIndices.add(i);
         }

         this.responseActionIds.put(player.getUUID(), beatActionIds);
         this.responseIndexMappings.put(player.getUUID(), beatIndices);
         this.customDialogueOptions.remove(player.getUUID());
         DialogueScreens.open(player,
            DialogueScreens.buildScreen(villager.getUUID(), villagerName, profName, dialogue.getText(), dialogueId, reputationBand, responseTexts, beatActionIds)
         );
      }
   }

   /** Applies the authored reputation delta of the clicked negotiation response. */
   private void applyResponseReputation(ServerPlayer player, Villager villager, ServerLevel world, String dialogueId, int responseIndex) {
      Dialogue dialogue = this.getDialogue(dialogueId);
      if (dialogue != null && responseIndex >= 0 && responseIndex < dialogue.getResponses().size()) {
         int delta = dialogue.getResponses().get(responseIndex).getReputationChange();
         if (delta != 0) {
            Village village = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
            if (village != null) {
               VillageQuests.getReputationManager().modifyReputation(player, village, delta);
            }
         }
      }
   }

   /**
    * Shows a rich reply from the registry: the villager's line, the reply's own
    * options as "rich:{i}" buttons, and its walk-away as the exit. Each rich
    * screen replaces the previous one's pending options, so a chain is as deep
    * as its handlers keep returning replies.
    */
   private void sendRichReply(ServerPlayer player, Villager villager, DialogueRegistry.Reply reply) {
      String vName = VillageQuests.getNameManager().getName(villager);
      String prof = villager.isBaby() ? "child" : professionName(villager.getVillagerData().profession().value());
      Village village = VillageQuests.getVillageManager().findNearestVillage(player.level(), villager.blockPosition());
      int rep = village != null ? VillageQuests.getReputationManager().getReputation(player, village) : 0;
      List<String> texts = new ArrayList<>();
      List<String> actions = new ArrayList<>();

      for (int i = 0; i < reply.options.size(); i++) {
         texts.add(reply.options.get(i).label);
         actions.add("rich:" + i);
      }

      texts.add(reply.walkAwayLabel != null ? reply.walkAwayLabel : "*leave*");
      actions.add("walk_away");
      this.pendingRichReplies.put(player.getUUID(), new ArrayList<>(reply.options));
      this.responseActionIds.put(player.getUUID(), actions);
      this.responseIndexMappings.remove(player.getUUID());
      this.customDialogueOptions.remove(player.getUUID());
      DialogueScreens.open(player,
         DialogueScreens.buildScreen(
            villager.getUUID(), vName, prof, reply.text.getString(), "custom_reply",
            VillageQuests.getReputationManager().getReputationLevel(rep), texts, actions
         )
      );
   }

   /**
    * Whatever this villager was holding for the player, said now as the close of
    * the moment that caused it, instead of opening the next conversation as
    * though they had only just thought of it. Returns false when nothing was
    * held, so the caller can fall back to its own close.
    */
   private boolean sendHeldClose(ServerPlayer player, Villager villager) {
      List<List<String>> held = justfatlard.village_quests.util.VillagerVoice.drain(player, villager.getUUID());
      if (held.isEmpty()) {
         return false;
      }

      List<String> beats = new ArrayList<>();
      held.forEach(beats::addAll);
      this.sendBeats(player, villager, beats);
      return true;
   }

   /**
    * Takes the work on, and has its giver say what there is to do before the player goes: the same words
    * the quest book keeps, on a screen that waits to be read. With no room for it, only what was held is said.
    */
   private void takeOn(ServerPlayer player, Villager villager, VillagerQuest quest, Village village) {
      if (!ActiveQuestManager.acceptQuest(player, quest, village)) {
         this.sendHeldClose(player, villager);
         return;
      }

      List<String> beats = new ArrayList<>();
      justfatlard.village_quests.util.VillagerVoice.drain(player, villager.getUUID()).forEach(beats::addAll);
      String whatToDo = QuestBook.whatToDo(player, quest);
      if (!whatToDo.isBlank()) beats.addAll(DialogueScreens.screensOf("Thank you!\n\n" + whatToDo));
      if (!beats.isEmpty()) this.sendRichReply(player, villager, beatChain(beats, 0, whatToDo.isBlank() ? BEAT_CLOSE : TAKEN_CLOSE));
   }

   private static final String[] TAKEN_CLOSE = new String[]{"I'll see to it.", "Leave it to me.", "I'm on my way."};
   private static final String[] BEAT_CONTINUE = new String[]{"I'm listening.", "And then?", "Go on.", "What happened?"};
   private static final String[] BEAT_LEAVE_EARLY = new String[]{"I'm sorry, I have to go.", "I should go."};
   private static final String[] BEAT_CLOSE = new String[]{"Thank you for telling me.", "I see.", "I'm glad you told me.", "I'll let you get on.", "Look after yourself."};

   /**
    * Several lines said in one breath, a screen per beat. The pause between
    * beats used to be a timer on chat messages; now it is the player choosing
    * to stay for the next one, which is what a pause in a confession actually
    * is. Leaving early is always a button, and the villager still speaks last
    * on whichever beat the player leaves from.
    */
   private void sendBeats(ServerPlayer player, Villager villager, List<String> beats) {
      if (beats.isEmpty()) {
         return;
      }

      this.sendRichReply(player, villager, beatChain(beats, 0, BEAT_CLOSE));
   }

   private static DialogueRegistry.Reply beatChain(List<String> beats, int index, String[] close) {
      ThreadLocalRandom rng = ThreadLocalRandom.current();
      DialogueRegistry.Reply reply = DialogueRegistry.Reply.of(beats.get(index));
      if (index < beats.size() - 1) {
         reply.option(BEAT_CONTINUE[rng.nextInt(BEAT_CONTINUE.length)], (v, p, id) -> beatChain(beats, index + 1, close));
         reply.walkAway(BEAT_LEAVE_EARLY[rng.nextInt(BEAT_LEAVE_EARLY.length)]);
      } else {
         reply.walkAway(close[rng.nextInt(close.length)]);
      }

      return reply;
   }

   private void sendDialogue(ServerPlayer player, Villager villager, Dialogue dialogue) {
      ServerLevel world = player.level();
      Village village = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
      int reputation = VillageQuests.getReputationManager().getReputation(player, village);
      String villagerName = VillageQuests.getNameManager().getName(villager);
      String dialogueText = dialogue.getText();
      List<String> responseTexts = dialogue.getResponses().stream().map(Dialogue.DialogueResponse::getText).toList();
      VillagerProfession profession = (VillagerProfession)villager.getVillagerData().profession().value();
      boolean isChild = villager.isBaby();
      String professionName = isChild ? "child" : professionName(profession);
      boolean hasQuests = !ActiveQuestManager.hasActiveQuest(player);
      String reputationBand = VillageQuests.getReputationManager().getReputationLevel(reputation);
      // Always install fresh mappings for this screen. Without this, a screen
      // dismissed with Escape leaves the previous screen's action ids behind,
      // and a click here would fire whatever action sat at that index on the
      // OLD screen (e.g. "I see." on an absence recap opening the trade screen).
      List<String> ownActionIds = new ArrayList<>();
      List<Integer> ownIndices = new ArrayList<>();

      for (int i = 0; i < responseTexts.size(); i++) {
         ownActionIds.add("dialogue_response");
         ownIndices.add(i);
      }

      if (dialogue.getWalkAwayLabel() != null) {
         responseTexts = new ArrayList<>(responseTexts);
         responseTexts.add(dialogue.getWalkAwayLabel());
         ownActionIds.add("walk_away");
         ownIndices.add(-1);
      }

      this.responseActionIds.put(player.getUUID(), ownActionIds);
      this.responseIndexMappings.put(player.getUUID(), ownIndices);
      this.customDialogueOptions.remove(player.getUUID());
      DialogueScreens.open(player,
         DialogueScreens.buildScreen(villager.getUUID(), villagerName, professionName, dialogueText, dialogue.getId(), reputationBand, responseTexts, ownActionIds)
      );
   }

   private boolean isFirstMeeting(UUID playerId, UUID villagerId) {
      Set<UUID> met = this.metVillagers.computeIfAbsent(playerId, k -> ConcurrentHashMap.newKeySet());
      boolean firstTime = met.add(villagerId);
      if (firstTime) {
         this.markMetDirty();
      }

      return firstTime;
   }

   private boolean isSecondVisit(UUID playerId, UUID villagerId) {
      Set<UUID> met = this.metVillagers.getOrDefault(playerId, Collections.emptySet());
      if (!met.contains(villagerId)) {
         return false;
      } else {
         Set<UUID> used = this.secondVisitUsed.computeIfAbsent(playerId, k -> new HashSet<>());
         return used.add(villagerId);
      }
   }

   private Dialogue getGatheringAttendedGreeting() {
      String[] ids = new String[]{"gathering_attended_1", "gathering_attended_2", "gathering_attended_3"};
      return this.getDialogue(ids[ThreadLocalRandom.current().nextInt(ids.length)]);
   }

   private Dialogue getGatheringMissedGreeting() {
      String[] ids = new String[]{"gathering_missed_1", "gathering_missed_2", "gathering_missed_3", "gathering_missed_4", "gathering_missed_5"};
      return this.getDialogue(ids[ThreadLocalRandom.current().nextInt(ids.length)]);
   }

   private Dialogue getGatheringGossip() {
      String[] ids = new String[]{"gossip_gathering_food", "gossip_gathering_song", "gossip_gathering_quiet"};
      return this.getDialogue(ids[ThreadLocalRandom.current().nextInt(ids.length)]);
   }

   private VillagerMemory.Remembered getRecentMemoryGreeting(UUID villagerUuid) {
      ThreadLocalRandom rng = ThreadLocalRandom.current();
      VillagerMemory.MemoryType[] memoryTypes = VillagerMemory.MemoryType.values();

      for (VillagerMemory.MemoryType type : memoryTypes) {
         float strength = VillagerMemory.getMemoryStrength(villagerUuid, type);
         if (!(strength <= 0.8F)) {
            switch (type) {
               case HOME_REBUILT:
                  String[] homeLines = new String[]{
                     "It's good to see you! I love what you built for us.", "Hello! I never thanked you properly for building that. Thank you!"
                  };
                  return new VillagerMemory.Remembered(type, homeLines[rng.nextInt(homeLines.length)]);
               case GOLEM_HEALED:
                  String[] golemLines = new String[]{
                     "The golem's still going strong, thanks to you!",
                     "I watched the golem walk all around the village today. Thank you for mending it!"
                  };
                  return new VillagerMemory.Remembered(type, golemLines[rng.nextInt(golemLines.length)]);
               case TOOL_REPAIRED:
                  String[] toolLines = new String[]{
                     "I used my tool today, and it works perfectly! Thank you.", "Hello! Thank you again for mending my tool."
                  };
                  return new VillagerMemory.Remembered(type, toolLines[rng.nextInt(toolLines.length)]);
               case CHILD_RESCUED:
                  String[] childLines = new String[]{
                     "My little one is safe because of you. I'll never forget it.", "Thank you for bringing my little one home."
                  };
                  return new VillagerMemory.Remembered(type, childLines[rng.nextInt(childLines.length)]);
               case VIOLENCE_REFUSED:
               case SABOTAGE_REFUSED:
               case THEFT_REFUSED:
               case SUBSTANCE_REFUSED:
                  String[] refusalLines = new String[]{
                     "Thank you for saying no, when I asked you to do that bad thing.", "I asked you to do something wrong, and you said no. I'm glad."
                  };
                  return new VillagerMemory.Remembered(type, refusalLines[rng.nextInt(refusalLines.length)]);
               case MYSTERY_RESOLVED:
                  String[] mysteryLines = new String[]{
                     "Thank you for finding out what happened!", "I'm so glad you found out the truth. Thank you."
                  };
                  return new VillagerMemory.Remembered(type, mysteryLines[rng.nextInt(mysteryLines.length)]);
               case NIGHT_DEFENDED:
                  String[] nightLines = new String[]{"Thank you for staying with me that night.", "You came to see me when it was dark. I won't forget that."};
                  return new VillagerMemory.Remembered(type, nightLines[rng.nextInt(nightLines.length)]);
               case TAUGHT_SAFELY:
                  return new VillagerMemory.Remembered(type, "My little one still talks about what you taught them!");
               case FED_THE_HUNGRY:
                  return new VillagerMemory.Remembered(type, "I'm eating much better now, thanks to you!");
               case ANIMAL_RESCUED:
                  return new VillagerMemory.Remembered(type, "The animals are much happier now, thanks to you!");
            }
         }
      }

      return null;
   }

   private String getCaretakingOpportunity(Villager villager, ServerPlayer player) {
      UUID villagerUuid = villager.getUUID();
      long clock = player.level().getOverworldClockTime();
      if (giftDays.gaveToday(player.getUUID(), villagerUuid, clock)) return null;
      boolean isStruggling = false;
      if (VillagerMemory.getMemoryStrength(villagerUuid, VillagerMemory.MemoryType.GOLEM_LOST) > 0.5F) {
         isStruggling = true;
      } else if (VillagerMemory.getMemoryStrength(villagerUuid, VillagerMemory.MemoryType.HOME_DESTROYED) > 0.5F) {
         isStruggling = true;
      } else if (VillagerMemory.getMemoryStrength(villagerUuid, VillagerMemory.MemoryType.FRIEND_TRANSFORMED) > 0.5F) {
         isStruggling = true;
      } else if (VillagerMemory.getMemoryStrength(villagerUuid, VillagerMemory.MemoryType.TRUST_BETRAYED) > 0.5F) {
         isStruggling = true;
      } else if (WitnessedDeathTracker.isGrieving(villagerUuid)) {
         isStruggling = true;
      } else {
         ServerLevel world = player.level();
         VillagerMoodManager.Mood mood = VillagerMoodManager.getMood(villager, world, player);
         if (mood == VillagerMoodManager.Mood.WITHDRAWN || mood == VillagerMoodManager.Mood.ANXIOUS) {
            isStruggling = giftDays.today(player.getUUID(), villagerUuid, clock, CHEER_ONE_IN);
         }
      }

      if (!isStruggling) {
         return null;
      } else {
         Inventory inventory = player.getInventory();

         for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty()) {
               Item item = stack.getItem();
               if (item == Items.MUSHROOM_STEW || item == Items.BEETROOT_SOUP) {
                  this.pendingCareItem.put(player.getUUID(), item);
                  String[] soupLabels = new String[]{
                     "You look hungry. Would you like some soup?", "I've got some soup for you.", "When did you last eat? Here, have this."
                  };
                  return soupLabels[ThreadLocalRandom.current().nextInt(soupLabels.length)];
               }

               if (item == Items.BREAD) {
                  this.pendingCareItem.put(player.getUUID(), item);
                  String[] breadLabels = new String[]{"I've got some bread for you.", "Here, have some bread.", "Would you like some bread?"};
                  return breadLabels[ThreadLocalRandom.current().nextInt(breadLabels.length)];
               }

               if (item == Items.COOKIE) {
                  this.pendingCareItem.put(player.getUUID(), item);
                  String[] cookieLabels = new String[]{
                     "Here, have something sweet.",
                     "I've got a cookie for you.",
                     "Would a cookie help?"
                  };
                  return cookieLabels[ThreadLocalRandom.current().nextInt(cookieLabels.length)];
               }

               if (item == Items.HONEY_BOTTLE) {
                  this.pendingCareItem.put(player.getUUID(), item);
                  String[] honeyLabels = new String[]{
                     "Honey's good for you. Here, have some.", "I've got some honey for you.", "Would you like some honey?"
                  };
                  return honeyLabels[ThreadLocalRandom.current().nextInt(honeyLabels.length)];
               }

               if (item == Items.POPPY
                  || item == Items.DANDELION
                  || item == Items.CORNFLOWER
                  || item == Items.BLUE_ORCHID
                  || item == Items.ALLIUM
                  || item == Items.AZURE_BLUET
                  || item == Items.RED_TULIP
                  || item == Items.ORANGE_TULIP
                  || item == Items.WHITE_TULIP
                  || item == Items.PINK_TULIP
                  || item == Items.OXEYE_DAISY
                  || item == Items.LILY_OF_THE_VALLEY
                  || item == Items.SUNFLOWER
                  || item == Items.LILAC
                  || item == Items.ROSE_BUSH
                  || item == Items.PEONY
                  || item == Items.TORCHFLOWER
                  || item == Items.PITCHER_PLANT) {
                  this.pendingCareItem.put(player.getUUID(), item);
                  String[] flowerLabels = new String[]{
                     "I've got a flower for you.", "Would you like this flower?", "I picked this for you.", "I thought this might cheer you up."
                  };
                  return flowerLabels[ThreadLocalRandom.current().nextInt(flowerLabels.length)];
               }
            }
         }

         return null;
      }
   }

   private void handleCaretakingGift(ServerPlayer player, Villager villager, ServerLevel world) {
      Item careItem = this.pendingCareItem.remove(player.getUUID());
      if (careItem != null) {
         Inventory inventory = player.getInventory();

         for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && stack.getItem() == careItem) {
               stack.shrink(1);
               break;
            }
         }

         giftDays.gave(player.getUUID(), villager.getUUID(), world.getOverworldClockTime());
         this.markMetDirty();
         VillagerMemory.recordMemory(villager.getUUID(), VillagerMemory.MemoryType.CARETAKING_RECEIVED);
         String villagerName = VillageQuests.getNameManager().getName(villager);
         this.sendBeats(player, villager, List.of("Thank you."));
         ThreadLocalRandom rng = ThreadLocalRandom.current();
         long delayMinutes = 3 + rng.nextInt(3);
         String itemDesc = getItemDescription(careItem);
         MinecraftServer server = world.getServer();
         UUID playerId = player.getUUID();
         justfatlard.village_quests.util.ScheduledActions.scheduleServerAction(server, delayMinutes * 60L * 20L, () -> {
            ThreadLocalRandom mailRng = ThreadLocalRandom.current();
            String[] mailMessages = new String[]{
               "Thank you for what you gave me. It really cheered me up.\n\n- " + villagerName,
               "Thank you for the " + itemDesc + ". It was so kind of you.\n\n- " + villagerName,
               "You noticed that I was sad, and you were kind to me. Thank you.\n\n- " + villagerName
            };
            String message = mailMessages[mailRng.nextInt(mailMessages.length)];
            MailSystemIntegration.sendLetterFromVillager(server, playerId, villagerName, "A note", message);
         });
      }
   }

   private static String getItemDescription(Item item) {
      if (item == Items.MUSHROOM_STEW || item == Items.BEETROOT_SOUP) {
         return "soup";
      } else if (item == Items.BREAD) {
         return "bread";
      } else if (item == Items.COOKIE) {
         return "cookie";
      } else {
         return item == Items.HONEY_BOTTLE ? "honey" : "flower";
      }
   }

   private String getGiftOpportunity(Villager villager, ServerPlayer player, ServerLevel world) {
      long clock = world.getOverworldClockTime();
      if (!giftDays.today(player.getUUID(), villager.getUUID(), clock, FAVOURITE_ONE_IN)) return null;

      Inventory inventory = player.getInventory();
      String profId = professionName((VillagerProfession)villager.getVillagerData().profession().value());
      Item affinityItem = getVillagerAffinity(villager.getUUID(), profId);
      ThreadLocalRandom rng = ThreadLocalRandom.current();

      for (int i = 0; i < inventory.getContainerSize(); i++) {
         ItemStack stack = inventory.getItem(i);
         if (!stack.isEmpty() && stack.getItem() == affinityItem) {
            this.pendingGiftItem.put(player.getUUID(), affinityItem);
            String[] labels = new String[]{"I heard you like these.", "This is for you.", "I thought of you when I found this."};
            return labels[rng.nextInt(labels.length)];
         }
      }

      if (!giftDays.today(player.getUUID(), villager.getUUID(), clock, GIFT_ONE_IN)) return null;

      Item bestFlower = null;
      Item bestFood = null;
      Item bestSweet = null;
      Item bestCrafted = null;
      Item bestPrecious = null;

      for (int ix = 0; ix < inventory.getContainerSize(); ix++) {
         ItemStack stack = inventory.getItem(ix);
         if (!stack.isEmpty()) {
            Item item = stack.getItem();
            if (bestFlower == null && isGiftFlower(item)) {
               bestFlower = item;
            } else if (bestFood == null && isGiftFood(item)) {
               bestFood = item;
            } else if (bestSweet == null && isGiftSweet(item)) {
               bestSweet = item;
            } else if (bestCrafted == null && isGiftCrafted(item)) {
               bestCrafted = item;
            } else if (bestPrecious == null && isGiftPrecious(item)) {
               bestPrecious = item;
            }
         }
      }

      if (bestFlower != null) {
         this.pendingGiftItem.put(player.getUUID(), bestFlower);
         String name = getGiftItemName(bestFlower);
         String[] labels = new String[]{"Would you like this " + name + "?", "I picked this for you."};
         return labels[rng.nextInt(labels.length)];
      } else if (bestFood != null) {
         this.pendingGiftItem.put(player.getUUID(), bestFood);
         String[] labels = new String[]{"Here, I made too much.", "Are you hungry? Have this."};
         return labels[rng.nextInt(labels.length)];
      } else if (bestSweet != null) {
         this.pendingGiftItem.put(player.getUUID(), bestSweet);
         String[] labels = new String[]{"Would you like some? It's good!", "Here, have something sweet."};
         return labels[rng.nextInt(labels.length)];
      } else if (bestCrafted != null) {
         this.pendingGiftItem.put(player.getUUID(), bestCrafted);
         String[] labels = new String[]{"I'd like you to have this.", "I found this, and I thought of you."};
         return labels[rng.nextInt(labels.length)];
      } else if (bestPrecious != null) {
         this.pendingGiftItem.put(player.getUUID(), bestPrecious);
         String[] labels = new String[]{"I'd like you to have this.", "I found this, and I thought of you."};
         return labels[rng.nextInt(labels.length)];
      } else {
         return null;
      }
   }

   private void handleGiftItem(ServerPlayer player, Villager villager, ServerLevel world) {
      Item giftItem = this.pendingGiftItem.remove(player.getUUID());
      if (giftItem != null) {
         String villagerName = VillageQuests.getNameManager().getName(villager);
         ThreadLocalRandom rng = ThreadLocalRandom.current();
         UUID villagerUuid = villager.getUUID();
         removeOneFromInventory(player, giftItem);
         giftDays.gave(player.getUUID(), villagerUuid, world.getOverworldClockTime());
         this.markMetDirty();
         String profId = professionName((VillagerProfession)villager.getVillagerData().profession().value());
         Item affinityItem = getVillagerAffinity(villagerUuid, profId);
         boolean isAffinityMatch = giftItem == affinityItem;
         boolean hasReceivedBefore = VillagerMemory.hasMemory(villagerUuid, VillagerMemory.MemoryType.GIFT_RECEIVED);
         String response;
         if (isAffinityMatch) {
            String[] reactions = new String[]{
               "You remembered! I love these!",
               "This is my favorite! How did you know?",
               "Oh! Where did you find it? Thank you, thank you!",
               "Nobody's ever given me one of these before! Thank you!"
            };
            response = reactions[rng.nextInt(reactions.length)];
         } else if (hasReceivedBefore) {
            String[] reactions = new String[]{
               "You've brought me another one! You're so kind.",
               "Another one? You're spoiling me!",
               "You know me so well! Thank you."
            };
            response = reactions[rng.nextInt(reactions.length)];
         } else {
            String[] reactions = new String[]{
               "Oh! Thank you. I wasn't expecting that.",
               "Is this for me? Thank you!",
               "What a nice surprise! Thank you.",
               "You didn't have to do that! Thank you."
            };
            response = reactions[rng.nextInt(reactions.length)];
         }

         this.sendBeats(player, villager, List.of(response));
         VillagerMemory.recordMemory(villagerUuid, VillagerMemory.MemoryType.GIFT_RECEIVED);
         Village village = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
         if (village != null) {
            int repChange = isAffinityMatch ? 3 : 1;
            VillageQuests.getReputationManager().modifyReputation(player, village, repChange);
         }
      }
   }

   private static void removeOneFromInventory(ServerPlayer player, Item item) {
      Inventory inventory = player.getInventory();

      for (int i = 0; i < inventory.getContainerSize(); i++) {
         ItemStack stack = inventory.getItem(i);
         if (!stack.isEmpty() && stack.getItem() == item) {
            stack.shrink(1);
            break;
         }
      }
   }

   private static Item getVillagerAffinity(UUID villagerUuid, String professionId) {
      int hash = villagerUuid.hashCode();

      Item[] pool = switch (professionId) {
         case "farmer" -> new Item[]{Items.SUNFLOWER, Items.SWEET_BERRIES, Items.PUMPKIN_PIE, Items.MELON_SLICE, Items.APPLE};
         case "librarian" -> new Item[]{Items.BOOK, Items.CLOCK, Items.SPYGLASS, Items.AMETHYST_SHARD, Items.CANDLE};
         case "cleric" -> new Item[]{Items.GLOW_BERRIES, Items.GOLDEN_APPLE, Items.AMETHYST_SHARD, Items.CANDLE, Items.LAPIS_LAZULI};
         case "weaponsmith", "armorer", "toolsmith" -> new Item[]{Items.GOLD_INGOT, Items.DIAMOND, Items.COOKED_BEEF, Items.LAPIS_LAZULI, Items.COMPASS};
         case "butcher" -> new Item[]{Items.HONEY_BOTTLE, Items.SWEET_BERRIES, Items.COOKIE, Items.GOLDEN_APPLE, Items.CAKE};
         case "fisherman" -> new Item[]{Items.COOKED_SALMON, Items.COMPASS, Items.CLOCK, Items.LILY_OF_THE_VALLEY};
         case "shepherd" -> new Item[]{Items.POPPY, Items.BLUE_ORCHID, Items.SUNFLOWER, Items.COOKIE, Items.HONEY_BOTTLE};
         case "leatherworker" -> new Item[]{Items.COOKED_BEEF, Items.HONEY_BOTTLE, Items.SWEET_BERRIES, Items.ALLIUM, Items.CORNFLOWER};
         case "fletcher" -> new Item[]{Items.COOKED_CHICKEN, Items.SWEET_BERRIES, Items.CORNFLOWER, Items.BOOK, Items.COMPASS};
         case "cartographer" -> new Item[]{Items.COMPASS, Items.CLOCK, Items.SPYGLASS, Items.BOOK, Items.AMETHYST_SHARD};
         case "mason" -> new Item[]{Items.LAPIS_LAZULI, Items.AMETHYST_SHARD, Items.DIAMOND, Items.COOKED_PORKCHOP, Items.HONEY_BOTTLE};
         case "nitwit" -> new Item[]{Items.COOKIE, Items.SUNFLOWER, Items.SWEET_BERRIES, Items.CAKE, Items.DANDELION};
         default -> new Item[]{Items.BREAD, Items.POPPY, Items.COOKIE, Items.HONEY_BOTTLE, Items.SUNFLOWER};
      };
      return pool[Math.abs(hash) % pool.length];
   }

   private static boolean isGiftFlower(Item item) {
      return item == Items.POPPY
         || item == Items.DANDELION
         || item == Items.CORNFLOWER
         || item == Items.BLUE_ORCHID
         || item == Items.ALLIUM
         || item == Items.AZURE_BLUET
         || item == Items.RED_TULIP
         || item == Items.ORANGE_TULIP
         || item == Items.WHITE_TULIP
         || item == Items.PINK_TULIP
         || item == Items.OXEYE_DAISY
         || item == Items.LILY_OF_THE_VALLEY
         || item == Items.SUNFLOWER
         || item == Items.LILAC
         || item == Items.ROSE_BUSH
         || item == Items.PEONY
         || item == Items.TORCHFLOWER;
   }

   private static boolean isGiftFood(Item item) {
      return item == Items.COOKED_BEEF
         || item == Items.COOKED_PORKCHOP
         || item == Items.COOKED_CHICKEN
         || item == Items.COOKED_MUTTON
         || item == Items.COOKED_SALMON
         || item == Items.COOKED_COD
         || item == Items.BREAD
         || item == Items.COOKIE
         || item == Items.CAKE
         || item == Items.PUMPKIN_PIE
         || item == Items.GOLDEN_APPLE;
   }

   private static boolean isGiftSweet(Item item) {
      return item == Items.HONEY_BOTTLE || item == Items.MELON_SLICE || item == Items.SWEET_BERRIES || item == Items.GLOW_BERRIES || item == Items.CHORUS_FRUIT;
   }

   private static boolean isGiftCrafted(Item item) {
      return item == Items.BOOK
         || item == Items.CLOCK
         || item == Items.COMPASS
         || item == Items.SPYGLASS
         || item == Items.PAINTING
         || item == Items.FLOWER_POT
         || item == Items.CANDLE;
   }

   private static boolean isGiftPrecious(Item item) {
      return item == Items.DIAMOND || item == Items.EMERALD || item == Items.GOLD_INGOT || item == Items.LAPIS_LAZULI || item == Items.AMETHYST_SHARD;
   }

   private static String getGiftItemName(Item item) {
      if (item == Items.POPPY) {
         return "a poppy";
      } else if (item == Items.DANDELION) {
         return "a dandelion";
      } else if (item == Items.CORNFLOWER) {
         return "a cornflower";
      } else if (item == Items.BLUE_ORCHID) {
         return "a blue orchid";
      } else if (item == Items.ALLIUM) {
         return "an allium";
      } else if (item == Items.AZURE_BLUET) {
         return "an azure bluet";
      } else if (item == Items.RED_TULIP) {
         return "a red tulip";
      } else if (item == Items.ORANGE_TULIP) {
         return "an orange tulip";
      } else if (item == Items.WHITE_TULIP) {
         return "a white tulip";
      } else if (item == Items.PINK_TULIP) {
         return "a pink tulip";
      } else if (item == Items.OXEYE_DAISY) {
         return "an oxeye daisy";
      } else if (item == Items.LILY_OF_THE_VALLEY) {
         return "lily of the valley";
      } else if (item == Items.SUNFLOWER) {
         return "a sunflower";
      } else if (item == Items.LILAC) {
         return "a lilac";
      } else if (item == Items.ROSE_BUSH) {
         return "a rose";
      } else if (item == Items.PEONY) {
         return "a peony";
      } else if (item == Items.TORCHFLOWER) {
         return "a torchflower";
      } else if (item == Items.COOKED_BEEF) {
         return "steak";
      } else if (item == Items.COOKED_PORKCHOP) {
         return "cooked porkchop";
      } else if (item == Items.COOKED_CHICKEN) {
         return "cooked chicken";
      } else if (item == Items.COOKED_MUTTON) {
         return "cooked mutton";
      } else if (item == Items.COOKED_SALMON) {
         return "cooked salmon";
      } else if (item == Items.COOKED_COD) {
         return "cooked cod";
      } else if (item == Items.BREAD) {
         return "bread";
      } else if (item == Items.COOKIE) {
         return "a cookie";
      } else if (item == Items.CAKE) {
         return "cake";
      } else if (item == Items.PUMPKIN_PIE) {
         return "pumpkin pie";
      } else if (item == Items.GOLDEN_APPLE) {
         return "a golden apple";
      } else if (item == Items.APPLE) {
         return "an apple";
      } else if (item == Items.HONEY_BOTTLE) {
         return "honey";
      } else if (item == Items.MELON_SLICE) {
         return "melon";
      } else if (item == Items.SWEET_BERRIES) {
         return "sweet berries";
      } else if (item == Items.GLOW_BERRIES) {
         return "glow berries";
      } else if (item == Items.CHORUS_FRUIT) {
         return "chorus fruit";
      } else if (item == Items.BOOK) {
         return "a book";
      } else if (item == Items.CLOCK) {
         return "a clock";
      } else if (item == Items.COMPASS) {
         return "a compass";
      } else if (item == Items.SPYGLASS) {
         return "a spyglass";
      } else if (item == Items.PAINTING) {
         return "a painting";
      } else if (item == Items.FLOWER_POT) {
         return "a flower pot";
      } else if (item == Items.CANDLE) {
         return "a candle";
      } else if (item == Items.DIAMOND) {
         return "a diamond";
      } else if (item == Items.EMERALD) {
         return "an emerald";
      } else if (item == Items.GOLD_INGOT) {
         return "gold";
      } else if (item == Items.LAPIS_LAZULI) {
         return "lapis lazuli";
      } else {
         return item == Items.AMETHYST_SHARD ? "an amethyst shard" : "something nice";
      }
   }

   private String getAmbientObservation(ServerLevel world, Village village, Villager villager) {
      BlockPos center = village.getCenter();
      ThreadLocalRandom rng = ThreadLocalRandom.current();
      UUID villageId = village.getId();
      Set<String> observations = VILLAGE_OBSERVATIONS.computeIfAbsent(villageId, k -> ConcurrentHashMap.newKeySet());
      int darkCount = 0;
      int pathSamples = 5;

      for (int i = 0; i < pathSamples; i++) {
         int dx = rng.nextInt(-24, 25);
         int dz = rng.nextInt(-24, 25);
         BlockPos samplePos = world.getHeightmapPos(Types.MOTION_BLOCKING_NO_LEAVES, center.offset(dx, 0, dz));
         int light = world.getMaxLocalRawBrightness(samplePos);
         if (light < 4) {
            darkCount++;
         }
      }

      if (darkCount >= 3) {
         observations.add(OBS_DARK_PATHS);
         return "I nearly tripped on the path last night! It's so dark out there. It needs some torches.";
      } else {
         for (int attempt = 0; attempt < 10; attempt++) {
            int dx = rng.nextInt(-32, 33);
            int dz = rng.nextInt(-32, 33);
            BlockPos checkPos = world.getHeightmapPos(Types.MOTION_BLOCKING_NO_LEAVES, center.offset(dx, 0, dz));
            BlockState state = world.getBlockState(checkPos);
            if (state.is(BlockTags.FENCES)) {
               for (Direction dir : Plane.HORIZONTAL) {
                  BlockPos adjacent = checkPos.relative(dir);
                  BlockPos beyond = adjacent.relative(dir);
                  if (world.getBlockState(adjacent).isAir() && world.getBlockState(beyond).is(BlockTags.FENCES)) {
                     observations.add(OBS_BROKEN_FENCES);
                     String direction = getCardinalDirection(center, checkPos);
                     return "There's a gap in the fence by the " + direction + " field, and the animals keep getting out.";
                  }
               }
            }
         }

         for (int attemptx = 0; attemptx < 8; attemptx++) {
            int dx = rng.nextInt(-24, 25);
            int dy = rng.nextInt(-4, 8);
            int dz = rng.nextInt(-24, 25);
            BlockPos checkPos = center.offset(dx, dy, dz);
            BlockState state = world.getBlockState(checkPos);
            if (state.is(BlockTags.BEDS)) {
               int light = world.getMaxLocalRawBrightness(checkPos.above());
               if (light < 5) {
                  observations.add(OBS_UNLIT_HOUSES);
                  return "One of the houses hasn't got any light inside. It could do with a torch.";
               }
            }
         }

         for (int attemptxx = 0; attemptxx < 8; attemptxx++) {
            int dx = rng.nextInt(-20, 21);
            int dz = rng.nextInt(-20, 21);
            BlockPos checkPos = world.getHeightmapPos(Types.MOTION_BLOCKING_NO_LEAVES, center.offset(dx, 0, dz)).below();
            BlockState state = world.getBlockState(checkPos);
            if (state.getBlock() instanceof FarmlandBlock) {
               BlockState above = world.getBlockState(checkPos.above());
               if (above.isAir()) {
                  observations.add(OBS_EMPTY_FIELDS);
                  String direction = getCardinalDirection(center, checkPos);
                  return "Nothing's growing in the " + direction + " field. Somebody should plant some seeds.";
               }
            }
         }

         return null;
      }
   }

   private String getObservationFixAcknowledgment(ServerLevel world, Village village) {
      UUID villageId = village.getId();
      Set<String> observations = VILLAGE_OBSERVATIONS.get(villageId);
      if (observations != null && !observations.isEmpty()) {
         BlockPos center = village.getCenter();
         ThreadLocalRandom rng = ThreadLocalRandom.current();
         if (observations.contains(OBS_DARK_PATHS)) {
            int darkCount = 0;

            for (int i = 0; i < 5; i++) {
               int dx = rng.nextInt(-24, 25);
               int dz = rng.nextInt(-24, 25);
               BlockPos samplePos = world.getHeightmapPos(Types.MOTION_BLOCKING_NO_LEAVES, center.offset(dx, 0, dz));
               int light = world.getMaxLocalRawBrightness(samplePos);
               if (light < 4) {
                  darkCount++;
               }
            }

            if (darkCount < 2) {
               observations.remove(OBS_DARK_PATHS);
               String[] lines = new String[]{"The path's all lit up now! It's so much better.", "Somebody put torches along the path. Was that you?"};
               return lines[rng.nextInt(lines.length)];
            }
         }

         if (observations.contains(OBS_BROKEN_FENCES)) {
            boolean stillBroken = false;

            for (int attempt = 0; attempt < 10; attempt++) {
               int dx = rng.nextInt(-32, 33);
               int dz = rng.nextInt(-32, 33);
               BlockPos checkPos = world.getHeightmapPos(Types.MOTION_BLOCKING_NO_LEAVES, center.offset(dx, 0, dz));
               BlockState state = world.getBlockState(checkPos);
               if (state.is(BlockTags.FENCES)) {
                  for (Direction dir : Plane.HORIZONTAL) {
                     BlockPos adjacent = checkPos.relative(dir);
                     BlockPos beyond = adjacent.relative(dir);
                     if (world.getBlockState(adjacent).isAir() && world.getBlockState(beyond).is(BlockTags.FENCES)) {
                        stillBroken = true;
                        break;
                     }
                  }
               }

               if (stillBroken) {
                  break;
               }
            }

            if (!stillBroken) {
               observations.remove(OBS_BROKEN_FENCES);
               String[] lines = new String[]{"Somebody mended the fence! Was that you?", "The fence is mended! Good."};
               return lines[rng.nextInt(lines.length)];
            }
         }

         if (observations.contains(OBS_EMPTY_FIELDS)) {
            boolean stillEmpty = false;

            for (int attempt = 0; attempt < 8; attempt++) {
               int dxx = rng.nextInt(-20, 21);
               int dzx = rng.nextInt(-20, 21);
               BlockPos checkPosx = world.getHeightmapPos(Types.MOTION_BLOCKING_NO_LEAVES, center.offset(dxx, 0, dzx)).below();
               BlockState statex = world.getBlockState(checkPosx);
               if (statex.getBlock() instanceof FarmlandBlock) {
                  BlockState above = world.getBlockState(checkPosx.above());
                  if (above.isAir()) {
                     stillEmpty = true;
                     break;
                  }
               }
            }

            if (!stillEmpty) {
               observations.remove(OBS_EMPTY_FIELDS);
               String[] lines = new String[]{"There are crops growing in the field again!", "Somebody planted seeds in the empty field. Was that you?"};
               return lines[rng.nextInt(lines.length)];
            }
         }

         if (observations.contains(OBS_UNLIT_HOUSES)) {
            boolean stillUnlit = false;

            for (int attemptx = 0; attemptx < 8; attemptx++) {
               int dxx = rng.nextInt(-24, 25);
               int dy = rng.nextInt(-4, 8);
               int dzx = rng.nextInt(-24, 25);
               BlockPos checkPosx = center.offset(dxx, dy, dzx);
               BlockState statex = world.getBlockState(checkPosx);
               if (statex.is(BlockTags.BEDS)) {
                  int light = world.getMaxLocalRawBrightness(checkPosx.above());
                  if (light < 5) {
                     stillUnlit = true;
                     break;
                  }
               }
            }

            if (!stillUnlit) {
               observations.remove(OBS_UNLIT_HOUSES);
               return "All the houses have got light inside now! Did you do that?";
            }
         }

         return null;
      } else {
         return null;
      }
   }

   private static String getCardinalDirection(BlockPos center, BlockPos target) {
      int dx = target.getX() - center.getX();
      int dz = target.getZ() - center.getZ();
      if (Math.abs(dx) > Math.abs(dz)) {
         return dx > 0 ? "east" : "west";
      } else {
         return dz > 0 ? "south" : "north";
      }
   }

   private String tryConfideSecret(Villager villager, ServerPlayer player, ServerLevel world, Village village) {
      List<Villager> nearbyVillagers = world.getEntities(EntityTypeTest.forClass(Villager.class), new AABB(villager.blockPosition()).inflate(48.0), v -> !v.getUUID().equals(villager.getUUID()) && !v.isBaby()
      );
      if (nearbyVillagers.isEmpty()) {
         return null;
      } else {
         ThreadLocalRandom rng = ThreadLocalRandom.current();
         Villager subject = nearbyVillagers.get(rng.nextInt(nearbyVillagers.size()));
         String subjectName = VillageQuests.getNameManager().getName(subject);
         String confiderName = VillageQuests.getNameManager().getName(villager);
         String[] secretTypes = new String[]{"stealing_food", "cant_read", "crying_at_night"};
         String secretType = secretTypes[rng.nextInt(secretTypes.length)];

         String confiding = switch (secretType) {
            case "stealing_food" -> "*whispers* Can I tell you something? "
               + subjectName
               + " has been taking food from the chests at night. I saw them! Please don't tell anybody. I think they're just hungry.";
            case "cant_read" -> "*whispers* I found something out. "
               + subjectName
               + " can't read! They only look at the pictures. Please don't tell anybody.";
            case "crying_at_night" -> "*quietly* "
               + subjectName
               + " has been crying at night. I can hear it from my house. Please don't tell anybody I told you.";
            default -> null;
         };
         if (confiding == null) {
            return null;
         } else {
            long currentTick = world.getGameTime();
            PLAYER_SECRETS.put(
               player.getUUID(),
               new DialogueManager.SecretData(villager.getUUID(), subject.getUUID(), confiderName, subjectName, secretType, currentTick)
            );
            return confiding;
         }
      }
   }

   private String getSecretProbe(Villager villager, ServerPlayer player, ServerLevel world) {
      DialogueManager.SecretData secret = PLAYER_SECRETS.get(player.getUUID());
      if (secret == null) {
         return null;
      } else {
         long currentTick = world.getGameTime();
         if (currentTick - secret.confideTimeTick() > 168000L) {
            PLAYER_SECRETS.remove(player.getUUID());
            return null;
         } else if (!villager.getUUID().equals(secret.confiderUuid()) && !villager.getUUID().equals(secret.subjectUuid())) {
            ThreadLocalRandom rng = ThreadLocalRandom.current();
            if (rng.nextDouble() >= 0.15) {
               return null;
            } else {
               String subjectName = secret.subjectName();
               String[] probes = new String[]{
                  "Have you noticed anything strange about " + subjectName + " lately?",
                  subjectName + " has been acting strangely. Do you know why?",
                  "I think " + subjectName + " is hiding something. Do you know what it is?"
               };
               return probes[rng.nextInt(probes.length)];
            }
         } else {
            return null;
         }
      }
   }

   private void handleSecretSilence(ServerPlayer player, Villager villager, ServerLevel world) {
      DialogueManager.SecretData secret = PLAYER_SECRETS.remove(player.getUUID());
      if (secret != null) {
         VillagerMemory.recordMemory(secret.confiderUuid(), VillagerMemory.MemoryType.SECRET_KEPT);
         Village village = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
         if (village != null) {
            VillageQuests.getReputationManager().modifyReputation(player, village, 3);
         }

         // The villager lets it go; the player's silence was the move.
         this.sendBeats(player, villager, List.of("All right. Forget I asked."));
      }
   }

   private void handleSecretReveal(ServerPlayer player, Villager villager, ServerLevel world) {
      DialogueManager.SecretData secret = PLAYER_SECRETS.remove(player.getUUID());
      if (secret != null) {
         VillagerMemory.recordMemory(secret.confiderUuid(), VillagerMemory.MemoryType.SECRET_REVEALED);
         VillagerMemory.recordMemory(secret.confiderUuid(), VillagerMemory.MemoryType.TRUST_BETRAYED);
         Village village = VillageQuests.getVillageManager().findNearestVillage(world, villager.blockPosition());
         if (village != null) {
            VillageQuests.getReputationManager().modifyReputation(player, village, -10);
         }

         this.sendBeats(player, villager, List.of(secret.subjectName() + "? Really? I'll remember that."));
         VillagerMemory.recordMemory(secret.subjectUuid(), VillagerMemory.MemoryType.TRUST_BETRAYED);
      }
   }

   public static void cleanupExpiredSecrets(ServerLevel world) {
      long currentTick = world.getGameTime();
      PLAYER_SECRETS.entrySet().removeIf(entry -> currentTick - entry.getValue().confideTimeTick() > 168000L);
   }

   public static String getSecretSubjectInVillage(ServerLevel world, Village village) {
      if (village == null) {
         return null;
      } else {
         BlockPos center = village.getCenter();

         for (DialogueManager.SecretData secret : PLAYER_SECRETS.values()) {
            Entity subjectEntity = world.getEntity(secret.subjectUuid());
            if (subjectEntity != null && subjectEntity.blockPosition().closerThan(center, 80.0)) {
               return secret.subjectName();
            }
         }

         return null;
      }
   }

   public static Set<String> getVillageObservations(UUID villageId) {
      return villageId == null ? null : VILLAGE_OBSERVATIONS.get(villageId);
   }

   public static void clearStaticState() {
      PLAYER_SECRETS.clear();
      VILLAGE_OBSERVATIONS.clear();
      giftDays.clear();
   }

   public void initFromWorld(ServerLevel world) {
      this.trackedWorld = world;
      DialogueManager.MetVillagersState.owner = this;
      SavedDataStorage manager = world.getDataStorage();
      manager.computeIfAbsent(MET_STATE_TYPE);
   }

   public void onServerStopped() {
      this.trackedWorld = null;
      DialogueManager.MetVillagersState.owner = null;
      this.metVillagers.clear();
      this.secondVisitUsed.clear();
      this.pendingGiftItem.clear();
      this.pendingCareItem.clear();
      this.pendingSecretProbe.clear();
      this.pendingSecretConfide.clear();
      clearStaticState();
   }

   private void markMetDirty() {
      if (this.trackedWorld != null) {
         SavedDataStorage manager = this.trackedWorld.getDataStorage();
         DialogueManager.MetVillagersState state = (DialogueManager.MetVillagersState)manager.computeIfAbsent(MET_STATE_TYPE);
         state.setDirty();
      }
   }

   void saveMetToNbt(CompoundTag nbt) {
      ListTag playerList = new ListTag();

      for (Entry<UUID, Set<UUID>> entry : this.metVillagers.entrySet()) {
         CompoundTag playerNbt = new CompoundTag();
         playerNbt.putString("player", entry.getKey().toString());
         ListTag villagerList = new ListTag();

         for (UUID villagerId : entry.getValue()) {
            CompoundTag vNbt = new CompoundTag();
            vNbt.putString("id", villagerId.toString());
            villagerList.add(vNbt);
         }

         playerNbt.put("villagers", villagerList);
         playerList.add(playerNbt);
      }

      nbt.put("metVillagers", playerList);
      nbt.put("giftDays", giftDays.save());
   }

   void loadMetFromNbt(CompoundTag nbt) {
      giftDays.load(nbt.getListOrEmpty("giftDays"));
      this.metVillagers.clear();
      if (nbt.contains("metVillagers")) {
         ListTag playerList = nbt.getList("metVillagers").orElse(new ListTag());

         for (int i = 0; i < playerList.size(); i++) {
            CompoundTag playerNbt = playerList.getCompound(i).orElse(new CompoundTag());
            if (playerNbt.contains("player")) {
               UUID playerId;
               try {
                  playerId = UUID.fromString(playerNbt.getString("player").orElse(""));
               } catch (IllegalArgumentException var12) {
                  LOGGER.warn("Skipping met-villagers entry with malformed player UUID");
                  continue;
               }

               Set<UUID> villagers = ConcurrentHashMap.newKeySet();
               ListTag villagerList = playerNbt.getList("villagers").orElse(new ListTag());

               for (int j = 0; j < villagerList.size(); j++) {
                  CompoundTag vNbt = villagerList.getCompound(j).orElse(new CompoundTag());

                  try {
                     villagers.add(UUID.fromString(vNbt.getString("id").orElse("")));
                  } catch (IllegalArgumentException var11) {
                     LOGGER.warn("Skipping met-villagers entry with malformed villager UUID");
                  }
               }

               if (!villagers.isEmpty()) {
                  this.metVillagers.put(playerId, villagers);
               }
            }
         }
      }
   }

   private String getSelfSufficientDecline(String villagerName, int reputation, UUID villagerUuid) {
      ThreadLocalRandom rng = ThreadLocalRandom.current();
      int respectCount = VillagerMemory.getIndependenceRespectedCount(villagerUuid);
      if (reputation >= 75 && respectCount >= 5 && rng.nextFloat() < 0.2F) {
         String[] highRepLines = new String[]{
            "I like talking to you. You always listen.",
            "You've helped me so much, and you never ask for anything back.",
            "I know you'd help me if I needed it. Thank you."
         };
         return highRepLines[rng.nextInt(highRepLines.length)];
      } else if (reputation >= 25) {
         String[] mediumLines = new String[]{
            "Thank you for asking! But I can manage this one.",
            "Not today, thank you. I want to do it by myself.",
            "No, thank you. I'm all right, really!"
         };
         return mediumLines[rng.nextInt(mediumLines.length)];
      } else {
         String[] lowLines = new String[]{
            "I don't need any help, thank you.", "I like to do things my own way.", "No. I can look after myself."
         };
         return lowLines[rng.nextInt(lowLines.length)];
      }
   }

   private record FilteredResponses(List<String> texts, List<Integer> originalIndices, List<String> customOptionIds, List<String> actionIds) {

      /**
       * Reorder so the options that do something come before the ones that only
       * say something.
       *
       * <p>Only three or four buttons are visible at once and the rest scroll.
       * Authored replies were added first, so the visible ones were routinely all
       * conversation while trading, asking for work, or handing in a finished
       * quest sat below the fold, invisible unless you thought to scroll. That
       * reads as a villager with nothing to offer.
       *
       * <p>Within a rank the original order is kept, so the writing's own
       * sequencing survives. Leaving is always last, where a way out belongs.
       */
      FilteredResponses ordered() {
         List<Integer> order = new java.util.ArrayList<>();
         for (int i = 0; i < texts.size(); i++) order.add(i);
         order.sort(java.util.Comparator.comparingInt(i -> rank(actionIds.get(i))));

         List<String> t = new java.util.ArrayList<>();
         List<Integer> o = new java.util.ArrayList<>();
         List<String> c = new java.util.ArrayList<>();
         List<String> a = new java.util.ArrayList<>();
         for (int i : order) {
            t.add(texts.get(i));
            o.add(originalIndices.get(i));
            c.add(i < customOptionIds.size() ? customOptionIds.get(i) : null);
            a.add(actionIds.get(i));
         }
         return new FilteredResponses(t, o, c, a);
      }

      List<String> conversationLabels() {
         List<String> labels = new java.util.ArrayList<>();
         for (int i = 0; i < texts.size(); i++) {
            String actionId = actionIds.get(i);
            if ("dialogue_response".equals(actionId) || "dialogue_response_answer".equals(actionId)) labels.add(texts.get(i));
         }
         return labels;
      }

      private static int rank(String actionId) {
         if (actionId == null) return 50;
         return switch (actionId) {
            // Finishing something you already committed to outranks starting anything
            case "submit_quest_items", "hand_to_recipient", "deliver_dialogue_item", "deliver_misnomer_item",
                 "teach_safely", "dialogue_response_quest" -> 0;
            // Answering what the villager just raised comes before asking them for
            // anything; it stays uncoloured because it is still conversation.
            case "dialogue_response_answer" -> 5;
            case "open_trade", "dialogue_response_trade" -> 10;
            case "work_inquiry", "dialogue_response_work" -> 20;
            case "mystery_inquiry", "mystery_accuse", "mystery_protect_secret",
                 "secret_reveal", "secret_silence", "gift_item", "caretaking_gift" -> 30;
            case "cancel" -> 90;
            // A mod bothered to add this option for this villager in this moment,
            // so it is situational by construction and never small talk.
            default -> actionId.startsWith("custom:") ? 30 : 50;
         };
      }
   }

   private record GreetingResult(Dialogue greeting, boolean hasQuests) {
   }

   private static class MetVillagersState extends SavedData {
      private static DialogueManager owner;
      public static final Codec<DialogueManager.MetVillagersState> CODEC = Codec.PASSTHROUGH.xmap(dynamic -> {
         CompoundTag nbt = (CompoundTag)dynamic.convert(NbtOps.INSTANCE).getValue();
         if (owner != null) {
            owner.loadMetFromNbt(nbt);
         }

         return new DialogueManager.MetVillagersState();
      }, state -> {
         CompoundTag nbt = new CompoundTag();
         if (owner != null) {
            owner.saveMetToNbt(nbt);
         }

         return new Dynamic(NbtOps.INSTANCE, nbt);
      });

      public MetVillagersState() {
      }

      public CompoundTag writeNbt(CompoundTag nbt, Provider lookup) {
         if (owner != null) {
            owner.saveMetToNbt(nbt);
         }

         return nbt;
      }
   }

   public record SecretData(UUID confiderUuid, UUID subjectUuid, String confiderName, String subjectName, String secretType, long confideTimeTick) {
   }
}
