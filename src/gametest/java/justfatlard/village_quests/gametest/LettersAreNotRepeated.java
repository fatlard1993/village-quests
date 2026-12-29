package justfatlard.village_quests.gametest;

import static justfatlard.village_quests.gametest.Hamlet.check;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.integration.LetterManners;
import justfatlard.village_quests.integration.MailSystemIntegration;
import justfatlard.village_quests.integration.ReputationMailSystem;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

/**
 * A villager writes uninvited once, not every ten minutes; doesn't miss somebody they have just talked to; and no two letters in
 * a mailbox say the same thing. With Village Mail beside it (-Ptest.addMods) the letters are really sent and read back.
 */
public final class LettersAreNotRepeated implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "village-quests-justfatlard", session -> {
			session.onServer(server -> {
				ServerPlayer player = session.player();
				UUID id = player.getUUID();
				Villager leif = villager(player);
				check(LetterManners.mayWrite(leif, id), "a villager who never wrote may not write");
				LetterManners.wrote(leif, id);
				check(!LetterManners.mayWrite(leif, id), "a villager who has just written may write again");
				check(LetterManners.mayWrite(leif, UUID.randomUUID()), "writing to one player stops them writing to another");

				TagValueOutput saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, server.registryAccess());
				leif.saveWithoutId(saved);
				CompoundTag tag = saved.buildResult();
				Villager reloaded = EntityTypes.VILLAGER.create(player.level(), EntitySpawnReason.LOAD);
				reloaded.load(TagValueInput.create(ProblemReporter.DISCARDING, server.registryAccess(), tag));
				check(!LetterManners.mayWrite(reloaded, id), "a restart set the villager writing again");

				Villager talker = villager(player);
				LetterManners.talked(talker, id);
				check(!LetterManners.mayWrite(talker, id), "a villager misses somebody they have just talked to");

				List<String> held = new ArrayList<>();
				List<String> letters = ReputationMailSystem.lettersFor("fisherman", 200);
				for (int i = 0; i < letters.size(); i++) {
					String next = LetterManners.fresh(letters, held, player.getRandom());
					check(next != null, "ran out of letters with some never sent");
					held.add(next + "\n\nSomebody");
				}
				check(new HashSet<>(held).size() == letters.size(), "a letter was picked twice: " + held);
				check(LetterManners.fresh(letters, held, player.getRandom()) == null, "a letter already in the mailbox was picked again");

				if (MailSystemIntegration.isMailSystemAvailable()) reallySent(server, player);
				else System.out.println("[village-quests test] no Village Mail here: nothing was really sent");
				leif.discard();
				talker.discard();
			});
			System.out.println("[village-quests test] PASSED LettersAreNotRepeated");
		});
	}

	private static void reallySent(MinecraftServer server, ServerPlayer player) {
		int letters = ReputationMailSystem.lettersFor("none", 200).size();
		Villager first = villager(player), second = villager(player);
		check(ReputationMailSystem.writeTo(server, player, first, 200), "somebody with no mailbox was sent nothing at all");
		check(!ReputationMailSystem.writeTo(server, player, second, 200), "letters pile up at the post for somebody with no mailbox");
		first.discard();
		second.discard();
		giveMailbox(server, player);
		int sent = 1;
		for (int i = 0; i < letters + 3; i++) {
			Villager writer = villager(player);
			if (ReputationMailSystem.writeTo(server, player, writer, 200)) sent++;
			check(!ReputationMailSystem.writeTo(server, player, writer, 200), "the same villager wrote twice");
			writer.discard();
		}
		List<MailSystemIntegration.Had> had = MailSystemIntegration.lettersHeldBy(server, player.getUUID());
		check(sent == letters, sent + " letters were sent, of " + letters + " there are to send");
		check(had.size() == sent, sent + " letters were sent and " + had.size() + " are in the mailbox");
		System.out.println("[village-quests test] really sent " + sent + " letters, no two alike");
	}

	private static void giveMailbox(MinecraftServer server, ServerPlayer player) {
		try {
			Class<?> storage = Class.forName("justfatlard.village_mail.mail.PlayerMailStorage");
			storage.getMethod("registerMailbox", UUID.class).invoke(storage.getMethod("get", MinecraftServer.class).invoke(null, server), player.getUUID());
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("could not give the player a mailbox", e);
		}
	}

	private static Villager villager(ServerPlayer player) {
		Villager villager = EntityTypes.VILLAGER.create(player.level(), EntitySpawnReason.COMMAND);
		villager.snapTo(player.getX() + 2, player.getY(), player.getZ(), 0F, 0F);
		villager.setNoAi(true);
		player.level().addFreshEntity(villager);
		return villager;
	}
}
