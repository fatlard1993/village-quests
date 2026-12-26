package justfatlard.village_quests.lore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;

public class LoreRepository {
   private static final Map<String, List<LoreFragment>> PROFESSION_LORE = new HashMap<>();

   private static void initializeLore() {
      addLibrarianLore();
      addClericLore();
      addCartographerLore();
      addSmithLore();
      addFarmerLore();
      addMasonLore();
      addPastoralLore();
      addNitwitLore();
      if (FabricLoader.getInstance().isModLoaded("herobrine")) {
         addHerobrineLore();
      }

      addPlayerDifferenceLore();
      addDimensionLore();
      addPiglinLore();
      addMechanicsLore();
      addChildVillagerLore();
   }

   private static void addLibrarianLore() {
      List<LoreFragment> lore = new ArrayList<>();
      lore.add(
         new LoreFragment(LoreFragment.Topic.ANCIENT_BUILDERS, "librarian")
            .addLayer(-100, "I don't want to talk about old ruins.", false)
            .addLayer(0, "Old ruins are dangerous. Watch out for traps!", false)
            .addLayer(25, "Old ruins are dangerous. There's usually treasure inside, and there are usually monsters too.", false)
            .addLayer(50, "Old ruins are dangerous, but I'd love to see one! I've only read about them.", true)
            .addLayer(100, "Old ruins are dangerous, but they're worth it. My books say that people built them long ago and hid their best things inside.", true)
      );
      lore.add(
         new LoreFragment(LoreFragment.Topic.ENCHANTING, "librarian")
            .addLayer(-50, "Leave my books alone.", false)
            .addLayer(0, "You can put magic on your tools with an enchanting table. You need lapis lazuli for it.", false)
            .addLayer(25, "An enchanting table works better with bookshelves around it. Leave a gap of one block between them.", false)
            .addLayer(75, "An enchanting table works best with 15 bookshelves around it. I counted!", false)
      );
      lore.add(
         new LoreFragment(LoreFragment.Topic.STRONGHOLDS, "librarian")
            .addLayer(0, "There are strongholds deep under the ground. Throw an eye of ender, and it'll fly toward the nearest one.", false)
            .addLayer(50, "There are strongholds deep under the ground. Watch out for silverfish! They hide inside the stone.", false)
            .addLayer(100, "There's a portal in every stronghold, and it goes to the End. You need eyes of ender to open it. Take a good bow with you!", true)
      );
      PROFESSION_LORE.put("librarian", lore);
   }

   private static void addClericLore() {
      List<LoreFragment> lore = new ArrayList<>();
      lore.add(
         new LoreFragment(LoreFragment.Topic.ZOMBIES, "cleric")
            .addLayer(-100, "Shut your door at night.", false)
            .addLayer(0, "Shut your door at night. Zombies will try to get in!", false)
            .addLayer(25, "If a zombie bites one of us, we turn into zombies too. But we can be cured!", false)
            .addLayer(50, "You can cure a zombie villager. Throw a potion of weakness at it, and then give it a golden apple. It takes a few minutes.", true)
      );
      lore.add(
         new LoreFragment(LoreFragment.Topic.RESPAWNING, "cleric")
            .addLayer(0, "Sleep in a bed when you can. If you die, that's where you'll wake up.", false)
            .addLayer(25, "Always sleep in a bed before you go far away. If you die, you'll wake up in it.", false)
            .addLayer(75, "When you die, you wake up in your bed. When we die, that's the end. So please look after us!", true)
      );
      lore.add(
         new LoreFragment(LoreFragment.Topic.WITHER, "cleric")
            .addLayer(50, "There's a monster with three heads called the wither. Please don't ever make one near here!", false)
            .addLayer(100, "The wither is made with soul sand and three wither skeleton skulls. Now you know, please don't do it near the village!", false)
      );
      PROFESSION_LORE.put("cleric", lore);
   }

