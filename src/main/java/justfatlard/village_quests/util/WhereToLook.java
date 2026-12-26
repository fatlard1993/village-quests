package justfatlard.village_quests.util;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Where a thing comes from, in the words a villager would use.
 *
 * <p>A fetch quest that says only "bring me eight of these" is a shopping list,
 * and the five that differed by nothing but the noun played identically. What
 * makes one an errand instead is somewhere to go: the item is the same check
 * underneath, but "the riverbank" and "a fortress" are different afternoons.
 *
 * <p>Deliberately vague. "Caves, below the grass" is a direction, not a
 * waypoint, and finding it is meant to still be yours to do.
 *
 * <p>Items with no entry get no hint, which is correct for anything you make at
 * a bench: there is nowhere to go, and pretending otherwise would be worse than
 * saying nothing.
 */
public final class WhereToLook {
	private WhereToLook() {}

	private static final Map<Item, String> PLACES = new HashMap<>();

	static {
		// Underground
		PLACES.put(Items.IRON_INGOT, "in most caves");
		PLACES.put(Items.COAL, "in hillsides and caves");
		PLACES.put(Items.DIAMOND, "very deep underground, near the bottom of the world");
		PLACES.put(Items.FLINT, "dig gravel, and you'll get some now and then");
		PLACES.put(Items.STONE, "dig into a hillside or a cave");
		PLACES.put(Items.CLAY_BALL, "in shallow water, in rivers and swamps");

		// Animals
		PLACES.put(Items.LEATHER, "from cows");
		PLACES.put(Items.FEATHER, "chickens");
		PLACES.put(Items.RABBIT_HIDE, "from rabbits");
		PLACES.put(Items.STRING, "from spiders at night, or from cobwebs in old mineshafts");
		PLACES.put(Items.SPIDER_EYE, "from spiders, at night");
		PLACES.put(Items.INK_SAC, "from squid, in deep water");
		PLACES.put(Items.TROPICAL_FISH, "in warm oceans. Use a fishing rod or a water bucket");

		// Growing things
		PLACES.put(Items.SWEET_BERRIES, "on berry bushes in the taiga");
		PLACES.put(Items.BAMBOO, "in the jungle");
		PLACES.put(Items.HONEYCOMB, "from a full bee nest, with shears. Light a campfire under it first, so the bees don't sting");
		PLACES.put(Items.HONEY_BOTTLE, "from a full bee nest, with a glass bottle. Light a campfire under it first, so the bees don't sting");
		PLACES.put(Items.WHEAT, "grow it from seeds, or look in the village's fields");
		PLACES.put(Items.HAY_BLOCK, "made from nine wheat");

		// Somewhere worse
		PLACES.put(Items.NETHER_WART, "in the soul sand of a Nether fortress");
		PLACES.put(Items.BLAZE_POWDER, "from blazes, in a Nether fortress");
		PLACES.put(Items.GHAST_TEAR, "from ghasts, in the Nether");
		PLACES.put(Items.BONE_MEAL, "made from bones, which skeletons drop");
	}

	/** Where to go for this, or null when it is something you make rather than find. */
	public static String forItem(Item item) {
		return PLACES.get(item);
	}
}
