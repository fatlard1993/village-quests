package justfatlard.village_quests.gametest;

import justfatlard.village_quests.util.Skies;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.MinecraftServer;
import net.minecraft.core.BlockPos;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.protocol.ScreenActionC2S;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.manager.ActiveQuestManager;
import justfatlard.village_quests.quest.DeliverHayQuest;
import justfatlard.village_quests.quest.DialogueQuest;
import justfatlard.village_quests.quest.FetchItemQuest;
import justfatlard.village_quests.quest.MisnomerQuest;
import justfatlard.village_quests.quest.RedirectQuest;
import justfatlard.village_quests.quest.VillagerQuest;
import justfatlard.village_quests.reputation.InteractionLimiter;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Whoever a quest is for takes it when clicked, though they have talked enough for today and are
 * waiting on something of their own: a message, a neighbour's recommendation, and hay, which the
 * one who asked for it to be carried will not take. A misnamed quest can be handed over too.
 */
public final class HandingOver implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "village-quests-justfatlard", session -> {
			Villager[] both = new Villager[2];
			session.onServer(server -> {
				clear(session.player());
				both[0] = villager(session.player(), 2);
				both[1] = villager(session.player(), -2);
				InteractionLimiter.recordUsed(session.player().getUUID(), both[1].getUUID(), "work");
			});
			Villager giver = both[0];
			Villager target = both[1];

			DialogueQuest message = take(session, new DialogueQuest("Asker", giver.getUUID(), DialogueQuest.DialogueType.DELIVER_MESSAGE,
				"Target", target.getUUID(), "the seeds are ready", "They have been patient.", 3));
			session.onServer(server -> {
				check(message.whereabouts(session.player()).equals("Target" + seenAt(target)), "the book did not say where to find the one a message is for: " + message.whereabouts(session.player()));
			});
			session.onServer(server -> session.player().getInventory().clearContent());
			click(session, giver);
			waitFor(session, () -> ask(session, message::hasDeliveryItem), "a lost message was not written again by the one who sent it");
			take(session, new FetchItemQuest("Target", target.getUUID(), Items.DIAMOND, 5, 3));
			click(session, target);
			answer(session, 0);
			waitFor(session, message::isMessageDelivered, "the one a message was for did not take it");
			session.onServer(server -> check(message.whereabouts(session.player()).equals("Asker" + seenAt(giver)), "with the reply in hand, the book did not say where to take it"));
			session.onServer(server -> session.player().getInventory().clearContent());
			click(session, target);
			waitFor(session, () -> ask(session, message::hasReply), "a lost reply was not written again by the one who wrote it");
			click(session, giver);
			answer(session, 0);
			waitFor(session, () -> !carrying(session, message), "the reply brought back did not finish the message");
			session.onServer(server -> clear(session.player()));

			RedirectQuest sent = take(session, new RedirectQuest("Asker", giver.getUUID(), "Target", target.getUUID()));
			click(session, target);
			session.onServer(server -> check(ActiveQuestManager.hasBusinessWith(session.player(), target.getUUID()), "the one recommended forgot why the player came"));
			session.onServer(server -> clear(session.player()));
			check(sent.sendsTo().equals(target.getUUID()), "a recommendation lost who it was for");
			session.onServer(server -> {
				for (int i = 0; i < 40; i++) {
					VillagerQuest work = VillagerQuest.generateOwnWork(target, "Target", 0, ThreadLocalRandom.current(), "plains", session.player().getUUID());
					check(work != null && !(work instanceof RedirectQuest), "the one recommended had " + (work == null ? "no work" : "only somebody else to recommend"));
				}
			});

			DeliverHayQuest hay = take(session, new DeliverHayQuest("Asker", giver.getUUID(), "Target", target.getUUID(), 2));
			session.onServer(server -> {
				server.setWeatherParameters(24000, 0, false, false);
				check(session.player().getInventory().countItem(Items.HAY_BLOCK) == 2, "the hay to deliver was not handed over");
				session.player().getInventory().add(new ItemStack(Items.HAY_BLOCK, 1));
				check(!hay.canHandInTo(session.player(), giver.getUUID()), "the one who asked would take a neighbour's hay");
			});
			click(session, target);
			answer(session, 0);
			waitFor(session, () -> !carrying(session, hay), "the one the hay was for did not take it");
			check(ask(session, player -> player.getInventory().countItem(Items.HAY_BLOCK)) == 1, "the wrong amount of hay was taken");
			session.onServer(server -> clear(session.player()));

			session.onServer(server -> {
				ServerLevel level = session.player().level();
				BlockPos here = session.player().blockPosition();
				server.setWeatherParameters(0, 24000, true, false);
				rainsIn(server, level, here, "plains", true, true);
				rainsIn(server, level, here, "desert", false, false);
				rainsIn(server, level, here, "snowy_plains", false, true);
				rainsIn(server, level, here, "plains", true, true);
				server.setWeatherParameters(24000, 0, false, false);
			});

