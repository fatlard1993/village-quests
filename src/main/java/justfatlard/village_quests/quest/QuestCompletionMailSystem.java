package justfatlard.village_quests.quest;

import net.minecraft.resources.Identifier;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import justfatlard.village_quests.integration.MailSystemIntegration;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public class QuestCompletionMailSystem {
   private static final Logger LOGGER = LoggerFactory.getLogger(QuestCompletionMailSystem.class);
   private static final Map<UUID, List<QuestCompletionMailSystem.PendingLetter>> PENDING_LETTERS = new ConcurrentHashMap<>();
   private static final String STORAGE_KEY = "village_quests_pending_letters";
   private static final SavedDataType<QuestCompletionMailSystem.PendingLetterState> PENDING_LETTER_STATE_TYPE = new SavedDataType<>(
      Identifier.parse(STORAGE_KEY),
      QuestCompletionMailSystem.PendingLetterState::new,
      QuestCompletionMailSystem.PendingLetterState.CODEC,
      DataFixTypes.LEVEL
   );

   public static void scheduleCreationAftermathLetter(ServerPlayer player, String villagerName, UUID villagerUuid, String letterContent) {
      long delay = (20 + ThreadLocalRandom.current().nextInt(40)) * 60 * 1000L;
      long sendTime = System.currentTimeMillis() + delay;
      QuestCompletionMailSystem.PendingLetter letter = new QuestCompletionMailSystem.PendingLetter(
         sendTime, player.getUUID(), villagerName, villagerUuid, VillagerQuest.QuestType.CREATION, false
      );
      letter.overrideContent = letterContent;
      PENDING_LETTERS.computeIfAbsent(player.getUUID(), k -> new ArrayList<>()).add(letter);
   }

   public static void scheduleThankYouLetter(ServerPlayer player, VillagerQuest quest, boolean hasPlot) {
      float chance = hasPlot ? 0.2F : 0.1F;
      if (!(ThreadLocalRandom.current().nextFloat() > chance)) {
         long delay = (24 + ThreadLocalRandom.current().nextInt(48)) * 60 * 1000;
         long sendTime = System.currentTimeMillis() + delay;
         QuestCompletionMailSystem.PendingLetter letter = new QuestCompletionMailSystem.PendingLetter(
            sendTime, player.getUUID(), quest.getRequesterName(), quest.villagerUuid, quest.getType(), hasPlot
         );
         PENDING_LETTERS.computeIfAbsent(player.getUUID(), k -> new ArrayList<>()).add(letter);
      }
   }

   public static void processScheduledLetters(MinecraftServer server) {
      long currentTime = System.currentTimeMillis();
      List<QuestCompletionMailSystem.PendingLetter> toSend = new ArrayList<>();
      PENDING_LETTERS.values().forEach(letters -> letters.removeIf(letter -> {
         if (currentTime > letter.sendTime) {
            toSend.add(letter);
            return true;
         } else {
            return false;
         }
      }));
      toSend.forEach(letter -> sendThankYouLetter(server, letter));
      PENDING_LETTERS.entrySet().removeIf(entry -> entry.getValue().isEmpty());
   }

   private static void sendThankYouLetter(MinecraftServer server, QuestCompletionMailSystem.PendingLetter letter) {
      String content = letter.overrideContent != null ? letter.overrideContent : generateThankYouContent(letter.questType, letter.villagerName);
      ItemStack gift = letter.overrideContent != null ? null : (shouldIncludeGift(letter.hasPlot) ? generateGift(letter.questType) : null);
      MailSystemIntegration.sendQuestThankYouLetter(server, letter.playerId, letter.villagerName, letter.villagerUuid, content, gift);
   }

   private static boolean shouldIncludeGift(boolean hasPlot) {
      double roll = ThreadLocalRandom.current().nextDouble();
      double threshold = hasPlot ? 0.05 : 0.02;
      return roll < threshold;
   }

   private static ItemStack generateGift(VillagerQuest.QuestType questType) {
      return switch (questType) {
         case FETCH, TIME_SENSITIVE -> new ItemStack(Items.EMERALD, 1 + ThreadLocalRandom.current().nextInt(2));
         case DIALOGUE, DEEP -> new ItemStack(Items.COOKIE, 3 + ThreadLocalRandom.current().nextInt(3));
         case MYSTERY -> new ItemStack(Items.CAKE);
         case CREATION, VILLAGE_DEVELOPMENT, PLOT_PURCHASE -> new ItemStack(Items.EMERALD, 2 + ThreadLocalRandom.current().nextInt(2));
         default -> new ItemStack(Items.BREAD, 2 + ThreadLocalRandom.current().nextInt(3));
      };
   }

   private static String generateThankYouContent(VillagerQuest.QuestType questType, String villagerName) {
      return switch (questType) {
         case FETCH, TIME_SENSITIVE -> generateFetchThankYou(villagerName);
         case DIALOGUE, DEEP -> generateDeliveryThankYou(villagerName);
         case MYSTERY -> generateRescueThankYou(villagerName);
         case CREATION, PLOT_PURCHASE -> generateBuildThankYou(villagerName);
         case VILLAGE_DEVELOPMENT -> generateVillageDevelopmentThankYou(villagerName);
         default -> "Thank you for your help the other day. I wanted to write and tell you.\n\n" + villagerName;
      };
   }

   private static String generateFetchThankYou(String villagerName) {
      String[] letters = new String[]{
         "Thank you for what you brought me. I've already used it!",
         "I didn't think anybody would bother to help me. Thank you!",
         "I had some left over, so I shared it with the neighbors. Thank you.",
         "That was just what I needed. You're very kind.",
         "My grandmother always wrote to people who helped her, so I'm writing to you. Thank you!"
      };
      return letters[ThreadLocalRandom.current().nextInt(letters.length)] + "\n\n" + villagerName;
   }

   private static String generateDeliveryThankYou(String villagerName) {
      String[] letters = new String[]{
         "Thank you for helping me the other day. I feel much better now.",
         "I'm glad I asked you. You're easy to talk to.",
         "I don't get many visitors. It was nice to see you. Come again!",
         "I wasn't sure who to ask, and I'm happy it was you. Thank you."
      };
      return letters[ThreadLocalRandom.current().nextInt(letters.length)] + "\n\n" + villagerName;
   }

   private static String generateRescueThankYou(String villagerName) {
      String[] letters = new String[]{
         "Thank you for finding out what happened. I've stopped worrying about it.",
         "I slept well last night, for the first time since it happened. Thank you.",
         "You asked all those people for me! I'd never have dared. Thank you.",
         "I've told everybody that you're the one to ask when something's wrong."
      };
      return letters[ThreadLocalRandom.current().nextInt(letters.length)] + "\n\n" + villagerName;
   }

   private static String generateBuildThankYou(String villagerName) {
      String[] letters = new String[]{
         "Thank you for the work you did here. The village looks better already.",
         "I walked past the work you did this evening. It looks lovely.",
         "The children keep asking when you're coming back to build something else!",
         "Everybody has been talking about the work you did. Thank you."
      };
      return letters[ThreadLocalRandom.current().nextInt(letters.length)] + "\n\n" + villagerName;
   }

   private static String generateVillageDevelopmentThankYou(String villagerName) {
      String[] letters = new String[]{
         "The new family moved in yesterday. They're noisy, and we love them.",
         "My daughter has new neighbors! They've borrowed sugar twice already.",
         "The new people have planted a garden. Thank you for making room for them.",
         "It's so much livelier here now. Thank you for the new beds."
      };
      return letters[ThreadLocalRandom.current().nextInt(letters.length)] + "\n\n" + villagerName;
   }

   public static void loadPendingLetters(MinecraftServer server) {
      ServerLevel world = server.overworld();
      QuestCompletionMailSystem.PendingLetterState state = (QuestCompletionMailSystem.PendingLetterState)world.getDataStorage()
         .computeIfAbsent(PENDING_LETTER_STATE_TYPE);

      for (Entry<UUID, List<QuestCompletionMailSystem.PendingLetter>> entry : state.letters.entrySet()) {
         PENDING_LETTERS.computeIfAbsent(entry.getKey(), k -> new ArrayList<>()).addAll(entry.getValue());
      }

      state.letters.clear();
      state.setDirty();
   }

   public static void savePendingLetters(MinecraftServer server) {
      ServerLevel world = server.overworld();
      QuestCompletionMailSystem.PendingLetterState state = (QuestCompletionMailSystem.PendingLetterState)world.getDataStorage()
         .computeIfAbsent(PENDING_LETTER_STATE_TYPE);
      state.letters.clear();

      for (Entry<UUID, List<QuestCompletionMailSystem.PendingLetter>> entry : PENDING_LETTERS.entrySet()) {
         if (!entry.getValue().isEmpty()) {
            state.letters.put(entry.getKey(), new ArrayList<>(entry.getValue()));
         }
      }

      state.setDirty();
   }

   public static void onServerStopping() {
      PENDING_LETTERS.clear();
   }

   private static class PendingLetter {
      final long sendTime;
      final UUID playerId;
      final String villagerName;
      final UUID villagerUuid;
      final VillagerQuest.QuestType questType;
      final boolean hasPlot;
      String overrideContent;

      PendingLetter(long sendTime, UUID playerId, String villagerName, UUID villagerUuid, VillagerQuest.QuestType questType, boolean hasPlot) {
         this.sendTime = sendTime;
         this.playerId = playerId;
         this.villagerName = villagerName;
         this.villagerUuid = villagerUuid;
         this.questType = questType;
         this.hasPlot = hasPlot;
      }
   }

   private static class PendingLetterState extends SavedData {
      final Map<UUID, List<QuestCompletionMailSystem.PendingLetter>> letters = new HashMap<>();
      public static final Codec<QuestCompletionMailSystem.PendingLetterState> CODEC = Codec.PASSTHROUGH.xmap(dynamic -> {
         CompoundTag nbt = (CompoundTag)dynamic.convert(NbtOps.INSTANCE).getValue();
         return fromNbt(nbt);
      }, state -> {
         CompoundTag nbt = new CompoundTag();
         state.writeNbt(nbt, null);
         return new Dynamic(NbtOps.INSTANCE, nbt);
      });

      public PendingLetterState() {
      }

      public CompoundTag writeNbt(CompoundTag nbt, Provider lookup) {
         ListTag list = new ListTag();

         for (Entry<UUID, List<QuestCompletionMailSystem.PendingLetter>> entry : this.letters.entrySet()) {
            for (QuestCompletionMailSystem.PendingLetter letter : entry.getValue()) {
               if (letter.villagerUuid == null) continue;
               CompoundTag letterNbt = new CompoundTag();
               letterNbt.putLong("sendTime", letter.sendTime);
               letterNbt.putString("playerId", letter.playerId.toString());
               letterNbt.putString("villagerName", letter.villagerName);
               letterNbt.putString("villagerUuid", letter.villagerUuid.toString());
               letterNbt.putString("questType", letter.questType.name());
               letterNbt.putBoolean("hasPlot", letter.hasPlot);
               if (letter.overrideContent != null) {
                  letterNbt.putString("overrideContent", letter.overrideContent);
               }

               list.add(letterNbt);
            }
         }

         nbt.put("pendingLetters", list);
         return nbt;
      }

      public static QuestCompletionMailSystem.PendingLetterState fromNbt(CompoundTag nbt) {
         QuestCompletionMailSystem.PendingLetterState state = new QuestCompletionMailSystem.PendingLetterState();
         ListTag list = nbt.getList("pendingLetters").orElse(new ListTag());

         for (int i = 0; i < list.size(); i++) {
            CompoundTag letterNbt = list.getCompound(i).orElse(new CompoundTag());
            String playerStr = letterNbt.getString("playerId").orElse("");
            String villagerName = letterNbt.getString("villagerName").orElse("");
            String villagerUuidStr = letterNbt.getString("villagerUuid").orElse("");
            String questTypeStr = letterNbt.getString("questType").orElse("");
            long sendTime = letterNbt.getLong("sendTime").orElse(0L);
            boolean hasPlot = letterNbt.getBoolean("hasPlot").orElse(false);
            if (!playerStr.isEmpty() && !villagerUuidStr.isEmpty() && !questTypeStr.isEmpty()) {
               try {
                  UUID playerId = UUID.fromString(playerStr);
                  UUID villagerUuid = UUID.fromString(villagerUuidStr);
                  VillagerQuest.QuestType questType = VillagerQuest.QuestType.valueOf(questTypeStr);
                  QuestCompletionMailSystem.PendingLetter letter = new QuestCompletionMailSystem.PendingLetter(
                     sendTime, playerId, villagerName, villagerUuid, questType, hasPlot
                  );
                  String overrideContent = (String)letterNbt.getString("overrideContent").orElse(null);
                  if (overrideContent != null && !overrideContent.isEmpty()) {
                     letter.overrideContent = overrideContent;
                  }

                  state.letters.computeIfAbsent(playerId, k -> new ArrayList<>()).add(letter);
               } catch (IllegalArgumentException var17) {
                  LOGGER.warn("[VQ] Skipping malformed quest completion mail entry: {}", letterNbt);
               }
            }
         }

         return state;
      }
   }
}