   private static void addCartographerLore() {
      List<LoreFragment> lore = new ArrayList<>();
      lore.add(
         new LoreFragment(LoreFragment.Topic.OCEAN_MONUMENTS, "cartographer")
            .addLayer(0, "There are big stone monuments under the sea. Guardians swim all around them.", false)
            .addLayer(25, "There are monuments under the deep sea. The guardians will shoot at you, so take a good helmet!", false)
            .addLayer(50, "There are three elder guardians in every sea monument. They make you so tired that you can hardly dig. Milk helps!", true)
      );
      lore.add(
         new LoreFragment(LoreFragment.Topic.WORLD_BORDER, "cartographer")
            .addLayer(0, "I haven't mapped everything yet. The world's so big!", false)
            .addLayer(50, "I can only draw a place once somebody has been there. That's why my maps have empty bits.", true)
            .addLayer(100, "They say the world does end somewhere, but it's so far away that nobody I know has seen it.", true)
      );
      lore.add(
         new LoreFragment(LoreFragment.Topic.RUINED_PORTALS, "cartographer")
            .addLayer(0, "If you see a broken stone arch with purple marks on it, that's a ruined portal. There's often a chest beside it!", false)
            .addLayer(25, "Ruined portals often have gold in their chests. Some of the obsidian cries, and you can't make a new portal with that sort.", false)
      );
      PROFESSION_LORE.put("cartographer", lore);
   }

   private static void addSmithLore() {
      List<LoreFragment> lore = new ArrayList<>();
      lore.add(
         new LoreFragment(LoreFragment.Topic.NETHERITE, "weaponsmith")
            .addLayer(0, "Netherite is the strongest metal there is, and it doesn't burn in lava! It comes from the Nether.", false)
            .addLayer(25, "To make netherite, you need ancient debris. It's deep down in the Nether, and you need a diamond pickaxe to dig it.", false)
            .addLayer(75, "Melt ancient debris into scraps, and then mix four scraps with four gold ingots. That makes one netherite ingot!", false)
      );
      lore.add(
         new LoreFragment(LoreFragment.Topic.IRON_GOLEMS, "toolsmith")
            .addLayer(0, "You can make an iron golem with four blocks of iron and a pumpkin. Put the pumpkin on last!", false)
            .addLayer(25, "Our golem looks after us at night. Sometimes it gives the children poppies!", false)
            .addLayer(50, "If a golem's got cracks in it, give it some iron ingots. That mends it.", false)
      );
      PROFESSION_LORE.put("weaponsmith", lore);
      PROFESSION_LORE.put("toolsmith", lore);
      PROFESSION_LORE.put("armorer", lore);
   }

   private static void addFarmerLore() {
      List<LoreFragment> lore = new ArrayList<>();
      lore.add(
         new LoreFragment(LoreFragment.Topic.FARMING, "farmer")
            .addLayer(-50, "Put bone meal on your crops, and they'll grow faster.", false)
            .addLayer(0, "Crops need water. One block of water is enough for four blocks of farmland on every side.", false)
            .addLayer(25, "Crops grow at night too, if you put torches beside them. And don't jump on the farmland!", false)
      );
      lore.add(
         new LoreFragment(LoreFragment.Topic.CREEPERS, "farmer")
            .addLayer(0, "Creepers are scared of cats. That's why I've got one!", false)
            .addLayer(25, "If a creeper starts to hiss, run away! It'll calm down if you get far enough.", true)
            .addLayer(50, "If lightning hits a creeper, it turns blue, and its explosion's much bigger. Stay well away from those!", true)
      );
      PROFESSION_LORE.put("farmer", lore);
   }

   private static void addMasonLore() {
      List<LoreFragment> lore = new ArrayList<>();
      lore.add(
         new LoreFragment(LoreFragment.Topic.DESERT_TEMPLES, "mason")
            .addLayer(0, "Be careful in desert temples! The treasure's under the floor, and there's a pressure plate that sets off TNT.", false)
            .addLayer(25, "In a desert temple, look for the blue block in the middle of the floor. The treasure's right underneath it. Don't step on the pressure plate!", false)
      );
      lore.add(
         new LoreFragment(LoreFragment.Topic.OBSIDIAN, "mason")
            .addLayer(0, "Pour water on still lava, and it turns into obsidian. You need a diamond pickaxe to dig it.", false)
            .addLayer(25, "Obsidian's so hard that a creeper can't even scratch it! It's good for walls.", false)
      );
      PROFESSION_LORE.put("mason", lore);
   }