			MisnomerQuest dust = take(session, new MisnomerQuest("Asker", giver.getUUID(), MisnomerQuest.MisnomerType.SUBSTANCE,
				"glowstone dust", new ItemStack(Items.GLOWSTONE_DUST, 4)));
			session.onServer(server -> session.player().getInventory().add(new ItemStack(Items.GLOWSTONE_DUST, 4)));
			click(session, giver);
			answer(session, 0);
			waitFor(session, () -> !carrying(session, dust), "a misnamed quest could not be handed over");

			UUID cured = UUID.randomUUID();
			DialogueQuest later = new DialogueQuest("Asker", giver.getUUID(), DialogueQuest.DialogueType.DELIVER_NEWS,
				"Target", target.getUUID(), "news", "They should know.", 3);
			later.migrateVillager(target.getUUID(), cured);
			check(cured.equals(later.sendsTo()), "a cured villager was no longer the one a message was for");

			session.onServer(server -> {
				clear(session.player());
				giver.discard();
				target.discard();
			});
			System.out.println("[village-quests test] a message, hay and a misnamed quest were each taken by the one they were for");
		});
		System.out.println("[village-quests test] PASSED HandingOver");
	}

	private static Villager villager(ServerPlayer player, int east) {
		Villager villager = EntityTypes.VILLAGER.create(player.level(), EntitySpawnReason.COMMAND);
		villager.snapTo(player.getX() + east, player.getY(), player.getZ(), 0F, 0F);
		villager.setNoAi(true);
		player.level().addFreshEntity(villager);
		return villager;
	}

	private static void clear(ServerPlayer player) {
		PandoricalApi.dialogs().close(player);
		for (VillagerQuest left : List.copyOf(ActiveQuestManager.getActiveQuests(player))) ActiveQuestManager.abandonQuest(player, left, (Village) null);
		player.getInventory().clearContent();
	}

	private static <T extends VillagerQuest> T take(Smoke.Session session, T quest) {
		session.onServer(server -> check(ActiveQuestManager.acceptQuest(session.player(), quest, null), "a quest was not taken on"));
		return quest;
	}

	/** Clicks as a player does, past the half second in which a second click is ignored. */
	private static void click(Smoke.Session session, Villager villager) {
		session.onServer(server -> PandoricalApi.dialogs().close(session.player()));
		waitFor(session, () -> {
			session.onServer(server -> UseEntityCallback.EVENT.invoker()
				.interact(session.player(), session.player().level(), InteractionHand.MAIN_HAND, villager, null));
			return screen(session) != null;
		}, "clicking a villager opened nothing");
	}

	private static void answer(Smoke.Session session, int index) {
		String open = screen(session);
		session.onServer(server -> PandoricalApi.screensImpl().handleAction(session.player(), new ScreenActionC2S(open, "answer:" + index, "click", Map.of())));
	}

	private static String screen(Smoke.Session session) {
		return ask(session, player -> PandoricalApi.screensImpl().openScreenId(player.getUUID()));
	}

	private static boolean carrying(Smoke.Session session, VillagerQuest quest) {
		return ask(session, player -> ActiveQuestManager.getActiveQuests(player).contains(quest));
	}

	@SuppressWarnings("unchecked")
	private static <T> T ask(Smoke.Session session, Function<ServerPlayer, T> question) {
		Object[] said = new Object[1];
		session.onServer(server -> said[0] = question.apply(session.player()));
		return (T) said[0];
	}

	private static void waitFor(Smoke.Session session, BooleanSupplier condition, String otherwise) {
		for (int i = 0; i < 40; i++) {
			if (condition.getAsBoolean()) return;
			session.waitTicks(5);
		}
		throw new AssertionError(otherwise);
	}

	private static String seenAt(Villager who) {
		BlockPos at = who.blockPosition();
		return " was last seen at x " + at.getX() + ", y " + at.getY() + ", z " + at.getZ();
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}

	/** The same rainy day, in another country. */
	private static void rainsIn(MinecraftServer server, ServerLevel level, BlockPos here, String biome, boolean rain, boolean wet) {
		String box = (here.getX() - 6) + " " + Math.max(level.getMinY(), here.getY() - 6) + " " + (here.getZ() - 6) + " " + (here.getX() + 6) + " " + (here.getY() + 6) + " " + (here.getZ() + 6);
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "fillbiome " + box + " minecraft:" + biome);
		check(Skies.canRain(level, here) == rain, "whether it can rain in " + biome + " was wrong");
		check(!level.isRaining() || Skies.isWet(level, here) == wet, "whether anything falls in " + biome + " was wrong");
	}
}
