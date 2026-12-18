package justfatlard.village_quests.gametest;

import java.util.List;
import java.util.UUID;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.VillageQuestsConfig;
import justfatlard.village_quests.api.QuestGivers;
import justfatlard.village_quests.manager.ActiveQuestManager;
import justfatlard.village_quests.quest.ErrandQuest;
import justfatlard.village_quests.quest.VillagerQuest;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * A quest still being carried is brought back to mind on the action bar every
 * {@code quest_reminder_interval_ticks}, naming who asked, and not at all when that is 0.
 */
public final class QuestReminders implements FabricClientGameTest {
	private static final String GIVER = "Aunt Mae";

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "village-quests-justfatlard", session -> {
			String[] objective = new String[1];
			int before = VillageQuestsConfig.getQuestReminderIntervalTicks();
			try {
				session.onServer(server -> {
					var player = session.player();
					for (VillagerQuest left : List.copyOf(ActiveQuestManager.getActiveQuests(player))) ActiveQuestManager.abandonByPlayer(player, left);
					VillageQuestsConfig.setQuestReminderIntervalTicks(0);
					QuestGivers.Errand visit = new QuestGivers.Errand("visit", QuestGivers.Kind.TALK, ItemStack.EMPTY,
						new QuestGivers.Target(UUID.randomUUID(), "Uncle Bo"), "Go and see your uncle for me.",
						"Thanks for coming.", ItemStack.EMPTY, false);
					ErrandQuest quest = new ErrandQuest(GIVER, UUID.randomUUID(), visit, null, true, 0);
					check(ActiveQuestManager.acceptQuest(player, quest, null), "the quest was not taken on");
					objective[0] = quest.getObjective();
				});

				// Off: the action bar keeps the objective it showed on taking the quest on.
				session.waitTicks(120);
				String quiet = context.computeOnClient(QuestReminders::actionBar);
				check(!isReminder(quiet, objective[0]), "a reminder came with reminders turned off: " + quiet);

				session.onServer(server -> VillageQuestsConfig.setQuestReminderIntervalTicks(20));
				String told = "";
				for (int waited = 0; waited < 300 && !isReminder(told, objective[0]); waited += 5) {
					session.waitTicks(5);
					told = context.computeOnClient(QuestReminders::actionBar);
				}
				check(isReminder(told, objective[0]), "no reminder of the quest came on the action bar: '" + told + "'");
				System.out.println("[village-quests test] a carried quest was brought back to mind: " + told);
			} finally {
				session.onServer(server -> {
					VillageQuestsConfig.setQuestReminderIntervalTicks(before);
					var player = session.player();
					for (VillagerQuest left : List.copyOf(ActiveQuestManager.getActiveQuests(player))) ActiveQuestManager.abandonByPlayer(player, left);
				});
			}
		});
		System.out.println("[village-quests test] PASSED QuestReminders");
	}

	private static boolean isReminder(String text, String objective) {
		return text.contains(GIVER) && !text.equals(objective);
	}

	/** What the action bar says now, or nothing. */
	private static String actionBar(Minecraft client) {
		try {
			java.lang.reflect.Field field = net.minecraft.client.gui.Hud.class.getDeclaredField("overlayMessageString");
			field.setAccessible(true);
			Object message = field.get(client.gui.hud);
			return message == null ? "" : ((Component) message).getString();
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("cannot read the action bar", e);
		}
	}

	private static void check(boolean condition, String message) {
		if (!condition) throw new AssertionError(message);
	}
}
