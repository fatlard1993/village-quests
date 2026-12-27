package justfatlard.village_quests.gametest;

import static justfatlard.village_quests.gametest.Hamlet.check;

import java.util.ArrayList;
import java.util.List;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.VillageQuests;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

/** An op reads and sets a standing by command. */
public final class StandingCanBeSet implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;
		Smoke.run(context, "village-quests-justfatlard", session -> {
			Hamlet hamlet = Hamlet.build(session);
			List<String> wrong = new ArrayList<>();
			session.onServer(server -> {
				ServerPlayer player = session.player();
				player.setGameMode(GameType.SURVIVAL);
				VillageQuests.getReputationManager().setReputation(player, hamlet.village, 200);
				server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withPosition(net.minecraft.world.phys.Vec3.atCenterOf(hamlet.bell)), "quest standing @p 933");
				if (standing(player, hamlet) != 933) wrong.add("set to 933, a standing is " + standing(player, hamlet));
				server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withPosition(net.minecraft.world.phys.Vec3.atCenterOf(hamlet.bell).add(5000, 0, 0)), "quest standing @p 5");
				if (standing(player, hamlet) != 933) wrong.add("set to 5 from far away, a standing is " + standing(player, hamlet));
			});
			check(wrong.isEmpty(), String.join("; ", wrong));
		});
		System.out.println("[village-quests test] PASSED StandingCanBeSet");
	}

	private static int standing(ServerPlayer player, Hamlet hamlet) {
		return VillageQuests.getReputationManager().getReputation(player, hamlet.village);
	}
}
