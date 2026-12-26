package justfatlard.village_quests.gametest;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.manager.ActiveQuestManager;
import justfatlard.village_quests.quest.VillagerQuest;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * Work put up around a village is seen the first time its asker is spoken to, wherever it stands; what
 * stood there before does not count; and mending one golem is about that golem.
 */
public final class WorkThatShows implements FabricClientGameTest {
	private interface Putting {
		void at(ServerLevel level, BlockPos pos);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "village-quests-justfatlard", session -> {
			session.onServer(server -> {
				ServerPlayer player = session.player();
				BlockPos bell = player.blockPosition();
				List<String> wrong = new ArrayList<>();
				shows(player, wrong, "WarmTheVillageQuest", 4, block(Blocks.CAMPFIRE), bell, "plains");
				shows(player, wrong, "ShelterAnimalsQuest", 9, block(Blocks.OAK_FENCE), bell, "plains");
				shows(player, wrong, "DrainFloodingQuest", 4, block(Blocks.SPONGE), bell, "plains");
				shows(player, wrong, "RetryDrainFloodingQuest", 4, block(Blocks.WET_SPONGE), bell, "plains", 1);
				shows(player, wrong, "PlantFlowersQuest", 12, block(Blocks.POPPY), bell, "plains");
				shows(player, wrong, "RetryPlantFlowersQuest", 12, WorkThatShows::sunflower, bell, "plains", 1);
				shows(player, wrong, "ReplaceStolenBedsQuest", 3, WorkThatShows::bed, bell, 3);
				shows(player, wrong, "VillageDevelopmentQuest", 2, WorkThatShows::bed, bell, 0);
				shows(player, wrong, "SignalFireQuest", 1, (level, pos) -> level.setBlockAndUpdate(pos.above(7), Blocks.SOUL_CAMPFIRE.defaultBlockState()), bell, "Farhill");

				VillagerQuest low = quest("SignalFireQuest", bell, "Farhill");
				take(player, low);
				player.level().setBlockAndUpdate(bell.offset(5, 0, 5), Blocks.SOUL_CAMPFIRE.defaultBlockState());
				if (low.checkCompletion(player)) wrong.add("a signal fire on the ground was taken for one up high");
				ActiveQuestManager.abandonByPlayer(player, low);

				IronGolem hurt = golem(player, 40F);
				golem(player, 100F);
				for (Object[] args : List.of(new Object[]{"HealGolemQuest", hurt.getUUID()}, new Object[]{"RetryHealGolemQuest", hurt.getUUID(), 1})) {
					hurt.setHealth(40F);
					VillagerQuest mend = quest((String) args[0], java.util.Arrays.copyOfRange(args, 1, args.length));
					if (mend.checkCompletion(player)) wrong.add(args[0] + ": a healthy golem passed for the hurt one");
					hurt.setHealth(90F);
					if (!mend.checkCompletion(player)) wrong.add(args[0] + ": the mended golem was not noticed");
				}
				if (!wrong.isEmpty()) throw new AssertionError(String.join("; ", wrong));
			});
			System.out.println("[village-quests test] PASSED WorkThatShows");
		});
	}

	private static void shows(ServerPlayer player, List<String> wrong, String name, int needed, Putting put, Object... args) {
		ServerLevel level = player.level();
		BlockPos bell = player.blockPosition();
		List<BlockPos> spots = new ArrayList<>();
		// Odd offsets from the bell on both sides, a few blocks apart.
		for (int i = 0; i < needed * 2; i++) spots.add(bell.offset(7 + 2 * (i % 6), 0, 7 + 4 * (i / 6)));
		for (int i = 0; i < needed; i++) put.at(level, spots.get(i));

		VillagerQuest quest = quest(name, args);
		take(player, quest);
		if (quest.checkCompletion(player)) wrong.add(name + ": done before anything was put up");
		for (int i = needed; i < 2 * needed - 1; i++) put.at(level, spots.get(i));
		if (quest.checkCompletion(player)) wrong.add(name + ": done one short of " + needed);
		put.at(level, spots.getLast());
		if (!quest.checkCompletion(player)) wrong.add(name + ": all " + needed + " up, and not noticed");

		ActiveQuestManager.abandonByPlayer(player, quest);
		for (BlockPos pos : BlockPos.betweenClosed(bell.offset(5, 0, 5), bell.offset(20, 9, 30))) {
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
	}

	private static void take(ServerPlayer player, VillagerQuest quest) {
		if (!ActiveQuestManager.acceptQuest(player, quest, null)) throw new AssertionError(quest + " was not taken on");
	}

	private static VillagerQuest quest(String name, Object... args) {
		try {
			Constructor<?> made = Class.forName("justfatlard.village_quests.quest." + name).getDeclaredConstructors()[0];
			made.setAccessible(true);
			List<Object> all = new ArrayList<>(List.of("Asker", UUID.randomUUID()));
			all.addAll(List.of(args));
			return (VillagerQuest) made.newInstance(all.toArray());
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("cannot make a " + name, e);
		}
	}

	private static IronGolem golem(ServerPlayer player, float health) {
		IronGolem golem = EntityTypes.IRON_GOLEM.create(player.level(), EntitySpawnReason.COMMAND);
		golem.snapTo(player.getX() + 4, player.getY(), player.getZ(), 0F, 0F);
		golem.setNoAi(true);
		player.level().addFreshEntity(golem);
		golem.setHealth(health);
		return golem;
	}

	private static Putting block(Block block) {
		return (level, pos) -> level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
	}

	private static void sunflower(ServerLevel level, BlockPos pos) {
		int quietly = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
		level.setBlock(pos, Blocks.SUNFLOWER.defaultBlockState(), quietly);
		level.setBlock(pos.above(), Blocks.SUNFLOWER.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER), quietly);
	}

	private static void bed(ServerLevel level, BlockPos pos) {
		int quietly = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
		var bed = Blocks.BED.red().defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
		level.setBlock(pos, bed.setValue(BedBlock.PART, BedPart.FOOT), quietly);
		level.setBlock(pos.south(), bed.setValue(BedBlock.PART, BedPart.HEAD), quietly);
	}
}
