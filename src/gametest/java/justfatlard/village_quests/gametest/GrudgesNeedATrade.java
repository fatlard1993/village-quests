package justfatlard.village_quests.gametest;

import java.util.EnumSet;
import java.util.Random;
import java.util.Set;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.quest.MisnomerQuest;
import justfatlard.village_quests.quest.MisnomerQuest.MisnomerType;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/** Only a villager with a trade asks for a rival's workstation to be broken: never a nitwit or the unemployed. */
public final class GrudgesNeedATrade implements FabricClientGameTest {
	private static final int ROLLS = 5000;

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "village-quests-justfatlard", session -> {
			session.onServer(server -> {
				check(asked(session.player(), VillagerProfession.FARMER).contains(MisnomerType.SABOTAGE), "a farmer never held a grudge");
				for (var idle : java.util.List.of(VillagerProfession.NITWIT, VillagerProfession.NONE)) {
					Set<MisnomerType> asked = asked(session.player(), idle);
					check(asked.contains(MisnomerType.PANIC), idle.identifier() + " asked for nothing");
					check(!asked.contains(MisnomerType.SABOTAGE), idle.identifier() + " wanted a rival's workstation broken");
				}
			});
			System.out.println("[village-quests test] PASSED GrudgesNeedATrade");
		});
	}

	private static Set<MisnomerType> asked(ServerPlayer player, ResourceKey<VillagerProfession> profession) {
		Villager villager = EntityTypes.VILLAGER.create(player.level(), EntitySpawnReason.COMMAND);
		villager.snapTo(player.getX() + 2, player.getY(), player.getZ(), 0F, 0F);
		villager.setNoAi(true);
		villager.setVillagerData(villager.getVillagerData().withProfession(BuiltInRegistries.VILLAGER_PROFESSION.getOrThrow(profession)));
		player.level().addFreshEntity(villager);

		Set<MisnomerType> asked = EnumSet.noneOf(MisnomerType.class);
		Random random = new Random(1);
		for (int i = 0; i < ROLLS; i++) {
			// Forgets the half hour between one misnamed quest and the next.
			MisnomerQuest.onPlayerDisconnect(player.getUUID());
			MisnomerQuest quest = MisnomerQuest.tryGenerate(villager, "Asker", 100, random);
			if (quest != null) asked.add(quest.getMisnomerType());
		}
		MisnomerQuest.onPlayerDisconnect(player.getUUID());
		villager.discard();
		return asked;
	}

	private static void check(boolean ok, String otherwise) {
		if (!ok) throw new AssertionError(otherwise);
	}
}
