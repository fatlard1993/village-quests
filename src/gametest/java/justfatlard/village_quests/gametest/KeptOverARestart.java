package justfatlard.village_quests.gametest;

import java.io.IOException;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Stream;
import justfatlard.village_quests.api.LessonApi;
import justfatlard.village_quests.manager.ActiveQuestManager;
import justfatlard.village_quests.quest.DeliverHayQuest;
import justfatlard.village_quests.quest.DialogueQuest;
import justfatlard.village_quests.quest.LessonQuest;
import justfatlard.village_quests.quest.MobEventQuest;
import justfatlard.village_quests.quest.MysteryQuest;
import justfatlard.village_quests.quest.QuestSaver;
import justfatlard.village_quests.quest.VillagerQuest;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;

/**
 * Quests half done when the world closes are half done when it opens again: the same beds counted,
 * the same message handed on, the same animal still out there with whoever has it.
 */
public final class KeptOverARestart implements FabricClientGameTest {
	private static final long DAY = 24L * 60L * 60L * 1000L;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;
		everyQuestCanBeSaved();

		TestWorldSave save;
		List<String> before = new ArrayList<>();
		BlockPos[] bell = new BlockPos[1];
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			world.getServer().runOnServer(server -> {
				ServerPlayer player = player(server);
				Villager giver = villager(player, 2);
				Villager other = villager(player, -2);
				bell[0] = player.blockPosition();

				VillagerQuest beds = Quests.take(player, Quests.make("ReplaceStolenBedsQuest", bell[0], 3));
				bed(player, 0);
				bed(player, 1);
				check(beds.patienceMs() == 7L * DAY, "building work is not given a week");
				check(List.of("6 days", "7 days").contains(beds.timeLeft(player)), "the book gives beds " + beds.timeLeft(player));

				DialogueQuest message = Quests.take(player, new DialogueQuest("Asker", giver.getUUID(), DialogueQuest.DialogueType.DELIVER_MESSAGE,
					"Target", other.getUUID(), "the seeds are ready", "They have been patient.", 3));
				check(message.patienceMs() == DAY / 48L, "a small errand is not given half an hour");

				MysteryQuest mystery = Quests.take(player, animalGone(player, other));
				Entity stray = player.level().getEntity(mystery.getStrayUuid());
				check(stray != null, "the missing animal is nowhere");
				check(stray.distanceTo(giver) < 12F, "the missing animal is not with whoever has it");
				mystery.investigateClue();

				roundTrip(server, player, giver, other);
				before.addAll(objectives(player));
				check(before.size() == 3, "not all three were taken on: " + before);
			});
			save = world.getWorldSave();
		}
		context.waitTicks(10);

		try (TestSingleplayerContext again = save.open()) {
			again.getConnection().waitForChunksRender();
			again.getServer().runOnServer(server -> {
				ServerPlayer player = player(server);
				check(objectives(player).equals(before), "carried " + before + " and came back with " + objectives(player));

				List<VillagerQuest> carried = List.copyOf(ActiveQuestManager.getActiveQuests(player));
				VillagerQuest beds = carried.getFirst();
				check(!beds.checkCompletion(player), "two beds passed for three after a restart");
				bed(player, 2);
				check(beds.checkCompletion(player), "the beds put down before the restart were forgotten");

				MysteryQuest mystery = (MysteryQuest) carried.getLast();
				Entity stray = player.level().getEntity(mystery.getStrayUuid());
				check(stray != null, "the missing animal did not outlast the restart");
				mystery.whileCarried(player);
				mystery.investigateClue();
				mystery.investigateClue();
				check(mystery.isInAccusationPhase(), "the first one asked was forgotten");
				mystery.makeAccusation(mystery.getCorrectAccusationIndex());
				check(mystery.checkCompletion(player) && mystery.isAccusedCorrectly(), "a mystery could not be solved after a restart");
				mystery.onComplete(player);
				check(stray.distanceTo(player.level().getEntity(mystery.getVillagerUuid())) < 8F, "the animal did not go home");
			});
		}
		context.waitTicks(10);
		System.out.println("[village-quests test] PASSED KeptOverARestart");
	}

	private static MysteryQuest animalGone(ServerPlayer player, Villager asker) {
		for (int seed = 0; seed < 200; seed++) {
			MysteryQuest quest = MysteryQuest.generateMysteryQuest("Loser", asker.getUUID(), player.blockPosition(), 0, new Random(seed), player.level());
			if (quest.getMysteryType() == MysteryQuest.MysteryType.MISSING_ANIMAL) return quest;
		}
		throw new AssertionError("no animal ever goes missing");
	}

	/** One whose clock is the server's own, which starts again from nothing; and one kept some other way. */
	private static void roundTrip(MinecraftServer server, ServerPlayer player, Villager giver, Villager other) {
		DeliverHayQuest hay = new DeliverHayQuest("Asker", giver.getUUID(), "Target", other.getUUID(), 2);
		CompoundTag tag = QuestSaver.write(hay, server.registryAccess());
		VillagerQuest back = QuestSaver.read(tag, server.registryAccess()).orElseThrow();
		VillagerQuest lesson = lesson(giver);
		VillagerQuest again = QuestSaver.read(QuestSaver.write(lesson, server.registryAccess()), server.registryAccess()).orElseThrow();
		check(again.getObjective().equals("show Teacher 16 bone meal") && again.getSubmissionItem() == Items.BONE_MEAL && again.getSubmissionAmount() == 16,
			"a lesson came back as " + again.getObjective() + " with " + again.getSubmissionAmount() + " " + again.getSubmissionItem());
		check(back != hay && back.getObjective().equals(hay.getObjective()) && back.sendsTo().equals(hay.sendsTo()), "hay came back as " + back.getObjective());
		tag.putString("shape", "as it used to be");
		check(QuestSaver.read(tag, server.registryAccess()).isEmpty(), "a quest saved some other way was put back half empty");
	}

	private static VillagerQuest lesson(Villager teacher) {
		LessonApi.Craft craft = new LessonApi.Craft("village-quests-test:craft", "nobody", new LessonApi.Policy(1000, 0F, 0F, 0F, 0F, 24000L),
			List.of(new LessonApi.Lesson("Show me.", "show {name} 16 bone meal", "", "", "", Items.BONE_MEAL,
				stack -> stack.is(Items.BONE_MEAL) && stack.getCount() >= 16, 1)), LessonApi.Openings.silent(), new LessonApi.Hooks() {});
		LessonApi.register(craft);
		try {
			var made = LessonQuest.class.getDeclaredConstructor(String.class, UUID.class, LessonApi.Craft.class, int.class, String.class);
			made.setAccessible(true);
			return made.newInstance("Teacher", teacher.getUUID(), craft, 1, null);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("could not make a lesson", e);
		}
	}

	private static void everyQuestCanBeSaved() {
		List<String> wrong = new ArrayList<>();
		int quests = 0;
		Path home = FabricLoader.getInstance().getModContainer("village-quests-justfatlard").orElseThrow()
			.findPath("justfatlard/village_quests/quest").orElseThrow();
		try (Stream<Path> files = Files.list(home)) {
			for (Path file : (Iterable<Path>) files::iterator) {
				String name = file.getFileName().toString();
				if (!name.endsWith(".class")) continue;
				Class<?> type = Class.forName("justfatlard.village_quests.quest." + name.substring(0, name.length() - 6));
				if (!VillagerQuest.class.isAssignableFrom(type) || MobEventQuest.class.isAssignableFrom(type) || Modifier.isAbstract(type.getModifiers())) continue;
				quests++;
				wrong.addAll(QuestSaver.unsaveable(type));
			}
		} catch (IOException | ClassNotFoundException e) {
			throw new AssertionError("could not look through the quests", e);
		}
		check(quests > 70, "only found " + quests + " kinds of quest");
		check(wrong.isEmpty(), "a restart would lose these: " + wrong);
	}

	private static List<String> objectives(ServerPlayer player) {
		return ActiveQuestManager.getActiveQuests(player).stream().map(VillagerQuest::getObjective).toList();
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	private static void bed(ServerPlayer player, int nth) {
		int quietly = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
		BlockPos pos = player.blockPosition().offset(9 + 2 * nth, 0, 7);
		var bed = Blocks.BED.red().defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
		player.level().setBlock(pos, bed.setValue(BedBlock.PART, BedPart.FOOT), quietly);
		player.level().setBlock(pos.south(), bed.setValue(BedBlock.PART, BedPart.HEAD), quietly);
	}

	private static Villager villager(ServerPlayer player, int east) {
		Villager villager = EntityTypes.VILLAGER.create(player.level(), EntitySpawnReason.COMMAND);
		villager.snapTo(player.getX() + east, player.getY(), player.getZ(), 0F, 0F);
		villager.setNoAi(true);
		villager.setPersistenceRequired();
		player.level().addFreshEntity(villager);
		return villager;
	}

	private static void check(boolean ok, String otherwise) {
		if (!ok) throw new AssertionError(otherwise);
	}
}
