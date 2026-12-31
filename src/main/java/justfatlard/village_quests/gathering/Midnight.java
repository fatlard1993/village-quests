package justfatlard.village_quests.gathering;

import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.RealmApi;
import justfatlard.village_quests.VillageQuestsConfig;
import justfatlard.village_quests.util.Land;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The real midnight at the end of the year: a countdown for everybody online, and fireworks over wherever each of them is. */
public final class Midnight {
	private static final int SECOND = 20;
	private static final int ROCKETS = 14;
	private static final int BETWEEN_ROCKETS = 22;
	private static final int BIG_FROM = 3;
	private static final double SEEN_FROM = 128.0;
	/** Two this close together stand under one lot of fireworks. */
	private static final double TOGETHER = 32.0;
	/** Deeper than a cellar, with no daylight, is underground. */
	private static final int UNDERGROUND = 10;
	/** Room enough under a roof of rock, as in the Nether, for a rocket to go up and burst. */
	private static final int CAVERN = 12;

	private static @Nullable MidnightWatch watch;
	private static final List<Show> shows = new ArrayList<>();
	/** Ticks left of a countdown an op is trying out alone. */
	private static final Map<UUID, Integer> tryouts = new HashMap<>();

	/** What fireworks are to somebody where they are now. */
	public enum Sky {
		/** Open above, or near enough: rockets. */
		OPEN,
		/** A cavern in a world with a roof: rockets, that burst under it. */
		CAVERN,
		/** Underground: thuds from far above, and dust off the ceiling. */
		BURIED,
		/** In an arena, a lesson, a workshop: words only, silently, with nothing for anybody else to notice. */
		HUSHED,
		/** Not let in to play yet: nothing at all. */
		NOT_IN
	}

	private static final class Show {
		final UUID player;
		final boolean alone;
		int age;

		Show(UUID player, boolean alone) {
			this.player = player;
			this.alone = alone;
		}
	}

	private Midnight() {}

	static void startOver() {
		watch = null;
	}

	/** Every tick. */
	public static void tick(MinecraftServer server) {
		if (watch == null) watch = new MidnightWatch(NewYear.now(), VillageQuestsConfig.getNewYearZone());
		int left = watch.look(NewYear.now());
		if (left != MidnightWatch.NOTHING && VillageQuestsConfig.isNewYear()) {
			List<ServerPlayer> players = server.getPlayerList().getPlayers();
			int year = NewYear.today().getYear() + (left == 0 ? 0 : 1);
			for (ServerPlayer player : players) say(player, left, year);
			if (left == 0) light(players);
		}
		tickTryouts(server);
		for (Iterator<Show> each = shows.iterator(); each.hasNext(); ) {
			Show show = each.next();
			ServerPlayer player = server.getPlayerList().getPlayer(show.player);
			if (player == null || show.age >= ROCKETS * BETWEEN_ROCKETS) {
				each.remove();
				continue;
			}
			// The first three go up together.
			int rockets = show.age == 0 ? 3 : show.age % BETWEEN_ROCKETS == 0 ? 1 : 0;
			for (int i = 0; i < rockets; i++) one(player, show.alone);
			show.age++;
		}
		Fireworks.tick();
	}

	/** The last ten seconds and what follows, for this player alone. */
	public static void tryOut(ServerPlayer player) {
		tryouts.put(player.getUUID(), MidnightWatch.COUNTED * SECOND);
	}

	private static void tickTryouts(MinecraftServer server) {
		for (Iterator<Map.Entry<UUID, Integer>> each = tryouts.entrySet().iterator(); each.hasNext(); ) {
			Map.Entry<UUID, Integer> tryout = each.next();
			ServerPlayer player = server.getPlayerList().getPlayer(tryout.getKey());
			int left = tryout.getValue();
			if (player != null && left % SECOND == 0) say(player, left / SECOND, NewYear.today().getYear() + 1);
			if (player != null && left == 0) shows.add(new Show(player.getUUID(), true));
			if (player == null || left == 0) each.remove();
			else tryout.setValue(left - 1);
		}
	}

	private static void light(List<ServerPlayer> players) {
		List<ServerPlayer> lit = new ArrayList<>();
		for (ServerPlayer player : players) {
			// Somebody unseen is not to be found by the rockets over their head.
			boolean alone = player.isSpectator() || player.isInvisible();
			Sky sky = skyOver(player);
			boolean shared = !alone && sky != Sky.BURIED && lit.stream()
				.anyMatch(other -> other.level() == player.level() && other.distanceTo(player) < TOGETHER);
			if (shared) continue;
			shows.add(new Show(player.getUUID(), alone));
			if (!alone && sky != Sky.BURIED && sky != Sky.HUSHED && sky != Sky.NOT_IN) lit.add(player);
		}
	}

