package justfatlard.village_quests.gametest;

import static justfatlard.village_quests.gametest.Hamlet.DAY;
import static justfatlard.village_quests.gametest.Hamlet.check;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.manager.ActiveQuestManager;
import justfatlard.village_quests.manager.DialogueManager;
import justfatlard.village_quests.quest.QuestCompletionMailSystem;
import justfatlard.village_quests.quest.VillagerMemory;
import justfatlard.village_quests.quest.VillagerQuest;
import justfatlard.village_quests.reputation.BehaviorReputationTracker;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * What a villager knows of you outlasts a restart: that you have met, what befell them, and that you
 * gave them something today. And a night spent in a village is one under a night sky.
 */
public final class VillagersRemember implements FabricClientGameTest {
	/** As another mod writes one: its own package, its own record, and the time by the server's count. */
	private static class Pit extends VillagerQuest {
		private record Dug(BlockPos at, String how, int deep) {}

		private final Set<BlockPos> before;
		private final Dug dug;
		private final Item tool;
		private boolean begun;

		Pit(UUID asker, BlockPos at) {
			super(QuestType.CREATION, "Ro", asker, 4);
			this.before = Set.of(at, at.above());
			this.dug = new Dug(at, "by hand", 3);
			this.tool = Items.IRON_SHOVEL;
		}

		@Override
		public String getDescription() { return "Dig me a pit."; }

		@Override
		public String getObjective() { return "dig " + dug + " with " + tool + " not at " + before.stream().sorted().toList() + (begun ? ", begun" : ""); }

		@Override
		public boolean checkCompletion(ServerPlayer player) { return false; }

		@Override
		public void onComplete(ServerPlayer player) {}

		@Override
		public void onAccept(ServerPlayer player) {
			begun = true;
			initStartTick(player.level().getServer().getTickCount());
		}
	}

	/** Holds something there is no writing down. */
	private static final class Whim extends Pit {
		private final Runnable whim = () -> {};

		Whim(UUID asker, BlockPos at) {
			super(asker, at);
		}
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;
		TestWorldSave save;
		UUID[] who = new UUID[1];
		String[] pit = new String[1];
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			world.getServer().runOnServer(server -> {
				ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
				Villager villager = EntityTypes.VILLAGER.create(player.level(), EntitySpawnReason.COMMAND);
				villager.snapTo(player.getX() + 2, player.getY(), player.getZ(), 0F, 0F);
				villager.setNoAi(true);
				villager.setPersistenceRequired();
				player.level().addFreshEntity(villager);
				who[0] = villager.getUUID();
				VillagerMemory.recordMemory(who[0], VillagerMemory.MemoryType.GOLEM_LOST);
				player.getInventory().add(new ItemStack(Items.BREAD, 8));

				boolean given = false;
				for (int i = 0; i < 40 && !given; i++) {
					List<String> actions = open(player, villager);
					int at = actions.indexOf("caretaking_gift");
					if (at >= 0) VillageQuests.getDialogueManager().handleResponse(player, villager, "greeting", at);
					given = at >= 0;
					PandoricalApi.dialogs().close(player);
				}
				check(given, "bread was never offered to somebody grieving");
				check(met(player, who[0]), "having talked, they had not met");
				Pit dig = Quests.take(player, new Pit(who[0], player.blockPosition()));
				pit[0] = dig.getObjective();
				check(pit[0].endsWith("begun"), "taking it on did not begin it");
				Quests.take(player, new Whim(UUID.randomUUID(), player.blockPosition()));
				QuestCompletionMailSystem.scheduleCreationAftermathLetter(player, "Ro", who[0], "The roof has not leaked since.");
			});
			save = world.getWorldSave();
		}
		context.waitTicks(10);

		try (TestSingleplayerContext again = save.open()) {
			again.getConnection().waitForChunksRender();
			again.getServer().runOnServer(server -> {
				ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
				List<String> wrong = new ArrayList<>();
				note(wrong, met(player, who[0]), "after a restart they had never met");
				note(wrong, VillagerMemory.hasMemory(who[0], VillagerMemory.MemoryType.GOLEM_LOST), "after a restart the golem was forgotten");
				note(wrong, VillagerMemory.hasMemory(who[0], VillagerMemory.MemoryType.CARETAKING_RECEIVED), "after a restart the bread was forgotten");
				note(wrong, letters(player).equals(List.of("The roof has not leaked since.")), "a letter on its way before a restart came to " + letters(player));
				Villager villager = (Villager) player.level().getEntity(who[0]);
				List<String> carried = ActiveQuestManager.getActiveQuests(player).stream().map(VillagerQuest::getObjective).toList();
				note(wrong, carried.equals(List.of(pit[0])), "carried " + pit[0] + " and one that cannot be kept, and came back with " + carried);
				for (VillagerQuest left : List.copyOf(ActiveQuestManager.getActiveQuests(player))) ActiveQuestManager.abandonByPlayer(player, left);
				boolean offered = false;
				for (int i = 0; i < 40; i++) {
					offered |= open(player, villager).contains("caretaking_gift");
					PandoricalApi.dialogs().close(player);
				}
				note(wrong, !offered, "given bread, and offered more after a restart on the same day");
				check(wrong.isEmpty(), String.join("; ", wrong));
			});
		}
		context.waitTicks(10);

		Smoke.run(context, "village-quests-justfatlard", session -> {
			Hamlet hamlet = Hamlet.build(session);
			Map<UUID, Map<UUID, Long>> stays = field(null, BehaviorReputationTracker.class, "OVERNIGHT_STAYS");
			UUID player = hamlet.ask(() -> session.player().getUUID());
			for (int hour : new int[]{6000, 15000}) {
				hamlet.clock(9 * DAY + hour);
				session.onServer(server -> {
					stays.clear();
					BehaviorReputationTracker.processOvernightStays(server);
					check(stays.containsKey(player) == (hour == 15000), "at " + hour + " by the sky, a night in the village was " + stays);
				});
			}
		});
		System.out.println("[village-quests test] PASSED VillagersRemember");
	}

	private static void note(List<String> wrong, boolean holds, String otherwise) {
		if (!holds) wrong.add(otherwise);
	}

	private static List<String> letters(ServerPlayer player) {
		Map<UUID, List<Object>> waiting = field(null, QuestCompletionMailSystem.class, "PENDING_LETTERS");
		return waiting.getOrDefault(player.getUUID(), List.of()).stream()
			.map(letter -> VillagersRemember.<String>field(letter, letter.getClass(), "overrideContent")).toList();
	}

	private static boolean met(ServerPlayer player, UUID villager) {
		Map<UUID, Set<UUID>> met = field(VillageQuests.getDialogueManager(), DialogueManager.class, "metVillagers");
		return met.getOrDefault(player.getUUID(), Set.of()).contains(villager);
	}

	private static List<String> open(ServerPlayer player, Villager villager) {
		VillageQuests.getDialogueManager().openDialogue(player, villager);
		Map<UUID, List<String>> actions = field(VillageQuests.getDialogueManager(), DialogueManager.class, "responseActionIds");
		return List.copyOf(actions.getOrDefault(player.getUUID(), List.of()));
	}

	@SuppressWarnings("unchecked")
	private static <T> T field(Object of, Class<?> in, String name) {
		try {
			Field field = in.getDeclaredField(name);
			field.setAccessible(true);
			return (T) field.get(of);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}
}