   private static void addPastoralLore() {
      List<LoreFragment> lore = new ArrayList<>();
      lore.add(
         new LoreFragment(LoreFragment.Topic.PHANTOMS, "shepherd")
            .addLayer(0, "If you don't sleep for three nights, phantoms will come. They fly down and bite you!", false)
            .addLayer(25, "Phantoms are scared of cats, just like creepers. But the best thing to do is go to bed!", false)
      );
      lore.add(
         new LoreFragment(LoreFragment.Topic.SURVIVAL, "fisherman")
            .addLayer(0, "The fish bite faster in the rain. You'll get wet, though!", false)
            .addLayer(25, "If you want to find treasure when you're fishing, find some deep, open water.", false)
      );
      PROFESSION_LORE.put("shepherd", lore);
      PROFESSION_LORE.put("fisherman", lore);
   }

   private static void addNitwitLore() {
      List<LoreFragment> lore = new ArrayList<>();
      lore.add(
         new LoreFragment(LoreFragment.Topic.THE_VOID, "nitwit")
            .addLayer(-100, "I wonder what's under the bottom of the world.", false)
            .addLayer(0, "There's bedrock at the very bottom, and you can't dig through it. I've tried!", false)
            .addLayer(50, "Under the bedrock there's nothing at all. They call it the void. If you fell in, you'd never stop!", false)
      );
      lore.add(
         new LoreFragment(LoreFragment.Topic.EXPERIENCE_ORBS, "nitwit")
            .addLayer(0, "Do you see those little green balls? They're experience. You need them to enchant things!", false)
            .addLayer(25, "You get experience from fighting and mining, and even from cooking! I like the noise they make.", true)
      );
      PROFESSION_LORE.put("nitwit", lore);
      PROFESSION_LORE.put("none", lore);
   }

   private static void addHerobrineLore() {
      List<LoreFragment> nitwitHerobrine = new ArrayList<>();
      nitwitHerobrine.add(
         new LoreFragment(LoreFragment.Topic.HEROBRINE, "nitwit")
            .addLayer(100, "The old folk used to tell a story about Herobrine. He looks like a person, but his eyes are all white!", false)
            .addLayer(150, "I looked for Herobrine once. I didn't find him, and I'm quite glad!", true)
      );
      List<LoreFragment> existingNitwit = PROFESSION_LORE.get("nitwit");
      if (existingNitwit != null) {
         existingNitwit.addAll(nitwitHerobrine);
      }

      List<LoreFragment> childHerobrine = new ArrayList<>();
      childHerobrine.add(
         new LoreFragment(LoreFragment.Topic.HEROBRINE, "child")
            .addLayer(35, "The big kids say there's a man called Herobrine with white eyes!", false)
            .addLayer(50, "My friend says he saw Herobrine! But he says lots of things.", true)
            .addLayer(75, "We play a game where one of us is Herobrine, and he has to catch everybody!", true)
      );
      PROFESSION_LORE.put("child", childHerobrine);
      List<LoreFragment> minerHerobrine = new ArrayList<>();
      minerHerobrine.add(
         new LoreFragment(LoreFragment.Topic.HEROBRINE, "mason")
            .addLayer(100, "Miners say that Herobrine digs long, straight tunnels. I think it was just another miner!", true)
            .addLayer(125, "I came back to a cave once, and some of my torches were gone. I still think about Herobrine when I'm down there.", true)
      );
      List<LoreFragment> existingMason = PROFESSION_LORE.get("mason");
      if (existingMason != null) {
         existingMason.addAll(minerHerobrine);
      }

      List<LoreFragment> shepherdHerobrine = new ArrayList<>();
      shepherdHerobrine.add(
         new LoreFragment(LoreFragment.Topic.HEROBRINE, "shepherd")
            .addLayer(60, "When a sheep goes missing, we say that Herobrine took it. It's only a joke! It's usually a wolf.", false)
            .addLayer(90, "My grandmother said she saw Herobrine in the fog. I think it was a tree.", true)
            .addLayer(100, "Every village has a story about Herobrine, and they're all different!", true)
      );
      List<LoreFragment> existingShepherd = PROFESSION_LORE.get("shepherd");
      if (existingShepherd == null) {
         existingShepherd = new ArrayList<>();
         PROFESSION_LORE.put("shepherd", existingShepherd);
      }

      existingShepherd.addAll(shepherdHerobrine);
      List<LoreFragment> librarianHerobrine = new ArrayList<>();
      librarianHerobrine.add(
         new LoreFragment(LoreFragment.Topic.HEROBRINE, "librarian")
            .addLayer(80, "There's a story about Herobrine in one of my books. I don't believe it, but it's a good one!", false)
            .addLayer(100, "I've read every book I can find about Herobrine. Nobody's ever proved that he's real.", true)
      );
      List<LoreFragment> existingLibrarian = PROFESSION_LORE.get("librarian");
      if (existingLibrarian != null) {
         existingLibrarian.addAll(librarianHerobrine);
      }

      List<LoreFragment> clericHerobrine = new ArrayList<>();
      clericHerobrine.add(
         new LoreFragment(LoreFragment.Topic.HEROBRINE, "cleric")
            .addLayer(70, "Some people are scared of Herobrine. I tell them to be scared of creepers instead!", true)
            .addLayer(100, "People have told stories about Herobrine for as long as I can remember. They're only stories.", false)
      );
      List<LoreFragment> existingCleric = PROFESSION_LORE.get("cleric");
      if (existingCleric != null) {
         existingCleric.addAll(clericHerobrine);
      }
   }

