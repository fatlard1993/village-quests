package justfatlard.village_quests.integration;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * When a villager may write to a player uninvited. The villager keeps when they last wrote and last talked to each player,
 * in game time, so a restart doesn't set them writing again.
 */
public final class LetterManners {
   private LetterManners() {}

   public static final long BETWEEN_LETTERS = 7 * 24000L;
   public static final long AFTER_A_TALK = 3 * 24000L;

   private record Memory(Map<UUID, Long> wrote, Map<UUID, Long> talked) {
      static final Codec<Map<UUID, Long>> TIMES = Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG);
      static final Codec<Memory> CODEC = RecordCodecBuilder.create(instance -> instance.group(
         TIMES.optionalFieldOf("wrote", Map.of()).forGetter(Memory::wrote),
         TIMES.optionalFieldOf("talked", Map.of()).forGetter(Memory::talked)
      ).apply(instance, Memory::new));
   }

   private static final Memory NOTHING = new Memory(Map.of(), Map.of());
   private static final AttachmentType<Memory> MEMORY = AttachmentRegistry.createPersistent(
      Identifier.fromNamespaceAndPath("village-quests", "letters"), Memory.CODEC);

   /** Registers the memory before any villager carrying one loads. */
   public static void init() {}

   public static void talked(Villager villager, UUID player) {
      Memory memory = villager.getAttachedOrElse(MEMORY, NOTHING);
      villager.setAttached(MEMORY, new Memory(memory.wrote(), with(memory.talked(), player, villager.level().getGameTime(), AFTER_A_TALK)));
   }

   public static void wrote(Villager villager, UUID player) {
      Memory memory = villager.getAttachedOrElse(MEMORY, NOTHING);
      villager.setAttached(MEMORY, new Memory(with(memory.wrote(), player, villager.level().getGameTime(), BETWEEN_LETTERS), memory.talked()));
   }

   public static boolean mayWrite(Villager villager, UUID player) {
      Memory memory = villager.getAttachedOrElse(MEMORY, NOTHING);
      long now = villager.level().getGameTime();
      return over(memory.wrote().get(player), now, BETWEEN_LETTERS) && over(memory.talked().get(player), now, AFTER_A_TALK);
   }

   /** One of these that is not already in their mailbox, whoever sent it, or null when all of them are. */
   public static String fresh(List<String> letters, Collection<String> inMailbox, RandomSource random) {
      List<String> left = letters.stream().filter(letter -> inMailbox.stream().noneMatch(had -> had.startsWith(letter))).toList();
      return left.isEmpty() ? null : left.get(random.nextInt(left.size()));
   }

   private static boolean over(Long since, long now, long wait) {
      return since == null || now - since >= wait;
   }

   private static Map<UUID, Long> with(Map<UUID, Long> times, UUID player, long now, long matters) {
      Map<UUID, Long> next = new HashMap<>(times);
      next.values().removeIf(at -> now - at >= matters);
      next.put(player, now);
      return Map.copyOf(next);
   }
}
