package justfatlard.village_quests.gametest;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Stream;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.quest.MysteryQuest;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;

/** When a villager goes missing, whoever knows more is another villager who lives there, and so is everyone who can be blamed. */
public final class MissingSomebody implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "village-quests-justfatlard", session -> {
			session.onServer(server -> {
				List<Villager> village = Stream.of(-4, -2, 2, 4).map(east -> villager(session.player(), east)).toList();
				Villager giver = village.getFirst();
				Set<String> neighbours = new HashSet<>();
				for (Villager villager : village) {
					VillageQuests.getNameManager().assignNameIfNeeded(villager);
					if (villager != giver) neighbours.add(VillageQuests.getNameManager().getName(villager));
				}

				for (int seed = 0; seed < 100; seed++) {
					MysteryQuest quest = MysteryQuest.generateMysteryQuest("Asker", giver.getUUID(), session.player().blockPosition(), 100,
						new Random(seed), session.player().level());
					check(quest.getMysteryType() == MysteryQuest.MysteryType.MISSING_VILLAGER, "nobody was missing");
					String missing = quest.getTargetDescription();
					check(neighbours.contains(missing), missing + " is missing, and never lived here");
					for (int clue = 0; clue < 3; clue++) quest.investigateClue();
					for (String blamed : quest.getAccusationOptions()) {
						check(neighbours.contains(blamed), blamed + " could be blamed, and never lived here");
						check(!blamed.equals(missing), blamed + " could be blamed for going missing");
					}
				}
				village.forEach(Villager::discard);
			});
			System.out.println("[village-quests test] PASSED MissingSomebody");
		});
	}

	private static Villager villager(ServerPlayer player, int east) {
		Villager villager = EntityTypes.VILLAGER.create(player.level(), EntitySpawnReason.COMMAND);
		villager.snapTo(player.getX() + east, player.getY(), player.getZ(), 0F, 0F);
		villager.setNoAi(true);
		player.level().addFreshEntity(villager);
		return villager;
	}

	private static void check(boolean ok, String otherwise) {
		if (!ok) throw new AssertionError(otherwise);
	}
}
