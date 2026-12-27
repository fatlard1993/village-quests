package justfatlard.village_quests.gametest;

import static justfatlard.village_quests.gametest.Hamlet.check;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.VillageQuests;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** A village is grateful for a golem when it is built, and not again each time its chunk loads. */
public final class GolemsBuiltOnce implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;
		Smoke.run(context, "village-quests-justfatlard", session -> {
			Hamlet hamlet = Hamlet.build(session);
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				VillageQuests.getReputationManager().setReputation(session.player(), hamlet.village, 0);
				BlockPos feet = session.player().blockPosition().offset(-3, 0, 3);
				level.setBlockAndUpdate(feet, Blocks.IRON_BLOCK.defaultBlockState());
				for (int side = -1; side <= 1; side++) level.setBlockAndUpdate(feet.offset(side, 1, 0), Blocks.IRON_BLOCK.defaultBlockState());
				level.setBlockAndUpdate(feet.above(2), Blocks.CARVED_PUMPKIN.defaultBlockState());

				var golems = level.getEntitiesOfClass(IronGolem.class, new AABB(feet).inflate(4));
				check(golems.size() == 1 && golems.getFirst().isPlayerCreated(), "building a golem made " + golems);
				int built = standing(session, hamlet);
				check(built > 0, "a golem built for the village earned " + built);

				// What Fabric calls for every entity that comes in with its chunk.
				for (int times = 0; times < 3; times++) ServerEntityEvents.ENTITY_LOAD.invoker().onLoad(golems.getFirst(), level);
				check(standing(session, hamlet) == built, "loaded three times more, the same golem took " + built + " to " + standing(session, hamlet));
			});
		});
		System.out.println("[village-quests test] PASSED GolemsBuiltOnce");
	}

	private static int standing(Smoke.Session session, Hamlet hamlet) {
		return VillageQuests.getReputationManager().getReputation(session.player(), hamlet.village);
	}
}
