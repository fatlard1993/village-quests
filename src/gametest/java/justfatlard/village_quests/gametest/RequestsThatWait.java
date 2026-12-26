package justfatlard.village_quests.gametest;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.api.QuestRegistry;
import justfatlard.village_quests.manager.ActiveQuestManager;
import justfatlard.village_quests.quest.VillagerQuest;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/**
 * A request from another mod: made knowing which player is asking, waiting as long as it says it
 * will, and, when its mod keeps it, not counted as lapsed at a stop and put back once after. One
 * that cannot be written down is what a stop still ends.
 */
public final class RequestsThatWait implements FabricClientGameTest {
	private static final long HOUR = 60L * 60L * 1000L;
	private static final Random ALWAYS = new Random() {
		@Override
		public float nextFloat() {
			return 0F;
		}
	};

	private static class Request extends VillagerQuest {
		private final boolean patient;

		Request(String from, boolean patient) {
			super(QuestType.FETCH, from, UUID.randomUUID(), 0);
			this.patient = patient;
		}

		@Override
		public String getDescription() { return "Bring me something."; }

		@Override
		public String getObjective() { return "Bring " + requesterName + " something"; }

		@Override
		public boolean checkCompletion(ServerPlayer player) { return false; }

		@Override
		public void onComplete(ServerPlayer player) {}

		@Override
		public long patienceMs() { return patient ? 24 * HOUR : super.patienceMs(); }

		@Override
		public boolean keptByItsMod() { return patient; }
	}

	private static final class Unwritten extends Request {
		private final Runnable held = () -> {};

		Unwritten(String from) {
			super(from, false);
		}
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "village-quests-justfatlard", session -> {
			session.onServer(server -> {
				ServerPlayer player = session.player();
				clear(player);

				Request ordinary = new Request("Ordinary", false);
				Request patient = new Request("Patient", true);
				check(ActiveQuestManager.acceptQuest(player, ordinary, null) && ActiveQuestManager.acceptQuest(player, patient, null),
					"the requests were not taken on");
				ordinary.setAcceptedAtMs(System.currentTimeMillis() - HOUR);
				patient.setAcceptedAtMs(System.currentTimeMillis() - HOUR);
				ActiveQuestManager.decayStale(player);
				check(ActiveQuestManager.getActiveQuests(player).equals(List.of(patient)),
					"an hour on, the slate should hold only the patient request: " + names(player));

				check(!QuestRegistry.resume(player, patient), "a request still on the slate was put back a second time");
				ActiveQuestManager.saveInterruptedQuests(server);
				check(!lapsed(server).contains("Patient"), "a request its mod keeps was counted as lapsed at a stop: " + lapsed(server));
				check(ActiveQuestManager.getActiveQuests(player).isEmpty(), "a stop left quests on the slate");
				check(QuestRegistry.resume(player, patient), "a kept request did not go back on the slate");

				check(ActiveQuestManager.acceptQuest(player, new Unwritten("Unwritten"), null), "the request that cannot be written down was not taken on");
				ActiveQuestManager.saveInterruptedQuests(server);
				check(lapsed(server).contains("Unwritten"), "a quest that cannot be written down was not counted as lapsed at a stop: " + lapsed(server));
				clear(player);

				UUID[] asked = new UUID[1];
				QuestRegistry.registerProfessionQuestFor("mason", (villager, name, reputation, random, playerId) -> {
					asked[0] = playerId;
					return null;
				});
				Villager mason = EntityTypes.VILLAGER.create(server.overworld(), EntitySpawnReason.COMMAND);
				Holder<VillagerProfession> profession = BuiltInRegistries.VILLAGER_PROFESSION.getOrThrow(VillagerProfession.MASON);
				mason.setVillagerData(mason.getVillagerData().withProfession(profession));
				QuestRegistry.tryGenerateQuest(mason, "Ro", 0, ALWAYS, player.getUUID());
				check(player.getUUID().equals(asked[0]), "the generator was not told who is asking: " + asked[0]);
			});
			System.out.println("[village-quests test] a request waits as long as it says, is kept across a stop by its mod, and is made for one player");
		});
		System.out.println("[village-quests test] PASSED RequestsThatWait");
	}

	private static void clear(ServerPlayer player) {
		for (VillagerQuest left : List.copyOf(ActiveQuestManager.getActiveQuests(player))) ActiveQuestManager.abandonByPlayer(player, left);
	}

	private static List<String> names(ServerPlayer player) {
		return ActiveQuestManager.getActiveQuests(player).stream().map(VillagerQuest::getRequesterName).toList();
	}

	/** What the world is keeping of the quests a stop cut short. */
	private static String lapsed(MinecraftServer server) {
		try {
			var type = ActiveQuestManager.class.getDeclaredField("INTERRUPTED_STATE_TYPE");
			type.setAccessible(true);
			Object state = server.overworld().getDataStorage().computeIfAbsent(
				(net.minecraft.world.level.saveddata.SavedDataType<?>) type.get(null));
			Method write = state.getClass().getDeclaredMethod("writeNbt", net.minecraft.nbt.CompoundTag.class,
				net.minecraft.core.HolderLookup.Provider.class);
			write.setAccessible(true);
			return write.invoke(state, new net.minecraft.nbt.CompoundTag(), null).toString();
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("cannot read the interrupted quests", e);
		}
	}

	private static void check(boolean condition, String message) {
		if (!condition) throw new AssertionError(message);
	}
}
