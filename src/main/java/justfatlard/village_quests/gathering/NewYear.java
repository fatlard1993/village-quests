package justfatlard.village_quests.gathering;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.time.Instant;
import java.time.InstantSource;
import java.time.Month;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.VillageQuestsConfig;
import justfatlard.village_quests.quest.VillagerMemory;
import justfatlard.village_quests.reputation.ReputationBand;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

/**
 * New Year's Eve in a village, on the real 31 December: the night out by the bell that a full moon
 * brings, with lanterns in hand, fireworks and something to drink.
 *
 * <p>That date holds some seventy of the game's nights. By day a village comes out at dusk for
 * whoever near it has not had their evening there yet, and leaves everybody else to an ordinary
 * night; from {@link #EVENING} on it comes out every dusk until midnight.
 */
public final class NewYear {
	/** The real hour the day's one evening a player becomes every evening. */
	static final int EVENING = 18;
	private static final double SEEN_FROM = 96.0;
	private static final int BETWEEN_VOLLEYS = 240;
	private static final int CIDER = 0xC8762B;

	private static InstantSource clock = InstantSource.system();
	/** Villages an op has asked to keep it at their next dusk, whatever the date. */
	private static final Set<UUID> asked = new HashSet<>();

	private NewYear() {}

	/** The real time everything here is told by; the system's unless a test says otherwise. */
	public static void useClock(InstantSource source) {
		clock = source;
		Midnight.startOver();
	}

	static Instant now() {
		return clock.instant();
	}

	static ZonedDateTime today() {
		return now().atZone(VillageQuestsConfig.getNewYearZone());
	}

	static boolean isEve() {
		ZonedDateTime today = today();
		return VillageQuestsConfig.isNewYear() && today.getMonth() == Month.DECEMBER && today.getDayOfMonth() == 31;
	}

	/** Whether this village is to come out tonight on this player's account. */
	static boolean isDue(ServerLevel level, Village village, ServerPlayer player) {
		if (asked.contains(village.getId())) return true;
		return isEve() && (today().getHour() >= EVENING || !Had.of(level).has(day(), village.getId(), player.getUUID()));
	}

	/** At this village's next dusk, or now if it is out of doors already and the night is young. */
	public static void askFor(Village village) {
		asked.add(village.getId());
	}

	static boolean takeAsked(Village village) {
		return asked.remove(village.getId());
	}

	private static long day() {
		return today().toLocalDate().toEpochDay();
	}

	static void had(ServerLevel level, Village village, Collection<UUID> players) {
		if (isEve() && !players.isEmpty()) Had.of(level).add(day(), village.getId(), players);
	}

	static List<ServerPlayer> near(ServerLevel level, BlockPos bell) {
		return level.players().stream()
			.filter(player -> player.blockPosition().closerThan(bell, SEEN_FROM) && !PandoricalApi.isHeld(player)).toList();
	}

	/** {@code into} is how long the village has been out, in ticks. */
	static void hold(ServerLevel level, BlockPos bell, Crowd crowd, int into) {
		handOutLanterns(level, bell, crowd);
		if (into % BETWEEN_VOLLEYS == 0) volley(level, bell, into == 0 ? 3 : 2);
	}

	static void volley(ServerLevel level, BlockPos bell, int rockets) {
		ThreadLocalRandom random = ThreadLocalRandom.current();
		List<ServerPlayer> watching = near(level, bell);
		for (int i = 0; i < rockets; i++) {
			double angle = random.nextDouble(Math.TAU);
			double out = random.nextDouble(8, 16);
			int x = bell.getX() + (int) Math.round(Math.cos(angle) * out);
			int z = bell.getZ() + (int) Math.round(Math.sin(angle) * out);
			if (!level.hasChunkAt(x, z)) continue;
			Fireworks.launch(level, new Vec3(x + 0.5, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z + 0.5),
				random.nextDouble(18, 28), watching, random);
		}
	}

	/** Shown to whoever is near and never held in earnest: a villager's own hands, and what is saved of them, are left alone. */
	private static void handOutLanterns(ServerLevel level, BlockPos bell, Crowd crowd) {
		show(near(level, bell), crowd.members(), new ItemStack(Items.LANTERN));
	}

