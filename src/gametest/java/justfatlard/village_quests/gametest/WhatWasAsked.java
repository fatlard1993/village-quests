package justfatlard.village_quests.gametest;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.data.Dialogue;
import justfatlard.village_quests.manager.ActiveQuestManager;
import justfatlard.village_quests.manager.DialogueManager;
import justfatlard.village_quests.quest.MisnomerQuest;
import justfatlard.village_quests.quest.VillagerQuest;
import justfatlard.village_quests.util.InventoryHelper;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;

/**
 * Doing what the villager said, as they said it, finishes the quest: the pearl hung up, the tree planted, any
 * music at all. What is taken in return is what was asked for. And they open with a line that opens something.
 */
public final class WhatWasAsked implements FabricClientGameTest {
	private static final String DEEP = "DeepQuestDialogues$";

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "village-quests-justfatlard", session -> {
			session.onServer(server -> {
				ServerPlayer player = session.player();
				List<String> wrong = new ArrayList<>();
				deep(server, player, wrong);
				taken(player, wrong);
				openers(wrong);
				if (!wrong.isEmpty()) throw new AssertionError(String.join("; ", wrong));
			});
			System.out.println("[village-quests test] PASSED WhatWasAsked");
		});
	}

	private static void deep(MinecraftServer server, ServerPlayer player, List<String> wrong) {
		ServerLevel level = player.level();
		BlockPos at = player.blockPosition();

		VillagerQuest crater = Quests.take(player, Quests.make(DEEP + "CreeperTraumaQuest"));
		player.getInventory().add(new ItemStack(Items.DIRT, 15));
		if (crater.checkCompletion(player)) wrong.add("fifteen dirt did for sixteen");
		player.getInventory().add(new ItemStack(Items.DIRT, 1));
		if (!crater.checkCompletion(player)) wrong.add("sixteen dirt was not enough");
		player.getInventory().clearContent();
		ActiveQuestManager.abandonByPlayer(player, crater);

		VillagerQuest pearl = Quests.take(player, Quests.make(DEEP + "EndCuriosityQuestV2"));
		BlockPos wall = at.offset(6, 1, 0);
		level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
		ItemFrame frame = new ItemFrame(level, wall.west(), Direction.WEST);
		level.addFreshEntity(frame);
		if (pearl.checkCompletion(player)) wrong.add("an empty frame passed for a pearl");
		frame.setItem(new ItemStack(Items.ENDER_PEARL));
		if (!pearl.checkCompletion(player)) wrong.add("the pearl was hung, and not seen the first time back");
		ActiveQuestManager.abandonByPlayer(player, pearl);

		VillagerQuest tree = Quests.take(player, Quests.make(DEEP + "MemorialTreeQuest"));
		if (InventoryHelper.countItem(player.getInventory(), Items.OAK_SAPLING) != 1) wrong.add("no sapling was handed over");
		ActiveQuestManager.onPlaced(player, at.offset(300, 0, 0), Blocks.OAK_SAPLING.defaultBlockState());
		if (tree.checkCompletion(player)) wrong.add("a tree planted far away counted");
		ActiveQuestManager.onPlaced(player, at.offset(3, 0, 5), Blocks.CHERRY_SAPLING.defaultBlockState());
		if (!tree.checkCompletion(player)) wrong.add("the tree was planted, and not noticed");
		ActiveQuestManager.abandonByPlayer(player, tree);

		VillagerQuest music = Quests.take(player, Quests.make(DEEP + "MusicDiscQuestV2"));
		BlockPos box = at.offset(-6, 0, 0);
		level.setBlockAndUpdate(box, Blocks.JUKEBOX.defaultBlockState());
		if (music.checkCompletion(player)) wrong.add("an empty jukebox passed for music");
		((JukeboxBlockEntity) level.getBlockEntity(box)).setTheItem(new ItemStack(Items.MUSIC_DISC_WAIT));
		if (!music.checkCompletion(player)) wrong.add("the jukebox plays, and was not heard");
		ActiveQuestManager.abandonByPlayer(player, music);

		time(server, 6000);
		VillagerQuest sunset = Quests.take(player, Quests.make(DEEP + "SunsetWatchQuest"));
		String[] place = sunset.getObjective().replaceAll(".* x (-?\\d+), z (-?\\d+).*", "$1 $2").split(" ");
		var from = player.position();
		player.setPosRaw(Integer.parseInt(place[0]) + 0.5, from.y, Integer.parseInt(place[1]) + 0.5);
		ActiveQuestManager.watchCarried(player);
		if (sunset.checkCompletion(player)) wrong.add("noon passed for sunset");
		time(server, 12200);
		ActiveQuestManager.watchCarried(player);
		player.setPosRaw(from.x, from.y, from.z);
		time(server, 14500);
		if (!sunset.checkCompletion(player)) wrong.add("the sunset was watched, and forgotten by the time the player was back");
		ActiveQuestManager.abandonByPlayer(player, sunset);

		BlockPos doorway = at.offset(0, 0, -9);
		VillagerQuest door = Quests.take(player, Quests.make("RepairDoorQuest", at, doorway));
		if (door.checkCompletion(player)) wrong.add("the doorway was mended before anybody touched it");
		if (!door.getObjective().contains("about 10 blocks north")) wrong.add("which door was not said: " + door.getObjective());
		level.setBlockAndUpdate(doorway, Blocks.SPRUCE_DOOR.defaultBlockState());
		if (!door.checkCompletion(player)) wrong.add("the new door was not seen");
		ActiveQuestManager.abandonByPlayer(player, door);
	}

	private static void taken(ServerPlayer player, List<String> wrong) {
		player.getInventory().clearContent();
		VillagerQuest disc = Quests.take(player, fetch(Items.MUSIC_DISC_CAT));
		player.getInventory().add(new ItemStack(Items.MUSIC_DISC_WAIT));
		if (!disc.checkCompletion(player)) wrong.add("one music disc was refused for another");
		disc.onComplete(player);
		if (!player.getInventory().isEmpty()) wrong.add("the disc was accepted and not taken");
		ActiveQuestManager.abandonByPlayer(player, disc);

		VillagerQuest fish = Quests.take(player, fetch(Items.TROPICAL_FISH));
		player.getInventory().add(new ItemStack(Items.TROPICAL_FISH_BUCKET));
		if (!fish.checkCompletion(player)) wrong.add("a tropical fish in a bucket was no tropical fish");
		fish.onComplete(player);
		if (InventoryHelper.countItem(player.getInventory(), Items.TROPICAL_FISH_BUCKET) != 0
			|| InventoryHelper.countItem(player.getInventory(), Items.WATER_BUCKET) != 1) wrong.add("the bucket did not come back without its fish");
		ActiveQuestManager.abandonByPlayer(player, fish);

		player.getInventory().clearContent();
		player.getInventory().add(new ItemStack(Items.LEATHER, 40));
		InventoryHelper.takeOnly(player.getInventory(), stack -> stack.is(Items.LEATHER) && stack.getCount() >= 6);
		if (InventoryHelper.countItem(player.getInventory(), Items.LEATHER) != 34) wrong.add("a lesson took the whole stack for six");

		player.getInventory().clearContent();
		MisnomerQuest sword = new MisnomerQuest("Asker", UUID.randomUUID(), MisnomerQuest.MisnomerType.WEAPON_REQUEST, "revenge", new ItemStack(Items.IRON_SWORD));
		ItemStack worn = new ItemStack(Items.IRON_SWORD);
		worn.setDamageValue(20);
		player.getInventory().add(worn);
		if (!sword.canDeliverItem(player)) wrong.add("a used sword was refused without a word");
		player.getInventory().clearContent();
	}

	private static VillagerQuest fetch(net.minecraft.world.item.Item item) {
		return Quests.make("ProfessionFetchQuest", item, 1, 5, "Please.", "nitwit");
	}

	/** Every line drawn over many draws must be able to start a conversation. */
	private static void openers(List<String> wrong) {
		DialogueManager talk = VillageQuests.getDialogueManager();
		UUID player = UUID.randomUUID();
		UUID villager = UUID.randomUUID();
		draws("greeting", () -> talk.getGreetingDialogue(20), talk, id -> id.startsWith("first_encounter_") || id.startsWith("gathering_"), wrong);
		draws("child greeting", () -> talk.getChildGreetingDialogue(20), talk, id -> false, wrong);
		draws("thanks", () -> talk.getQuestCompleteDialogue(20), talk, id -> id.startsWith("emotional_"), wrong);
		draws("night line", () -> talk.getNightSpecialDialogue(60, false, "shepherd", player, villager), talk, id -> id.startsWith("butcher_"), wrong);
	}

	private static void draws(String what, Supplier<Dialogue> draw, DialogueManager talk, Predicate<String> outOfPlace, List<String> wrong) {
		Set<String> heard = new HashSet<>();
		for (int i = 0; i < 2000; i++) {
			Dialogue said = draw.get();
			if (said == null) continue;
			heard.add(said.getId());
			if (!talk.isOpener(said) || outOfPlace.test(said.getId())) {
				wrong.add("a " + what + " answered a question nobody asked: " + said.getId());
				return;
			}
		}
		System.out.println("[village-quests test] " + what + ": " + heard.size() + " different " + heard);
	}

	private static void time(MinecraftServer server, int time) {
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set " + time);
	}
}
