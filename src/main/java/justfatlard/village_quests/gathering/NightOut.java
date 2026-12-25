package justfatlard.village_quests.gathering;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.VillageQuestsConfig;
import justfatlard.village_quests.reputation.ReputationEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager.Occupancy;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.MoonPhase;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

/**
 * A night a village stays up, under a full moon or on {@link NewYear}'s Eve: the bell at dusk, everybody out by it,
 * and home to bed before midnight.
 *
 * <p>Nothing hostile appears round the bell while it lasts, nor for as long after as it takes to
 * walk home. What walks in from further off still can, and a raid comes as it would; at the first
 * sight of either the evening is over for that night, and everybody goes in.
 */
public final class NightOut {
	private static final long DAY = 24000L;
	public static final long DUSK = 12000L;
	/** Home from here, well before a siege is ever rolled for, at midnight. */
	public static final long HOME_TIME = 17000L;
	private static final long QUIET_ENDS = 18000L;
	private static final int QUIET_AROUND = 64;
	private static final int QUIET_BELOW = 16;
	private static final double PLAYER_NEAR = 96.0;
	private static final double AT_THE_BELL = 20.0;
	private static final int RINGS = 3;

	private static final Map<UUID, Evening> evenings = new ConcurrentHashMap<>();

	/** One village's night. It is kept once it is over, so that it does not begin again. */
	private static final class Evening {
		final BlockPos bell;
		final long night;
		final Crowd crowd;
		/** New Year's Eve, whatever the moon is doing. */
		final boolean newYear;
		/** An op's own asking, which the date and the setting have no say in. */
		final boolean asked;
		final Map<UUID, Integer> timeThere = new HashMap<>();
		final Set<UUID> came = new HashSet<>();
		int rung;
		int out;
		boolean over;
		boolean lightsSeenTo;

		Evening(ServerLevel level, BlockPos bell, long night, boolean newYear, boolean asked) {
			this.bell = bell;
			this.night = night;
			this.crowd = new Crowd(level, bell);
			this.newYear = newYear;
			this.asked = asked;
		}
	}

	private NightOut() {}

	/** Every {@link Crowd#EVERY} ticks. */
	public static void tick(MinecraftServer server) {
		ServerLevel level = server.overworld();
		long now = level.getOverworldClockTime();
		long night = Math.floorDiv(now, DAY);
		long hour = Math.floorMod(now, DAY);
		boolean dark = hour >= DUSK && hour < HOME_TIME;
		boolean moonlit = VillageQuestsConfig.isFullMoonNights() && isFull(level);

		if (dark) {
			// First, so that a full moon on New Year's Eve is one night out and not two.
			begin(level, night, true);
			if (moonlit) begin(level, night, false);
		}

		for (Iterator<Map.Entry<UUID, Evening>> each = evenings.entrySet().iterator(); each.hasNext(); ) {
			Map.Entry<UUID, Evening> entry = each.next();
			Evening evening = entry.getValue();
			Village village = VillageQuests.getVillageManager().getVillageById(entry.getKey());
			if (!evening.over) {
				// The date is not asked again: an evening begun on the 31st is seen out past midnight.
				boolean wanted = evening.newYear ? evening.asked || VillageQuestsConfig.isNewYear() : moonlit;
				if (dark && wanted && evening.night == night && village != null && !isBrokenUp(level, evening)) {
					hold(level, village, evening);
				} else {
					end(level, village, evening, evening.night == night && hour >= HOME_TIME);
				}
			}
			if (evening.night != night) each.remove();
		}
		PutOutLights.tick(level);
	}

	/** Asked of the sky and not worked out from the day, so a pack that changes the moon changes this with it. */
	public static boolean isFull(ServerLevel level) {
		return phase(level) == MoonPhase.FULL_MOON;
	}

	/** The overworld's moon, or null anywhere else: a world with no moon of its own answers that it is full. */
	public static @Nullable MoonPhase phase(ServerLevel level) {
		return level.dimension() == Level.OVERWORLD
			? level.environmentAttributes().getValue(EnvironmentAttributes.MOON_PHASE, BlockPos.ZERO)
			: null;
	}

