package justfatlard.village_quests.gametest;

import static justfatlard.village_quests.gametest.Hamlet.check;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.VillageQuests;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ConversionParams;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;

/** Whoever cured a villager is thanked, once for each villager, and nobody who only stood by. */
public final class CuresAreThankedOnce implements FabricClientGameTest {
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
				ZombieVillager first = spawn(level, EntityTypes.ZOMBIE_VILLAGER, player.blockPosition().offset(5, 0, 5));
				Villager cured = cure(level, first, UUID.randomUUID());
				if (standing(player, hamlet) != 200) wrong.add("standing by somebody else's cure took 200 to " + standing(player, hamlet));
				cured.discard();

				cured = cure(level, spawn(level, EntityTypes.ZOMBIE_VILLAGER, player.blockPosition().offset(5, 0, 5)), player.getUUID());
				int once = standing(player, hamlet);
				if (once <= 200) wrong.add("curing a villager took 200 to " + once);

				ZombieVillager again = cured.convertTo(EntityTypes.ZOMBIE_VILLAGER, ConversionParams.single(cured, true, true), turned -> {});
				again.setNoAi(true);
				cure(level, again, player.getUUID());
				if (standing(player, hamlet) != once) wrong.add("the same villager cured again took " + once + " to " + standing(player, hamlet));
			});
			check(wrong.isEmpty(), String.join("; ", wrong));
		});
		System.out.println("[village-quests test] PASSED CuresAreThankedOnce");
	}

	private static <E extends Mob> E spawn(ServerLevel level, EntityType<E> type, BlockPos at) {
		E mob = type.create(level, EntitySpawnReason.COMMAND);
		mob.setNoAi(true);
		mob.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
		level.addFreshEntity(mob);
		return mob;
	}

	private static Villager cure(ServerLevel level, ZombieVillager zombie, UUID healer) {
		BlockPos at = zombie.blockPosition();
		try {
			var start = ZombieVillager.class.getDeclaredMethod("startConverting", UUID.class, int.class);
			start.setAccessible(true);
			start.invoke(zombie, healer, 1);
			var finish = ZombieVillager.class.getDeclaredMethod("finishConversion", ServerLevel.class);
			finish.setAccessible(true);
			finish.invoke(zombie, level);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("could not cure a zombie villager", e);
		}
		return level.getEntitiesOfClass(Villager.class, new AABB(at).inflate(1)).getFirst();
	}

	private static int standing(ServerPlayer player, Hamlet hamlet) {
		return VillageQuests.getReputationManager().getReputation(player, hamlet.village);
	}
}
