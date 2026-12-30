package justfatlard.village_quests.gametest;

import static justfatlard.village_quests.gametest.Hamlet.check;

import java.util.ArrayList;
import java.util.List;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.VillageQuests;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import justfatlard.village_quests.reputation.Deeds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/** A crop trampled or an animal of the village killed is minded a little; what a player raised is theirs. */
public final class CropsAndAnimalsAreMinded implements FabricClientGameTest {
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
				BlockPos farm = hamlet.bell.offset(6, -1, 6);
				trample(level, player, farm, false);
				if (standing(player, hamlet) != 200) wrong.add("trampling bare farmland took 200 to " + standing(player, hamlet));
				trample(level, player, farm, true);
				if (standing(player, hamlet) != 199) wrong.add("trampling a crop took 200 to " + standing(player, hamlet));
				for (int more = 0; more < 10; more++) trample(level, player, farm, true);
				if (standing(player, hamlet) != 200 - Deeds.SMALL_HARMS_A_DAY) wrong.add("a day of trampling took 200 to " + standing(player, hamlet));

				VillageQuests.getReputationManager().setReputation(player, hamlet.village, 200);
				BlockPos pen = hamlet.bell.offset(5, 0, -5);
				kill(level, player, spawn(level, EntityTypes.COW, pen));
				if (standing(player, hamlet) != 199) wrong.add("killing the village's cow took 200 to " + standing(player, hamlet));
				Cow mother = spawn(level, EntityTypes.COW, pen);
				Cow father = spawn(level, EntityTypes.COW, pen);
				Cow calf = spawn(level, EntityTypes.COW, pen);
				mother.finalizeSpawnChildFromBreeding(level, father, calf);
				kill(level, player, calf);
				if (standing(player, hamlet) != 199) wrong.add("killing a cow they raised took 199 to " + standing(player, hamlet));
				spawn(level, EntityTypes.SNIFFER, pen).spawnChildFromBreeding(level, spawn(level, EntityTypes.SNIFFER, pen));
				spawn(level, EntityTypes.FROG, pen).spawnChildFromBreeding(level, spawn(level, EntityTypes.FROG, pen));
				Cat stray = spawn(level, EntityTypes.CAT, pen);
				kill(level, player, stray);
				if (standing(player, hamlet) != 196) wrong.add("killing the village's cat took 199 to " + standing(player, hamlet));
				Cat pet = spawn(level, EntityTypes.CAT, pen);
				pet.tame(player);
				kill(level, player, pet);
				if (standing(player, hamlet) != 196) wrong.add("losing a pet cat took 196 to " + standing(player, hamlet));
			});
			check(wrong.isEmpty(), String.join("; ", wrong));
		});
		System.out.println("[village-quests test] PASSED CropsAndAnimalsAreMinded");
	}

	private static <E extends Mob> E spawn(ServerLevel level, EntityType<E> type, BlockPos at) {
		E mob = type.create(level, EntitySpawnReason.COMMAND);
		mob.setNoAi(true);
		mob.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
		level.addFreshEntity(mob);
		return mob;
	}

	private static void kill(ServerLevel level, ServerPlayer player, Mob mob) {
		mob.hurtServer(level, level.damageSources().playerAttack(player), 1000F);
		check(mob.isDeadOrDying(), "nothing was killed, so nothing was tried");
	}

	private static void trample(ServerLevel level, ServerPlayer player, BlockPos at, boolean sown) {
		level.setBlockAndUpdate(at, Blocks.FARMLAND.defaultBlockState());
		level.setBlockAndUpdate(at.above(), sown ? Blocks.WHEAT.defaultBlockState() : Blocks.AIR.defaultBlockState());
		for (int tries = 0; tries < 50 && level.getBlockState(at).is(Blocks.FARMLAND); tries++) Blocks.FARMLAND.fallOn(level, level.getBlockState(at), at, player, 20);
		check(!level.getBlockState(at).is(Blocks.FARMLAND), "the farmland was not trampled, so nothing was tried");
	}

	private static int standing(ServerPlayer player, Hamlet hamlet) {
		return VillageQuests.getReputationManager().getReputation(player, hamlet.village);
	}
}
