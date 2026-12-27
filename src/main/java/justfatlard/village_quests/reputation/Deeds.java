package justfatlard.village_quests.reputation;

import java.util.Set;

import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.feline.Cat;

/** The small things done in passing that a village notices. */
public final class Deeds {
	private Deeds() {}

	public static final int TRADES_A_DAY = 5;
	public static final int SMALL_HARMS_A_DAY = 5;

	/** On an animal born of two a player fed. */
	public static final String RAISED = "village-quests.raised";

	private static final Set<EntityType<?>> LIVESTOCK = Set.of(EntityTypes.COW, EntityTypes.PIG, EntityTypes.SHEEP, EntityTypes.CHICKEN,
		EntityTypes.GOAT, EntityTypes.HORSE, EntityTypes.DONKEY);

	/** The village this place is in, or null. */
	static Village villageAt(ServerLevel level, BlockPos pos) {
		Village village = VillageQuests.getVillageManager().findNearestVillage(level, pos);
		return village != null && village.isNearby(pos) ? village : null;
	}

	public static void traded(ServerPlayer player, BlockPos at) {
		few(player, at, "trade", TRADES_A_DAY, 1);
	}

	/** Farmland with something growing on it, jumped on. */
	public static void trampled(ServerPlayer player, BlockPos farmland) {
		few(player, farmland, "crop", SMALL_HARMS_A_DAY, -1);
	}

	/** An animal killed that belongs to the village: nobody's pet, and none a player raised, named or led there. */
	public static void killed(ServerPlayer player, Animal animal) {
		if (animal.hasCustomName() || animal.isLeashed() || animal.entityTags().contains(RAISED)) return;
		if (animal instanceof Cat cat) {
			if (!cat.isTame()) few(player, cat.blockPosition(), "cat", Integer.MAX_VALUE, -3);
		} else if (LIVESTOCK.contains(animal.getType()) && !(animal instanceof AbstractHorse horse && horse.isTamed())) {
			few(player, animal.blockPosition(), "livestock", SMALL_HARMS_A_DAY, -1);
		}
	}

	public static void onServerStopping() {
		DailyLimit.clear();
		FiresLit.clear();
	}

	private static void few(ServerPlayer player, BlockPos at, String what, int most, int points) {
		Village village = villageAt(player.level(), at);
		if (village != null && DailyLimit.count(player, village, what, most))
			VillageQuests.getReputationManager().modifyReputation(player, village, points);
	}
}