	private static void begin(ServerLevel level, long night, boolean newYear) {
		for (ServerPlayer player : level.players()) {
			if (player.isSpectator()) continue;
			Village village = VillageQuests.getCachedVillage(player);
			if (village == null) continue;
			Evening already = evenings.get(village.getId());
			if (already != null && already.night == night) continue;
			if (newYear && !NewYear.isDue(level, village, player)) continue;
			BlockPos bell = level.getPoiManager()
				.findClosest(type -> type.is(PoiTypes.MEETING), village.getCenter(), 48, Occupancy.ANY).orElse(null);
			if (bell == null || !bell.closerThan(player.blockPosition(), PLAYER_NEAR) || !level.isPositionEntityTicking(bell)) continue;
			Evening evening = new Evening(level, bell, night, newYear, NewYear.takeAsked(village));
			evening.came.addAll(Kept.of(level).cameOn(village.getId(), night));
			evenings.put(village.getId(), evening);
		}
	}

	private static boolean isBrokenUp(ServerLevel level, Evening evening) {
		if (!level.isLoaded(evening.bell)) return false;
		if (!level.getPoiManager().exists(evening.bell, type -> type.is(PoiTypes.MEETING)) || level.isRaided(evening.bell)) return true;
		return evening.crowd.members().stream().anyMatch(villager ->
			villager.getBrain().hasMemoryValue(MemoryModuleType.NEAREST_HOSTILE)
				|| villager.getBrain().hasMemoryValue(MemoryModuleType.HURT_BY_ENTITY));
	}

	private static void hold(ServerLevel level, Village village, Evening evening) {
		if (!level.isPositionEntityTicking(evening.bell)) return;
		if (evening.rung < RINGS) {
			evening.rung++;
			ring(level, evening.bell);
		}
		evening.crowd.tick();
		NightMusic.play(level, evening.bell);
		if (evening.newYear) NewYear.hold(level, evening.bell, evening.crowd, evening.out);
		evening.out += Crowd.EVERY;
		for (ServerPlayer player : level.players()) {
			if (player.isSpectator() || !player.isAlive() || evening.came.contains(player.getUUID())
				|| !player.blockPosition().closerThan(evening.bell, AT_THE_BELL)) continue;
			int there = evening.timeThere.merge(player.getUUID(), Crowd.EVERY, Integer::sum);
			if (there >= VillagerGatheringSystem.CAME && offer(player, village, evening)) {
				evening.came.add(player.getUUID());
				Kept.of(level).came(village.getId(), evening.night, player.getUUID());
				VillageQuests.getReputationManager().applyReputationEvent(player, village, ReputationEvent.GATHERING_ATTENDED);
			}
		}
	}

	/**
	 * Heard and seen to swing, and not rung: a bell rung in earnest tells every villager in hearing
	 * to run indoors.
	 */
	private static void ring(ServerLevel level, BlockPos bell) {
		level.playSound(null, bell, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2.0F, 1.0F);
		level.getServer().getPlayerList().broadcast(null, bell.getX(), bell.getY(), bell.getZ(), 64.0, level.dimension(),
			new ClientboundBlockEventPacket(bell, level.getBlockState(bell).getBlock(), 1, Direction.NORTH.get3DDataValue()));
	}

	private static final String[] OFFERS = {
		"presses something wrapped in cloth into your hands. \"Eat. There's plenty.\"",
		"has been watching you stand there. \"You'll want something warm.\"",
		"holds out a plate without looking away from the moon. \"Go on.\"",
		"counts who has eaten, gets to you, and frowns. \"Here.\""
	};