   private static void addPlayerDifferenceLore() {
      List<LoreFragment> generalPlayerLore = new ArrayList<>();
      generalPlayerLore.add(
         new LoreFragment(LoreFragment.Topic.THE_PLAYER, "any")
            .addLayer(0, "You don't look like us, but that's fine!", false)
            .addLayer(25, "You're not from around here, are you? You're very welcome, though.", false)
            .addLayer(50, "You go off on so many adventures! I've never been past the next village.", true)
            .addLayer(100, "You can build and fight and dig better than any of us. I'm glad you're on our side!", true)
      );
      List<LoreFragment> nitwitPlayerLore = new ArrayList<>();
      nitwitPlayerLore.add(
         new LoreFragment(LoreFragment.Topic.THE_PLAYER, "nitwit")
            .addLayer(10, "You've got such little arms! And I like your hair.", false)
            .addLayer(40, "How do you carry so much? I can only hold one thing!", true)
            .addLayer(80, "I wish I could be like you for a day. I'd jump everywhere!", true)
      );
      List<LoreFragment> clericPlayerLore = new ArrayList<>();
      clericPlayerLore.add(
         new LoreFragment(LoreFragment.Topic.THE_PLAYER, "cleric")
            .addLayer(20, "When you die, you come back. We don't. Did you know that?", false)
            .addLayer(60, "You always come back, and just the same as before! I'd love to know how it works.", true)
            .addLayer(100, "I've asked every cleric I know why you come back and we don't. None of them can tell me.", true)
      );
      PROFESSION_LORE.computeIfAbsent("none", k -> new ArrayList<>()).addAll(generalPlayerLore);
      PROFESSION_LORE.computeIfAbsent("farmer", k -> new ArrayList<>()).addAll(generalPlayerLore);
      PROFESSION_LORE.computeIfAbsent("nitwit", k -> new ArrayList<>()).addAll(nitwitPlayerLore);
      PROFESSION_LORE.computeIfAbsent("cleric", k -> new ArrayList<>()).addAll(clericPlayerLore);
   }