	static void takeInLanterns(ServerLevel level, Crowd crowd) {
		show(level.players(), crowd.members(), ItemStack.EMPTY);
	}

	private static void show(List<ServerPlayer> players, List<Villager> villagers, ItemStack held) {
		for (Villager villager : villagers) {
			if (!villager.getMainHandItem().isEmpty()) continue;
			var packet = new ClientboundSetEquipmentPacket(villager.getId(), List.of(Pair.of(EquipmentSlot.MAINHAND, held)));
			for (ServerPlayer player : players) player.connection.send(packet);
		}
	}

	static ItemStack drink() {
		ItemStack cider = new ItemStack(Items.POTION);
		cider.set(DataComponents.POTION_CONTENTS, new PotionContents(Optional.empty(), Optional.of(CIDER),
			List.of(new MobEffectInstance(MobEffects.REGENERATION, 200)), Optional.empty()));
		cider.set(DataComponents.CUSTOM_NAME, Component.literal("Spiced Cider").withStyle(style -> style.withItalic(false)));
		return cider;
	}

	private static final String[] FOR_ONE_WHO_HELPED = {
		"hands you a cup. \"I asked you for help once, and you came. I'll drink to that.\"",
		"fills a cup to the brim, and it's yours. \"You've done right by me. Don't think I lost count.\"",
		"holds out a cup. \"There's things of mine that got done because of you. Here.\""
	};
	private static final String[] FOR_A_FRIEND = {
		"presses a warm cup on you. \"This place was better for having you about.\"",
		"hands you a cup and knocks theirs against it. \"To the old year. You were in the good parts.\""
	};
	private static final String[] FOR_ANYBODY = {
		"hands you a cup of something hot. \"Old year's nearly out. Drink up.\"",
		"gives you a cup without asking who you are. \"Nobody goes dry tonight.\""
	};

	/** What a villager does and says with the cup, by what this player has been to them and to the village. */
	static String offer(ServerPlayer player, Village village, Villager host) {
		String[] lines = FOR_ANYBODY;
		if (VillagerMemory.getQuestCompletionCount(player.getUUID(), host.getUUID()) > 0) lines = FOR_ONE_WHO_HELPED;
		else if (VillageQuests.getReputationManager().getReputationBand(player, village).compareTo(ReputationBand.TRUSTED) >= 0) lines = FOR_A_FRIEND;
		return lines[ThreadLocalRandom.current().nextInt(lines.length)];
	}

	static void onServerStopping() {
		asked.clear();
	}

	/** Who has had their evening in which village today. Only the latest date is kept. */
	private static final class Had extends SavedData {
		private static final Codec<Had> CODEC = RecordCodecBuilder.create(fields -> fields.group(
			Codec.LONG.fieldOf("day").forGetter(had -> had.day),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, UUIDUtil.STRING_CODEC.listOf()).fieldOf("villages").forGetter(Had::saved)
		).apply(fields, Had::new));
		private static final SavedDataType<Had> TYPE = new SavedDataType<>(
			Identifier.parse("village_quests_new_year"), () -> new Had(0L, Map.of()), CODEC, DataFixTypes.LEVEL);

		private long day;
		private final Map<UUID, Set<UUID>> villages = new HashMap<>();

		private Had(long day, Map<UUID, List<UUID>> saved) {
			this.day = day;
			saved.forEach((village, players) -> villages.put(village, new HashSet<>(players)));
		}

		static Had of(ServerLevel level) {
			return level.getDataStorage().computeIfAbsent(TYPE);
		}

		private Map<UUID, List<UUID>> saved() {
			Map<UUID, List<UUID>> out = new HashMap<>();
			villages.forEach((village, players) -> out.put(village, new ArrayList<>(players)));
			return out;
		}

		boolean has(long today, UUID village, UUID player) {
			return day == today && villages.getOrDefault(village, Set.of()).contains(player);
		}

		void add(long today, UUID village, Collection<UUID> players) {
			if (day != today) villages.clear();
			day = today;
			if (villages.computeIfAbsent(village, k -> new HashSet<>()).addAll(players)) setDirty();
		}
	}
}