	private static boolean offer(ServerPlayer player, Village village, Evening evening) {
		Villager host = evening.crowd.members().stream()
			.filter(villager -> !villager.isBaby() && evening.crowd.isHere(villager) && villager.distanceTo(player) < AT_THE_BELL)
			.min(Comparator.comparingDouble(villager -> villager.distanceToSqr(player))).orElse(null);
		if (host == null) return false;
		ThreadLocalRandom random = ThreadLocalRandom.current();
		ItemStack treat = evening.newYear ? NewYear.drink() : switch (random.nextInt(4)) {
			case 0 -> new ItemStack(Items.PUMPKIN_PIE);
			case 1 -> new ItemStack(Items.BAKED_POTATO, 2);
			case 2 -> new ItemStack(Items.COOKIE, 3);
			default -> new ItemStack(Items.MUSHROOM_STEW);
		};
		host.getLookControl().setLookAt(player);
		player.sendSystemMessage(Component.literal(VillageQuests.getNameManager().getName(host) + " "
			+ (evening.newYear ? NewYear.offer(player, village, host) : OFFERS[random.nextInt(OFFERS.length)]))
			.withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
		player.getInventory().placeItemBackInInventory(treat, Prediction.SERVER_ONLY);
		return true;
	}

	private static void end(ServerLevel level, @Nullable Village village, Evening evening, boolean ranItsLength) {
		evening.over = true;
		if (evening.newYear) {
			NewYear.takeInLanterns(level, evening.crowd);
			if (ranItsLength) NewYear.volley(level, evening.bell, 5);
			if (village != null) {
				NewYear.had(level, village, evening.came);
				if (ranItsLength) NewYear.had(level, village, NewYear.near(level, evening.bell).stream().map(ServerPlayer::getUUID).toList());
			}
		}
		evening.crowd.dismiss();
		if (village != null && !evening.came.isEmpty()) VillagerGatheringSystem.cameTo(village, evening.came, level.getOverworldClockTime());
	}

	/** Whether this village is out by its bell now. */
	public static boolean isOn(Village village) {
		return isOn(village.getId());
	}

	static boolean isOn(UUID village) {
		Evening evening = evenings.get(village);
		return evening != null && !evening.over;
	}

	/** Whether this village is out now, and for New Year's Eve. */
	public static boolean isNewYear(Village village) {
		Evening evening = evenings.get(village.getId());
		return evening != null && !evening.over && evening.newYear;
	}

	/** Where this village is out tonight, or null when it is not. */
	public static @Nullable BlockPos bell(Village village) {
		Evening evening = evenings.get(village.getId());
		return evening == null || evening.over ? null : evening.bell;
	}

	/** Somebody has taken on putting the lights out, which is asked once a night however it ends. */
	public static void lightsSeenTo(Village village) {
		Evening evening = evenings.get(village.getId());
		if (evening != null) evening.lightsSeenTo = true;
	}

	public static boolean areLightsSeenTo(Village village) {
		Evening evening = evenings.get(village.getId());
		return evening != null && evening.lightsSeenTo;
	}

	/** Whether nothing hostile is to appear of itself here. */
	public static boolean isQuiet(ServerLevel level, BlockPos pos) {
		if (evenings.isEmpty() || level.dimension() != Level.OVERWORLD) return false;
		long now = level.getOverworldClockTime();
		if (Math.floorMod(now, DAY) >= QUIET_ENDS) return false;
		for (Evening evening : evenings.values()) {
			if (evening.night == Math.floorDiv(now, DAY)
				&& Math.abs(pos.getX() - evening.bell.getX()) <= QUIET_AROUND
				&& Math.abs(pos.getZ() - evening.bell.getZ()) <= QUIET_AROUND
				&& pos.getY() >= evening.bell.getY() - QUIET_BELOW) return true;
		}
		return false;
	}

	public static void onServerStopping() {
		evenings.values().forEach(evening -> evening.crowd.dismiss());
		evenings.clear();
		PutOutLights.onServerStopping();
		NewYear.onServerStopping();
	}

	/** Who has been fed and counted tonight, so that leaving and coming back is not a second supper. */
	private static final class Kept extends SavedData {
		private record Night(UUID village, long night, List<UUID> came) {
			static final Codec<Night> CODEC = RecordCodecBuilder.create(fields -> fields.group(
				UUIDUtil.STRING_CODEC.fieldOf("village").forGetter(Night::village),
				Codec.LONG.fieldOf("night").forGetter(Night::night),
				UUIDUtil.STRING_CODEC.listOf().fieldOf("came").forGetter(Night::came)
			).apply(fields, Night::new));
		}

		static final Codec<Kept> CODEC = Night.CODEC.listOf().xmap(Kept::new, kept -> List.copyOf(kept.nights));
		static final SavedDataType<Kept> TYPE = new SavedDataType<>(
			Identifier.parse("village_quests_full_moon"), () -> new Kept(List.of()), CODEC, DataFixTypes.LEVEL);

		private final List<Night> nights;

		private Kept(List<Night> nights) {
			this.nights = new ArrayList<>(nights);
		}

		static Kept of(ServerLevel level) {
			return level.getDataStorage().computeIfAbsent(TYPE);
		}

		List<UUID> cameOn(UUID village, long night) {
			return nights.stream().filter(kept -> kept.night == night && kept.village.equals(village)).findFirst().map(Night::came).orElse(List.of());
		}

		void came(UUID village, long night, UUID player) {
			List<UUID> all = new ArrayList<>(cameOn(village, night));
			all.add(player);
			nights.removeIf(kept -> kept.night != night || kept.village.equals(village));
			nights.add(new Night(village, night, all));
			setDirty();
		}
	}
}