   private static void addDimensionLore() {
      List<LoreFragment> netherLore = new ArrayList<>();
      netherLore.add(
         new LoreFragment(LoreFragment.Topic.NETHER_ABSENCE, "any")
            .addLayer(0, "We don't go through those portals.", false)
            .addLayer(30, "The Nether's full of fire and lava, and water dries up there. It's no place for us!", false)
            .addLayer(60, "If one of us goes through a portal, there's nothing there to eat and nowhere to sleep. We'd rather stay here.", true)
            .addLayer(100, "If you go to the Nether, wear something made of gold. The piglins won't attack you then!", true)
      );
      List<LoreFragment> clericNetherLore = new ArrayList<>();
      clericNetherLore.add(
         new LoreFragment(LoreFragment.Topic.NETHER_ABSENCE, "cleric")
            .addLayer(40, "I need nether wart and blaze powder for my potions, and they both come from the Nether. I'd never dare to go myself!", true)
            .addLayer(80, "Never sleep in a bed in the Nether. It explodes! I'm not joking.", false)
      );
      List<LoreFragment> endLore = new ArrayList<>();
      endLore.add(
         new LoreFragment(LoreFragment.Topic.END_ABSENCE, "any")
            .addLayer(50, "The End? I've never been. I don't think any of us have.", false)
            .addLayer(75, "They say that the End is dark, with islands floating in the sky. And there's a dragon!", true)
            .addLayer(100, "If you go to the End, don't look at the endermen. There are hundreds of them!", true)
      );
      List<LoreFragment> librarianEndLore = new ArrayList<>();
      librarianEndLore.add(
         new LoreFragment(LoreFragment.Topic.END_ABSENCE, "librarian")
            .addLayer(60, "Eyes of ender show you the way to a stronghold. That's where the portal to the End is.", false)
            .addLayer(100, "There's a dragon in the End, and it heals itself with crystals on top of the towers. Break the crystals first!", true)
      );
      PROFESSION_LORE.computeIfAbsent("none", k -> new ArrayList<>()).addAll(netherLore);
      PROFESSION_LORE.computeIfAbsent("none", k -> new ArrayList<>()).addAll(endLore);
      PROFESSION_LORE.computeIfAbsent("cleric", k -> new ArrayList<>()).addAll(clericNetherLore);
      PROFESSION_LORE.computeIfAbsent("librarian", k -> new ArrayList<>()).addAll(librarianEndLore);
   }

   private static void addPiglinLore() {
      List<LoreFragment> piglinLore = new ArrayList<>();
      piglinLore.add(
         new LoreFragment(LoreFragment.Topic.PIGLINS, "any")
            .addLayer(30, "Piglins live in the Nether, and they love gold.", false)
            .addLayer(50, "Wear one piece of gold armor when you go to the Nether, and the piglins will leave you alone.", true)
            .addLayer(75, "If you give a piglin a gold ingot, it'll give you something back. You never know what you'll get!", true)
            .addLayer(100, "Piglins have big castles called bastions. There's treasure inside, but they get very angry if you touch it!", true)
      );
      List<LoreFragment> clericPiglinLore = new ArrayList<>();
      clericPiglinLore.add(
         new LoreFragment(LoreFragment.Topic.PIGLINS, "cleric")
            .addLayer(60, "Throw a piglin some gold, and it'll stop to look at it. That gives you time to run away!", true)
            .addLayer(100, "If a piglin comes through a portal into our world, it turns into a zombie. They can't live here.", true)
      );
      List<LoreFragment> smithPiglinLore = new ArrayList<>();
      smithPiglinLore.add(
         new LoreFragment(LoreFragment.Topic.PIGLINS, "weaponsmith")
            .addLayer(40, "Gold makes terrible swords, but the piglins love it.", false)
            .addLayer(80, "Don't open chests in the Nether when piglins are looking. They'll think you're stealing!", true)
      );
      PROFESSION_LORE.computeIfAbsent("none", k -> new ArrayList<>()).addAll(piglinLore);
      PROFESSION_LORE.computeIfAbsent("cleric", k -> new ArrayList<>()).addAll(clericPiglinLore);
      PROFESSION_LORE.computeIfAbsent("weaponsmith", k -> new ArrayList<>()).addAll(smithPiglinLore);
      PROFESSION_LORE.computeIfAbsent("armorer", k -> new ArrayList<>()).addAll(smithPiglinLore);
   }

