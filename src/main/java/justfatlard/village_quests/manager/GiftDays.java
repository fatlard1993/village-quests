package justfatlard.village_quests.manager;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

/**
 * Which villagers a player might hand something to today, and which they already have. A day is the
 * village's own, by the clock in its sky, so sleeping brings the next one; whether today is a day for
 * it is settled once for each player and villager, so asking again does not bring the offer up.
 */
final class GiftDays {
	private static final long DAY = 24000L;

	private record Pair(UUID player, UUID villager) {}

	private final Map<Pair, Long> given = new ConcurrentHashMap<>();

	void gave(UUID player, UUID villager, long clock) {
		long day = Math.floorDiv(clock, DAY);
		given.values().removeIf(other -> other != day);
		given.put(new Pair(player, villager), day);
	}

	boolean gaveToday(UUID player, UUID villager, long clock) {
		Long day = given.get(new Pair(player, villager));
		return day != null && day == Math.floorDiv(clock, DAY);
	}

	/** Whether today is one of the days, one in this many, that this player might think of it, with nothing given yet. */
	boolean today(UUID player, UUID villager, long clock, int oneIn) {
		if (gaveToday(player, villager, clock)) return false;
		long mixed = player.getLeastSignificantBits() * 31 + villager.getLeastSignificantBits();
		mixed = (mixed ^ Math.floorDiv(clock, DAY) * 0x9E3779B97F4A7C15L) * 0xBF58476D1CE4E5B9L;
		mixed = (mixed ^ mixed >>> 31) * 0x94D049BB133111EBL;
		return Math.floorMod(mixed ^ mixed >>> 29, oneIn) == 0;
	}

	ListTag save() {
		ListTag list = new ListTag();
		given.forEach((pair, day) -> {
			CompoundTag tag = new CompoundTag();
			tag.store("player", UUIDUtil.CODEC, pair.player());
			tag.store("villager", UUIDUtil.CODEC, pair.villager());
			tag.putLong("day", day);
			list.add(tag);
		});
		return list;
	}

	void load(ListTag list) {
		given.clear();
		list.compoundStream().forEach(tag -> tag.read("player", UUIDUtil.CODEC).ifPresent(player -> tag.read("villager", UUIDUtil.CODEC)
			.ifPresent(villager -> tag.getLong("day").ifPresent(day -> given.put(new Pair(player, villager), day)))));
	}

	void clear() {
		given.clear();
	}
}
