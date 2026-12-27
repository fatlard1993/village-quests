package justfatlard.village_quests.gametest;

import static justfatlard.village_quests.gametest.Hamlet.check;

import java.util.ArrayList;
import java.util.List;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.VillageQuests;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.GameType;

/** Hitting the village golem costs half of what hitting a villager does. */
public final class GolemsMindBeingHit implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;
		Smoke.run(context, "village-quests-justfatlard", session -> {
			Hamlet hamlet = Hamlet.build(session);
			List<String> wrong = new ArrayList<>();
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				ServerPlayer player = session.player();
				player.setGameMode(GameType.SURVIVAL);
				VillageQuests.getReputationManager().setReputation(player, hamlet.village, 200);
				IronGolem golem = spawn(level, EntityTypes.IRON_GOLEM, player.blockPosition().offset(2, 0, 2));
				golem.hurtServer(level, level.damageSources().playerAttack(player), 1F);
				if (standing(player, hamlet) != 196) wrong.add("hitting the golem took 200 to " + standing(player, hamlet));
				VillageQuests.getReputationManager().setReputation(player, hamlet.village, 200);
				Villager struck = hamlet.grown.getFirst();
				struck.hurtServer(level, level.damageSources().playerAttack(player), 1F);
				if (standing(player, hamlet) != 192) wrong.add("hitting a villager took 200 to " + standing(player, hamlet));
			});
			check(wrong.isEmpty(), String.join("; ", wrong));
		});
		System.out.println("[village-quests test] PASSED GolemsMindBeingHit");
	}

	private static <E extends Mob> E spawn(ServerLevel level, EntityType<E> type, BlockPos at) {
		E mob = type.create(level, EntitySpawnReason.COMMAND);
		mob.setNoAi(true);
		mob.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
		level.addFreshEntity(mob);
		return mob;
	}

	private static int standing(ServerPlayer player, Hamlet hamlet) {
		return VillageQuests.getReputationManager().getReputation(player, hamlet.village);
	}
}
