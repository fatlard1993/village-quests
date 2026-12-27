package justfatlard.village_quests.reputation;

import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.golem.IronGolem;

/** A village thanks whoever presses iron into its golem's cracks, a few times a day, and minds one being hit. */
public final class GolemCare {
	private GolemCare() {}

	/** Enough to mend one badly hurt golem. */
	public static final int A_DAY = 4;

	public static void mended(ServerPlayer player, IronGolem golem) {
		Village village = Deeds.villageAt(player.level(), golem.blockPosition());
		if (village != null && DailyLimit.count(player, village, "golem", A_DAY))
			VillageQuests.getReputationManager().applyReputationEvent(player, village, ReputationEvent.GOLEM_MENDED);
	}

	public static void hit(ServerPlayer player, IronGolem golem) {
		Village village = Deeds.villageAt(player.level(), golem.blockPosition());
		if (village != null) VillageQuests.getReputationManager().applyReputationEvent(player, village, ReputationEvent.GOLEM_HIT);
	}
}