	public static Sky skyOver(ServerPlayer player) {
		if (PandoricalApi.isHeld(player)) return Sky.NOT_IN;
		ServerLevel level = player.level();
		if (PandoricalApi.realms().has(level, RealmApi.Trait.DOORS_ONLY)) return Sky.HUSHED;
		BlockPos eyes = BlockPos.containing(player.getEyePosition());
		int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, eyes.getX(), eyes.getZ());
		if (top <= eyes.getY() + UNDERGROUND || level.getBrightness(LightLayer.SKY, eyes) > 0) return Sky.OPEN;
		return level.dimensionType().hasCeiling() && ceilingOver(level, eyes, CAVERN) == null ? Sky.CAVERN : Sky.BURIED;
	}

	/** The first solid block straight above within {@code reach}, or null. */
	private static @Nullable BlockPos ceilingOver(ServerLevel level, BlockPos from, int reach) {
		for (int up = 1; up <= reach; up++) {
			BlockPos at = from.above(up);
			if (!level.getBlockState(at).getCollisionShape(level, at).isEmpty()) return at;
		}
		return null;
	}

	private static void say(ServerPlayer player, int left, int year) {
		Sky sky = skyOver(player);
		if (sky == Sky.NOT_IN) return;
		if (left == MidnightWatch.WARNING) {
			player.sendOverlayMessage(Component.literal("A minute to midnight, "
				+ VillageQuestsConfig.getNewYearZone().getDisplayName(TextStyle.FULL, Locale.ENGLISH)).withStyle(ChatFormatting.GOLD));
			return;
		}
		if (sky == Sky.HUSHED) {
			player.sendOverlayMessage(Component.literal(left == 0 ? "Happy New Year. It's " + year + "." : String.valueOf(left)).withStyle(ChatFormatting.GOLD));
			return;
		}
		if (left > 0) {
			Fireworks.sound(player, SoundEvents.NOTE_BLOCK_BELL.value(), player.getEyePosition(), 0.6F, left <= BIG_FROM ? 1.2F : 0.8F);
		}
		if (left > BIG_FROM) {
			player.sendOverlayMessage(Component.literal(String.valueOf(left)).withStyle(ChatFormatting.GOLD));
		} else if (left > 0) {
			title(player, String.valueOf(left), "", 0, 25, 5);
		} else {
			title(player, "Happy New Year", sky == Sky.BURIED ? "Far overhead, the sky is going off" : String.valueOf(year), 10, 70, 20);
		}
	}

	private static void title(ServerPlayer player, String title, String under, int in, int stay, int out) {
		player.connection.send(new ClientboundSetTitlesAnimationPacket(in, stay, out));
		player.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(under).withStyle(ChatFormatting.YELLOW)));
		player.connection.send(new ClientboundSetTitleTextPacket(Component.literal(title).withStyle(ChatFormatting.GOLD)));
	}

	private static void one(ServerPlayer player, boolean alone) {
		switch (skyOver(player)) {
			case OPEN -> rocket(player, alone, false);
			case CAVERN -> rocket(player, alone, true);
			case BURIED -> thud(player);
			case HUSHED, NOT_IN -> {}
		}
	}

	private static void rocket(ServerPlayer player, boolean alone, boolean underRoof) {
		ThreadLocalRandom random = ThreadLocalRandom.current();
		ServerLevel level = player.level();
		double angle = random.nextDouble(Math.TAU);
		double out = underRoof ? random.nextDouble(2, 5) : random.nextDouble(9, 18);
		double x = player.getX() + Math.cos(angle) * out;
		double z = player.getZ() + Math.sin(angle) * out;
		BlockPos at = BlockPos.containing(x, player.getEyeY(), z);
		if (!Land.here(level, at)) return;
		double y = player.getY();
		double rise = random.nextDouble(18, 28);
		if (underRoof) {
			BlockPos roof = ceilingOver(level, at, 24);
			if (!level.getBlockState(at).isAir()) return;
			if (roof != null) rise = Math.min(rise, roof.getY() - y - 3);
			if (rise < 5) return;
		} else {
			y = Math.max(y, level.getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ()));
		}
		List<ServerPlayer> watching = alone ? List.of(player) : level.players().stream()
			.filter(other -> other.distanceTo(player) < SEEN_FROM && canWatch(other)).toList();
		Fireworks.launch(level, new Vec3(x, y, z), rise, watching, random);
	}

	private static boolean canWatch(ServerPlayer player) {
		Sky sky = skyOver(player);
		return sky == Sky.OPEN || sky == Sky.CAVERN;
	}

	private static void thud(ServerPlayer player) {
		ThreadLocalRandom random = ThreadLocalRandom.current();
		ServerLevel level = player.level();
		BlockPos eyes = BlockPos.containing(player.getEyePosition());
		Fireworks.sound(player, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST_FAR,
			player.getEyePosition().add(random.nextDouble(-6, 6), 10, random.nextDouble(-6, 6)), 1.5F, 0.5F + random.nextFloat(0.15F));
		BlockPos ceiling = ceilingOver(level, eyes, 12);
		if (ceiling == null) return;
		BlockState rock = level.getBlockState(ceiling);
		level.sendParticles(player, new BlockParticleOption(ParticleTypes.FALLING_DUST, rock), false, false,
			ceiling.getX() + 0.5, ceiling.getY() - 0.1, ceiling.getZ() + 0.5, 12, 1.2, 0.0, 1.2, 0.0);
	}

	public static void onServerStopping() {
		watch = null;
		shows.clear();
		tryouts.clear();
		Fireworks.onServerStopping();
	}
}