   private static void addMechanicsLore() {
      List<LoreFragment> redstoneLore = new ArrayList<>();
      redstoneLore.add(
         new LoreFragment(LoreFragment.Topic.REDSTONE, "any")
            .addLayer(10, "Redstone makes doors open and lamps light up. It's very clever!", false)
            .addLayer(30, "You can find redstone deep under the ground. It glows when you touch it.", false)
            .addLayer(60, "Somebody showed me a door that opens by itself! They made it with redstone and a pressure plate.", true)
      );
      List<LoreFragment> masonRedstone = new ArrayList<>();
      masonRedstone.add(
         new LoreFragment(LoreFragment.Topic.REDSTONE, "mason")
            .addLayer(20, "You need an iron pickaxe to dig redstone. A stone one won't do.", false)
            .addLayer(50, "With redstone and a piston, you can make a wall that moves. I'd love to build one!", false)
            .addLayer(80, "Redstone only carries its power for fifteen blocks. After that you need a repeater.", true)
      );
      List<LoreFragment> librarianRedstone = new ArrayList<>();
      librarianRedstone.add(
         new LoreFragment(LoreFragment.Topic.REDSTONE, "librarian")
            .addLayer(35, "Put some redstone dust between a lever and a door, and you can open the door from across the room!", false)
            .addLayer(70, "A comparator can tell you how full a chest is. Isn't that clever?", true)
            .addLayer(100, "I've been reading about redstone clocks. They turn a lamp on and off, all by themselves!", true)
      );
      List<LoreFragment> brewingLore = new ArrayList<>();
      brewingLore.add(
         new LoreFragment(LoreFragment.Topic.BREWING, "cleric")
            .addLayer(15, "Nearly every potion starts with nether wart. Put that in first!", false)
            .addLayer(40, "A golden carrot makes a potion that lets you see in the dark. I use one when I've lost something under the bed!", false)
            .addLayer(65, "Add redstone dust to a potion, and it'll last longer. Glowstone dust makes it stronger instead.", true)
            .addLayer(90, "Add gunpowder to a potion, and you can throw it! Everybody standing close gets some.", true)
      );
      List<LoreFragment> farmerBrewing = new ArrayList<>();
      farmerBrewing.add(
         new LoreFragment(LoreFragment.Topic.BREWING, "farmer")
            .addLayer(25, "I don't like potions much. Milk's better! It gets rid of poison, too.", false)
            .addLayer(50, "If you meet a witch, stay back! They throw potions at you.", true)
      );
      List<LoreFragment> farmingLore = new ArrayList<>();
      farmingLore.add(
         new LoreFragment(LoreFragment.Topic.FARMING, "farmer")
            .addLayer(10, "You can make bone meal out of bones. Put it on your crops, and they'll shoot up!", false)
            .addLayer(30, "Break some grass, and you might find wheat seeds. That's how I started my farm.", false)
            .addLayer(55, "Bees make crops grow faster! Plant some flowers near your farm, and they'll come.", true)
      );
      List<LoreFragment> experienceLore = new ArrayList<>();
      experienceLore.add(
         new LoreFragment(LoreFragment.Topic.EXPERIENCE_ORBS, "cleric")
            .addLayer(35, "You get experience when you fight and mine. You need it for enchanting.", false)
            .addLayer(60, "Those little green balls give you experience. You can get it by mining coal, or even by breeding cows!", true)
            .addLayer(85, "If your sword's got the mending enchantment, experience repairs it. That's my favorite sort of magic!", true)
      );
      List<LoreFragment> generalLore = new ArrayList<>();
      generalLore.add(
         new LoreFragment(LoreFragment.Topic.THE_PLAYER, "any")
            .addLayer(5, "You're always running about! Where do you get the energy?", false)
            .addLayer(25, "You're always so busy! Do you ever sit down?", false)
      );
      List<LoreFragment> nitwitNose = new ArrayList<>();
      nitwitNose.add(
         new LoreFragment(LoreFragment.Topic.THE_PLAYER, "nitwit")
            .addLayer(15, "You walk so fast! I can't keep up.", false)
            .addLayer(35, "I saw you eat a whole chicken in one go! That was amazing.", false)
      );
      PROFESSION_LORE.computeIfAbsent("any", k -> new ArrayList<>()).addAll(redstoneLore);
      PROFESSION_LORE.computeIfAbsent("any", k -> new ArrayList<>()).addAll(generalLore);
      PROFESSION_LORE.computeIfAbsent("mason", k -> new ArrayList<>()).addAll(masonRedstone);
      PROFESSION_LORE.computeIfAbsent("librarian", k -> new ArrayList<>()).addAll(librarianRedstone);
      PROFESSION_LORE.computeIfAbsent("cleric", k -> new ArrayList<>()).addAll(brewingLore);
      PROFESSION_LORE.computeIfAbsent("cleric", k -> new ArrayList<>()).addAll(experienceLore);
      PROFESSION_LORE.computeIfAbsent("farmer", k -> new ArrayList<>()).addAll(farmerBrewing);
      PROFESSION_LORE.computeIfAbsent("farmer", k -> new ArrayList<>()).addAll(farmingLore);
      PROFESSION_LORE.computeIfAbsent("nitwit", k -> new ArrayList<>()).addAll(nitwitNose);
   }

