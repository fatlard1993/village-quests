package justfatlard.village_quests.gametest;

import static justfatlard.village_quests.gametest.Hamlet.DAY;
import static justfatlard.village_quests.gametest.Hamlet.check;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.protocol.ScreenActionC2S;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.manager.ActiveQuestManager;
import justfatlard.village_quests.manager.DialogueManager;
import justfatlard.village_quests.quest.VillagerMemory;
import justfatlard.village_quests.quest.VillagerQuest;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * A villager is offered something from your pack in one way at a time, and not again on a day you gave
 * them something; and whoever gives you work says all of what it is on their own screen, with only a
 * word above the hotbar about the quest book.
 */
public final class OnceADayAndNoted implements FabricClientGameTest {
	private static final int TALKS = 60;
	private static final String WORK = "Put up a fence around the whole of the lower field, leave a gap by the well wide enough for a cart, "
		+ "hang a gate in it, and set a lantern on every post that has a path going past it, so nobody walks into the ditch after dark. "
		+ "Then clear the reeds away from the bridge, and see that the old planks on it are swapped for new ones before the market.";

	private static final class Fence extends VillagerQuest {
		Fence(UUID asker) {
			super(QuestType.FETCH, "Ro", asker, 0);
		}

		@Override
		public String getDescription() { return "The lower field needs seeing to."; }

		@Override
		public String getObjective() { return WORK; }

		@Override
		public boolean checkCompletion(ServerPlayer player) { return false; }

		@Override
		public void onComplete(ServerPlayer player) {}
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "village-quests-justfatlard", session -> {
			Hamlet hamlet = Hamlet.build(session);
			Villager grieving = hamlet.grown.get(0), ordinary = hamlet.grown.get(1), asker = hamlet.grown.get(2);
			session.onServer(server -> {
				for (VillagerQuest left : List.copyOf(ActiveQuestManager.getActiveQuests(session.player()))) ActiveQuestManager.abandonByPlayer(session.player(), left);
				session.player().getInventory().clearContent();
				session.player().getInventory().add(new ItemStack(Items.BREAD, 64));
				session.player().getInventory().add(new ItemStack(Items.POPPY, 64));
				VillagerMemory.recordMemory(grieving.getUUID(), VillagerMemory.MemoryType.GOLEM_LOST);
			});
			givenOnce(hamlet, grieving, 10);
			givenOnce(hamlet, ordinary, 60);
			toldOnTheirScreen(context, hamlet, asker);
			System.out.println("[village-quests test] one offer at a time and one gift a day; the work told on the giver's screen, the quest book named above the hotbar");
		});
		System.out.println("[village-quests test] PASSED OnceADayAndNoted");
	}

	/** Waits for a day with an offer, takes it up, and talks on until night: nothing more is offered until another day. */
	private static void givenOnce(Hamlet hamlet, Villager villager, int days) {
		// Meeting them for the first time offers nothing.
		talks(hamlet, villager, 2);
		long day = hamlet.now() / DAY + 1, end = day + days;
		for (; day < end; day++) {
			hamlet.clock(day * DAY + 3000);
			if (talks(hamlet, villager, TALKS) > 0) break;
		}
		check(day < end, "nothing was offered in " + days + " days");
		boolean given = false;
		for (int i = 0; i < 400 && !given; i++) {
			given = hamlet.ask(() -> {
				ServerPlayer player = hamlet.session.player();
				List<String> actions = open(player, villager);
				int at = Math.max(actions.indexOf("gift_item"), actions.indexOf("caretaking_gift"));
				if (at < 0) {
					PandoricalApi.dialogs().close(player);
					return false;
				}
				int had = carried(player);
				VillageQuests.getDialogueManager().handleResponse(player, villager, "greeting", at);
				PandoricalApi.dialogs().close(player);
				check(carried(player) == had - 1, "the offer was taken up and nothing was given");
				return true;
			});
		}
		check(given, "an offer made earlier in the day was gone when it was taken up");
		int more = talks(hamlet, villager, TALKS);
		check(more == 0, "given something today, and offered more in " + more + " of " + TALKS + " talks");
		hamlet.clock(day * DAY + 12000);
		more = talks(hamlet, villager, TALKS);
		check(more == 0, "given something this morning, and offered more by evening in " + more + " of " + TALKS + " talks");
	}

	/** How many of these talks offered the villager something. */
	private static int talks(Hamlet hamlet, Villager villager, int times) {
		return hamlet.ask(() -> {
			ServerPlayer player = hamlet.session.player();
			int offers = 0;
			for (int i = 0; i < times; i++) {
				List<String> actions = open(player, villager);
				boolean gift = actions.contains("gift_item"), care = actions.contains("caretaking_gift");
				check(!(gift && care), "two offers on one screen");
				if (gift || care) offers++;
				PandoricalApi.dialogs().close(player);
			}
			return offers;
		});
	}

	private static int carried(ServerPlayer player) {
		return player.getInventory().countItem(Items.BREAD) + player.getInventory().countItem(Items.POPPY);
	}

	private static List<String> open(ServerPlayer player, Villager villager) {
		VillageQuests.getDialogueManager().openDialogue(player, villager);
		List<String> actions = OnceADayAndNoted.<Map<UUID, List<String>>>field(VillageQuests.getDialogueManager(), DialogueManager.class, "responseActionIds").get(player.getUUID());
		return actions == null ? List.of() : List.copyOf(actions);
	}

	private static void toldOnTheirScreen(ClientGameTestContext context, Hamlet hamlet, Villager asker) {
		hamlet.session.onServer(server -> {
			ServerPlayer player = hamlet.session.player();
			PandoricalApi.dialogs().close(player);
			DialogueManager talk = VillageQuests.getDialogueManager();
			OnceADayAndNoted.<Map<UUID, VillagerQuest>>field(talk, DialogueManager.class, "pendingWorkQuests").put(player.getUUID(), new Fence(asker.getUUID()));
			OnceADayAndNoted.<Map<UUID, List<String>>>field(talk, DialogueManager.class, "responseActionIds").put(player.getUUID(), new ArrayList<>(List.of("accept_pending_work")));
			talk.handleResponse(player, asker, "work_offer", 0);
			check(ActiveQuestManager.getQuestFrom(player, asker.getUUID()) != null, "the work was not taken on");
		});
		hamlet.session.waitTicks(5);
		String above = context.computeOnClient(client ->
			OnceADayAndNoted.<Object>field(client.gui.hud, client.gui.hud.getClass(), "overlayMessageString") instanceof Component text ? text.getString() : "");
		check(above.equals("It's noted in your quest book."), "above the hotbar: \"" + above + "\"");

		StringBuilder told = new StringBuilder();
		for (int screens = 0; screens < 6; screens++) {
			String id = hamlet.ask(() -> PandoricalApi.screensImpl().openScreenId(hamlet.session.player().getUUID()));
			if (id == null) break;
			String shown = context.computeOnClient(client -> client.gui.screen() == null ? ""
				: OnceADayAndNoted.<Object>field(client.gui.screen(), client.gui.screen().getClass(), "screenDef").toString());
			told.append(shown).append('\n');
			context.takeScreenshot("quest-told-" + screens);
			hamlet.session.onServer(server -> PandoricalApi.screensImpl().handleAction(hamlet.session.player(), new ScreenActionC2S(id, "answer:0", "click", Map.of())));
			hamlet.session.waitTicks(5);
		}
		check(told.toString().contains(WORK), "the giver never said what the work is: " + told);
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
