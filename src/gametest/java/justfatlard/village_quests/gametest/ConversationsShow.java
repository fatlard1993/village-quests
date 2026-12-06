package justfatlard.village_quests.gametest;

import java.util.Map;

import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.protocol.ScreenActionC2S;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.manager.DialogueStateManager;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * A villager's conversation on Pandorical's shared dialog screen: it opens with the villager's name as
 * its title, walking away from it ends the conversation, and a response pressed is taken, the screen
 * closing or giving way to the villager's answer.
 */
public final class ConversationsShow implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "village-quests-justfatlard", session -> {
			Villager[] villager = new Villager[1];
			session.onServer(server -> {
				ServerPlayer player = session.player();
				ServerLevel level = player.level();
				villager[0] = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
				check(villager[0] != null, "no villager");
				villager[0].snapTo(player.getX() + 2, player.getY(), player.getZ(), 90F, 0F);
				villager[0].setNoAi(true);
				level.addFreshEntity(villager[0]);
			});
			session.waitTicks(5);

			session.onServer(server -> VillageQuests.getDialogueManager().openDialogue(session.player(), villager[0]));
			session.waitTicks(5);
			String first = screen(session);
			check(first != null && first.startsWith("pandorical_dialog:"), "the conversation did not open on the shared dialog: " + first);
			session.onServer(server -> check(DialogueStateManager.isInDialogue(villager[0]), "the villager is not in a conversation"));

			session.onServer(server -> PandoricalApi.dialogs().close(session.player()));
			session.waitTicks(3);
			check(screen(session) == null, "walking away left the screen open");
			session.onServer(server -> check(!DialogueStateManager.isInDialogue(villager[0]), "walking away did not end the conversation"));

			session.onServer(server -> VillageQuests.getDialogueManager().openDialogue(session.player(), villager[0]));
			session.waitTicks(5);
			String second = screen(session);
			check(second != null && second.startsWith("pandorical_dialog:"), "the conversation did not open again: " + second);
			session.onServer(server -> PandoricalApi.screensImpl().handleAction(session.player(), new ScreenActionC2S(second, "answer:0", "click", Map.of())));
			session.waitTicks(5);
			check(!second.equals(screen(session)), "a response pressed was not taken: the same dialog is still showing");
			session.onServer(server -> {
				PandoricalApi.dialogs().close(session.player());
				villager[0].discard();
			});
			System.out.println("[village-quests test] a conversation opened on the shared dialog, ended on walking away, and took a response");
		});
		System.out.println("[village-quests test] PASSED ConversationsShow");
	}

	private static String screen(Smoke.Session session) {
		String[] id = new String[1];
		session.onServer(server -> id[0] = PandoricalApi.screensImpl().openScreenId(session.player().getUUID()));
		return id[0];
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