   private static void addChildVillagerLore() {
      List<LoreFragment> childLore = new ArrayList<>();
      childLore.add(
         new LoreFragment(LoreFragment.Topic.RESPAWNING, "child")
            .addLayer(5, "When you die, do you just wake up in bed? That's so cool!", false)
            .addLayer(20, "My friend says you died, and then you came back! Is that true?", false)
            .addLayer(40, "Mom says I can't come back if I die. So I'm not allowed near the creepers.", false)
      );
      childLore.add(
         new LoreFragment(LoreFragment.Topic.ENDERMEN, "child")
            .addLayer(10, "Endermen are really tall! Don't look at their faces, or they get angry.", false)
            .addLayer(30, "I saw an enderman pick up a block and walk off with it! Why do they do that?", false)
            .addLayer(50, "Endermen hate water! If one chases you, stand in a puddle.", false)
      );
      childLore.add(
         new LoreFragment(LoreFragment.Topic.CREEPERS, "child")
            .addLayer(15, "Creepers go hiss, and then they go BOOM!", false)
            .addLayer(35, "Creepers are scared of cats. I want a cat!", false)
      );
      childLore.add(
         new LoreFragment(LoreFragment.Topic.IRON_GOLEMS, "child")
            .addLayer(10, "The golem's my friend! He gives me flowers sometimes.", false)
            .addLayer(25, "I asked the golem his name, but he didn't say anything. I call him Bob.", false)
            .addLayer(45, "The golem never goes to bed! He walks around all night.", false)
      );
      childLore.add(
         new LoreFragment(LoreFragment.Topic.THE_VOID, "child")
            .addLayer(20, "What happens if you dig down for ever and ever?", false)
            .addLayer(40, "Dad says there's lava deep down, so you should never dig straight down!", false)
      );
      childLore.add(
         new LoreFragment(LoreFragment.Topic.PHANTOMS, "child")
            .addLayer(25, "Phantoms come if you don't go to bed! Mom told me.", false)
            .addLayer(45, "Phantoms look like big blue bats. I saw one! It was a long way away, though.", false)
      );
      childLore.add(
         new LoreFragment(LoreFragment.Topic.ZOMBIES, "child")
            .addLayer(5, "Why do some zombies wear the same clothes as us?", false)
            .addLayer(15, "Baby zombies are SO fast! They scare me the most.", false)
            .addLayer(30, "Zombies bang on the door at night! I hide under the blanket.", false)
      );
      childLore.add(
         new LoreFragment(LoreFragment.Topic.VILLAGER_TRADES, "child")
            .addLayer(10, "Will you trade with me? I've got a really good stick!", false)
            .addLayer(25, "Mom says that emeralds are worth a lot. I like them because they're green!", false)
      );
      childLore.add(
         new LoreFragment(LoreFragment.Topic.THE_PLAYER, "child")
            .addLayer(5, "Do you like bread? We have it every day!", false)
            .addLayer(15, "Have you ever seen a dragon?", false)
            .addLayer(30, "Where do you go when you're not here? Can I come?", false)
      );
      PROFESSION_LORE.computeIfAbsent("child", k -> new ArrayList<>()).addAll(childLore);
   }

   public static LoreFragment getRelevantLore(String profession, LoreFragment.Topic topic) {
      List<LoreFragment> professionLore = PROFESSION_LORE.get(profession);
      if (professionLore == null) {
         professionLore = PROFESSION_LORE.get("none");
      }

      for (LoreFragment fragment : professionLore) {
         if (fragment.getTopic() == topic) {
            return fragment;
         }
      }

      return null;
   }

   public static Set<LoreFragment.Topic> getKnownTopics(String profession) {
      Set<LoreFragment.Topic> topics = new HashSet<>();
      List<LoreFragment> professionLore = PROFESSION_LORE.get(profession);
      if (professionLore != null) {
         for (LoreFragment fragment : professionLore) {
            topics.add(fragment.getTopic());
         }
      }

      return topics;
   }

   static {
      initializeLore();
   }
}
