package justfatlard.village_quests.gametest;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.manager.ActiveQuestManager;
import justfatlard.village_quests.quest.VillagerQuest;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/**
 * Trouble a villager describes arrives when the player takes it on, on the ground, armed and able to stand the
 * sun; it is over when it is dealt with, and not when it is only out of sight. Then the holidays, as worded.
 */
public final class TroubleOnceAccepted implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "village-quests-justfatlard", session -> {
			session.onServer(server -> {
				ServerPlayer player = session.player();
				ServerLevel level = player.level();
				BlockPos bell = player.blockPosition();
				List<String> wrong = new ArrayList<>();
				server.setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);

				// A roof over most of the village, to be spawned under or beside, never on.
				for (BlockPos pos : BlockPos.betweenClosed(bell.offset(-26, 4, -26), bell.offset(26, 4, 12))) {
					level.setBlock(pos, Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				}

				for (String[] trouble : new String[][]{{"ZombieVillagerQuest", "Maren"}, {"JockeyHarassmentQuest"}, {"RavagerLooseQuest"}}) {
					Set<UUID> before = mobs(level, bell);
					VillagerQuest quest = Quests.make(trouble[0], trouble.length > 1 ? new Object[]{bell, trouble[1]} : new Object[]{bell});
					if (!mobs(level, bell).equals(before)) wrong.add(trouble[0] + ": there before it was taken on");
					Quests.take(player, quest);
					Set<UUID> came = mobs(level, bell);
					came.removeAll(before);
					if (came.isEmpty()) wrong.add(trouble[0] + ": nothing came");
					for (UUID id : came) {
						Mob mob = (Mob) level.getEntity(id);
						if (mob.blockPosition().getY() > bell.getY() + 3) wrong.add(trouble[0] + ": came down on the roof");
						if (mob.is(net.minecraft.tags.EntityTypeTags.BURN_IN_DAYLIGHT) && mob.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) {
							wrong.add(trouble[0] + ": bareheaded in the sun");
						}
						if (mob.getType() == EntityTypes.SKELETON && !mob.getMainHandItem().is(Items.BOW)) wrong.add(trouble[0] + ": unarmed");
					}
					if (quest.checkCompletion(player)) wrong.add(trouble[0] + ": over before it began");
					List<Mob> left = came.stream().map(id -> (Mob) level.getEntity(id)).toList();
					Mob away = left.stream().filter(m -> m.getType() != EntityTypes.SPIDER).findFirst().orElseThrow();
					// Gone from the world without dying, as in a chunk nobody is near.
					away.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
					for (Mob mob : left) if (mob != away) mob.kill(level);
					if (quest.checkCompletion(player)) wrong.add(trouble[0] + ": over while one was only out of sight");
					ActiveQuestManager.onGone(server, away.getUUID());
					ActiveQuestManager.watchCarried(player);
					if (!quest.checkCompletion(player)) wrong.add(trouble[0] + ": dealt with, and not noticed");
					if (!quest.getObjective().startsWith("That's dealt with")) wrong.add(trouble[0] + ": still asks for " + quest.getObjective());
					ActiveQuestManager.abandonByPlayer(player, quest);
				}

				holidays(server, player, bell, wrong);
				if (!wrong.isEmpty()) throw new AssertionError(String.join("; ", wrong));
			});
			System.out.println("[village-quests test] PASSED TroubleOnceAccepted");
		});
	}

	private static void holidays(net.minecraft.server.MinecraftServer server, ServerPlayer player, BlockPos bell, List<String> wrong) {
		ServerLevel level = player.level();
		Villager asker = villager(level, bell.offset(20, 0, 20));
		Villager other = villager(level, bell.offset(24, 0, 24));

		LivingEntity cat = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
		cat.snapTo(bell.getX() + 25, bell.getY(), bell.getZ(), 0F, 0F);
		Supplier<UUID> comes = () -> {
			level.addFreshEntity(cat);
			return cat.getUUID();
		};
		VillagerQuest seen = Quests.take(player, Quests.make("HolidayQuest$BlackCatQuest", comes, bell));
		ActiveQuestManager.watchCarried(player);
		if (seen.checkCompletion(player)) wrong.add("the cat was found from across the village");
		cat.snapTo(player.getX() + 2, player.getY(), player.getZ(), 0F, 0F);
		ActiveQuestManager.watchCarried(player);
		cat.snapTo(bell.getX() + 25, bell.getY(), bell.getZ(), 0F, 0F);
		if (!seen.checkCompletion(player)) wrong.add("having found the cat was forgotten");
		ActiveQuestManager.abandonByPlayer(player, seen);

		VillagerQuest scare = Quests.take(player, Quests.from(asker.getUUID(), "HolidayQuest$ScareQuest"));
		player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN));
		beside(player, asker);
		if (scare.checkCompletion(player)) wrong.add("the one who asked for the scare was the one scared");
		beside(player, other);
		if (!scare.checkCompletion(player)) wrong.add("a pumpkin worn on the head scared nobody");
		player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
		ActiveQuestManager.abandonByPlayer(player, scare);

		VillagerQuest arbor = Quests.take(player, Quests.make("HolidayQuest$ArborDayQuest", bell));
		for (int i = 0; i < 63; i++) ActiveQuestManager.onPlaced(player, bell.offset(i, 0, 1), Blocks.OAK_SAPLING.defaultBlockState());
		ActiveQuestManager.onPlaced(player, bell.offset(0, 0, 1), Blocks.OAK_SAPLING.defaultBlockState());
		if (arbor.checkCompletion(player)) wrong.add("one spot planted twice counted twice");
		ActiveQuestManager.onPlaced(player, bell.offset(0, 0, 3), Blocks.POPLAR_SAPLING.defaultBlockState());
		if (!arbor.checkCompletion(player)) wrong.add("64 saplings were not a stack");
		ActiveQuestManager.abandonByPlayer(player, arbor);

		VillagerQuest fire = Quests.take(player, Quests.make("HolidayQuest$WarmTheStrangerQuest", bell));
		ActiveQuestManager.onPlaced(player, bell.offset(10, 0, 0), Blocks.CAMPFIRE.defaultBlockState());
		if (fire.checkCompletion(player)) wrong.add("a fire by the bell passed for one at the edge of the village");
		ActiveQuestManager.onPlaced(player, bell.offset(31, 0, 3), Blocks.CAMPFIRE.defaultBlockState());
		if (!fire.checkCompletion(player)) wrong.add("the fire at the edge of the village was not seen");
		ActiveQuestManager.abandonByPlayer(player, fire);

		Item hoe = Items.DIAMOND_HOE;
		VillagerQuest gift = Quests.take(player, Quests.make("HolidayQuest$SecretGiftQuest", "Other", other.getUUID(), hoe, "A Good Hoe"));
		int slot = player.getInventory().findSlotMatchingItem(player.getInventory().getNonEquipmentItems().stream().filter(s -> s.is(hoe)).findFirst().orElseThrow());
		ItemStack wrapped = player.getInventory().removeItem(slot, 1);
		ActiveQuestManager.watchCarried(player);
		if (gift.checkCompletion(player)) wrong.add("the gift was lost, and counted as given");
		level.addFreshEntity(new ItemEntity(level, other.getX() + 2, other.getY(), other.getZ(), wrapped));
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set 14000");
		ActiveQuestManager.watchCarried(player);
		if (!gift.checkCompletion(player)) wrong.add("the gift left beside them at night was not found");
		ActiveQuestManager.abandonByPlayer(player, gift);
	}

	private static void beside(ServerPlayer player, Villager villager) {
		var from = player.position();
		player.setPosRaw(villager.getX() + 1, villager.getY(), villager.getZ());
		ActiveQuestManager.watchCarried(player);
		player.setPosRaw(from.x, from.y, from.z);
	}

	private static Villager villager(ServerLevel level, BlockPos at) {
		Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
		villager.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0F, 0F);
		villager.setNoAi(true);
		level.addFreshEntity(villager);
		return villager;
	}

	private static Set<UUID> mobs(ServerLevel level, BlockPos bell) {
		Set<UUID> found = new HashSet<>();
		for (Mob mob : level.getEntitiesOfClass(Mob.class, new AABB(bell).inflate(40))) found.add(mob.getUUID());
		return found;
	}
}
