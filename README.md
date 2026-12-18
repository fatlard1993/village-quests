# Village Quests

<a href="https://fatlard1993.github.io/ender-index/mod/github/fatlard1993/village-quests"><img src="https://fatlard1993.github.io/ender-index/badge.svg" alt="Get it on ender index"></a>

Villagers with lives of their own: they talk, they remember, they ask for real help, and sometimes they ask for something you ought to refuse.

![A conversation with Roger the farmer, who squints at the sky and asks if you are new here, with three answers to pick from](screenshots/conversation.jpg)

**The player is a participant, not a hero.** A frightened villager begs you to burn down a house with mushrooms growing through its walls before it spreads to the others. Saying no to their face is the right answer, and the village may remember it days later.

## Features

- **Contextual dialogue**: Villagers respond to time of day, weather, your reputation, and recent events. Right-click a villager to talk; sneak + right-click to go straight to vanilla trading.
- **Reputation as trust**: Each village has its own sense of each player, anywhere from shunned to an old friend of the place. Reputation is earned through presence, restraint, and behavior, not grinding. Never displayed as a number.
- **One real conversation a day**: small talk with a given villager is offered once per day. After that they still trade, still take a finished quest, still hand out a new one; only the chat that pays is spent.
- **Three commitments**: You can carry three quests, not thirty. Enough that a villager pointing you at their neighbour costs you nothing, few enough that you still have to choose. A quest still unfinished half an hour after you took it goes quiet on its own, real time whether or not you were logged in, no reputation lost: letting a promise go cold is not the same as refusing it to someone's face. Quest types: fetch/gather, creation/repair, misnomer ethical tests, deep conversation, mystery/investigation, dialogue-based errands, time-sensitive, trouble with mobs, village development, and plot purchase.
- **Redirects belong to strangers**: A villager with nothing to offer will point you at someone who does, and that is how a newcomer meets the town. It is common when nobody knows you and almost gone once they do.
- **Misnomer quests**: Ethical tests where a villager asks you to do something harmful out of fear or anger. Refusal is the right choice, and the villager answers it to your face. So is delay: "I need to think about that" closes the screen with nothing decided, and they may ask again. Recognition comes days later, if at all.
- **The village answers what it says**: When a villager opens with something that is between you (what you took, what you fixed, what they remember, the thing they asked last week), the buttons answer that, not the weather. Own a theft to someone's face and the rest of the village stops raising it; put something back in a village chest within a day and the next one to mention it says so. Deny it and the chorus keeps going.
- **Heard, never read off the screen edge**: A villager is heard in conversation, read on paper, or not at all. A confession plays one screen per beat, and the pause between beats is you choosing to stay for the next one.
- **Deep quests**: Conversations disguised as quests. No clear objectives, minimal reputation shift, heavy emotional content. Over thirty variants, some brought on by what a villager remembers and the rest by who they are and what is around them, covering trauma, existential doubt, and reconciliation.
- **Messages are things you carry**: A delivery or message quest hands you a named item ("Message for Rowena", "Apology for Tomas"), and handing it over is a button you press in her dialogue, not something that happens because you walked close enough. The reply comes back as an item too, so the walk home is carrying something and the quest ends with a second handover rather than a proximity check nobody sees.
- **Delayed recognition**: Actions have consequences days later, delivered through the mail system or changed dialogue tone.
- **Puzzles the village keeps**: Some quests leave something standing, so a village ends up wearing what was learned in it. A stretch of ground that spawns things at night gets lit and stays lit, which teaches the rule nobody can see: mobs need a block light of exactly zero, which is why torches that look sufficient are not. A village with no flag gets one, made at a loom, and where it flies is wherever the player thought it should.
- **Lamp posts, not torches**: A villager hands over six lanterns and six posts and asks for street lighting. The materials are the instruction. Any fence or wall counts, by tag, so the prettier posts from other mods are just as correct.
- **Once per village, not once per player**: The flag is checked for before it is asked for, so the moment somebody raises one the quest stops existing for everyone. A record is only a record if there is one of it.
- **A cleric teaches brewing**: Once the village trusts you well, a cleric will set you up for 20 emeralds: a brewing stand, 4 blaze powder, 6 nether wart and 3 bottles, and the one line nobody tells you, that the powder is the fire and not an ingredient. Once it holds you in real esteem, a cleric may take you on for five lessons, a day apart at least, each a potion you brew yourself (awkward, night vision, long fire resistance, splash healing, invisibility) and each handing back a fact the game never states.
- **Small kindnesses**: A child in a village that trusts you may press a flower or a cookie on you. Adults wait until the village holds you dear, and the most trusted see you poisoned or starving and hand over milk or bread before they say anything else.
- **Village presence**: The mod tracks your time in villages, social behaviors, and overnight stays. Presence is the foundation of trust.
- **Gatherings you are rarely invited to**: Invisible events. Life happens without you.
- **Something is off**: Villagers occasionally sense that something about their world is off. Lore is fragmentary, contradictory, and never fully explained.
- **Village name bar**: Shows the village name when you are nearby. Decays for deeply trusted players; they don't need the reminder.
- **Plots**: Once somebody stands very high with a village, it sets aside residential plots ("There's talk of new homes"). When one is free, a villager offers it as a quest to a player the village holds in esteem: a contribution of 32 emeralds to the common fund, brought back and handed over like any other promise. Land is still earned through trust; the emeralds only follow it.
- **What the village notices**: Breaking beds, destroying job blocks, taking from a village's own chests (opening one to look is free), hitting villagers, and killing iron golems all affect reputation. Building beds, placing job blocks, crafting golems, and spending time in the village improve it. A change you cause shows as a small green or red burst, the only feedback there is: reputation is never a number.
- **Village chests are marked**: A chest counts as the village's because the village generated it, read from its loot table at chunk load and remembered from then on. A chest you place is yours, wherever you place it. The village's own are drawn with a villager's nose where the clasp would be, so the rule can be seen before it is broken; a plot you were granted stays plain for you and still warns a guest.
- **Villager names**: Every villager gets a persistent name.
- **Advancements**: "Somebody's Errand", for finishing something a villager actually asked of you.

### With Village Mail

Village Quests integrates with the separate [village-mail](https://github.com/fatlard1993/village-mail) mod for delivering letters. When installed, players receive:
- Thank-you letters after misnomer quest refusals (delayed 1-3 days)
- Quest completion aftermath letters
- Gathering invitations
- Occasional villager letters
- Letters asking for help, from villagers who know you, once the village has come to trust you

Without `village-mail`, these letters are not sent: no errors, no warnings. A misnomer refusal is still recognised, said to your face the next time you speak to that villager; the rest simply do not happen.

### Other suite mods

- **[Block Tip](https://github.com/fatlard1993/block-tip)**: looking at a village's own chest says "The village's", and block-tip's card stays out of the way of the village name bar.
- **[Village Builder](https://github.com/fatlard1993/village-builder)**: builder villagers ask for 32 cobblestone toward the next building.
- **[Herobrine](https://github.com/fatlard1993/herobrine)**: some villagers have stories about him, told once they know you well enough.
- **[Villager Tradeships](https://github.com/fatlard1993/villager-tradeships)**: a villager ship's bell makes its crew a company of their own, with standing kept apart from the villages ashore. The company goes by the ship's name and asks only for work a ship needs: food for the voyage, canvas, rope, caulking, a spyglass for the cartographer. Nothing that needs building on or defending. The captain carries the title, knows the nearest port, has news from other ports, and shows trusted players the charts.
- **[npcd](https://github.com/fatlard1993/npcd)**: an op can give an NPC errands written by hand, to bring it something, carry something of its to another NPC, or pass another NPC a word, with its own lines and an optional reward. They are offered on the same dialog screen as a villager's work, carried among your three, and kept in the quest book. Finishing one the first time earns standing with the village whose bell is nearest the NPC that gave it, and nothing where there is no bell near. Each is offered once to each player unless the op marks it to be done again, so errands written in order tell a story. The commands are in npcd's readme.

## Commands

- **`/quest`**: Opens your quests as a book, one to a page. Same thing the "Quests" button in Pandorical's action menu opens, because a controller has no way to type a command. No quests? The book says so.
- **`/quest abandon`**: Begin abandoning the oldest quest you are carrying. The villager will remember.
- **`/quest abandon confirm`**: Confirm the abandonment. There's no undo.

Any player can use these; none need op.

## For server owners

### Standing, in numbers

Players never see a number; these are for operators tuning the config. A village's standing with a player starts at 0, and the dialogue and the green and red bursts move it.

| Standing | What opens |
|---|---|
| 20 | Letters asking for help, with Village Mail |
| 25 | A child's flower or cookie |
| 40 | The cleric's brewing kit |
| 50 | The cleric's brewing lessons; a free plot offered as a quest |
| 75 | Adults' milk and bread; the village sets aside plots |

The bands, low to high, are Shunned, Hostile, Distrusted, Neutral, Trusted (from 10), Esteemed (50), Familiar Face (100) and Elder Friend (200). A player is told only when they cross one, in a line such as "A nod of recognition in passing."

### Village chests

The villager's nose on a village chest needs Pandorical on the client, which is what draws it. A chest looted before this existed cannot be recovered: its loot table is gone and nothing else tells it apart.

### Pandorical

Village Quests runs server-side, beside [Fabric API](https://modrinth.com/mod/fabric-api), and [Pandorical](https://github.com/fatlard1993/pandorical) is required: the server will not load this mod without it. Every villager dialogue interaction (conversation text, response options, quest presentation, work requests) is shown on Pandorical's dialog screen, the same one NPCs and copper golem programs ask on, so every conversation on the server looks and works alike.

Clients are the optional half only in the sense that no Village Quests jar is needed on one. Pandorical itself is not optional: a player without it cannot talk to a villager through this mod at all. A plain right-click on a villager opens nothing for them; sneak + right-click still opens vanilla trading. `/quest` works either way, since the quest book is vanilla's own book reader.

### Configuration

The mod creates `config/village-quests.properties` on first run with commented defaults, covering interaction cooldowns, quest rarity, gathering frequency, reputation decay, tick intervals, and mail limits. Delete the file to regenerate defaults. The ones that shape play are on the Village Quests page of the mod menu, for ops, and saved back to the file; the cooldowns, the decay rate and the tick intervals stay in the file. The two mail limits only show in the menu when village-mail is installed.

| Key | Default | Mod menu |
|-----|---------|----------|
| `interaction_cooldown_ms` | 500 | |
| `chest_penalty_cooldown_ms` | 60000 | |
| `block_placement_cooldown_ms` | 300000 | |
| `misnomer_chance` | 0.03 | Misnamed quests, percent (0-50) |
| `deep_quest_chance` | 0.05 | Deep quests, percent (0-100) |
| `deep_quest_cooldown_days` | 3 (real days) | Deep quest cooldown, days (0-30) |
| `gathering_chance` | 0.15 | Gatherings, percent (0-100) |
| `gathering_min_days` | 3 | Gathering, fewest days (1-30) |
| `gathering_max_days` | 7 | Gathering, most days (1-60) |
| `reputation_decay_threshold` | 100 | Reputation decays above (0-1000) |
| `reputation_decay_rate` | 0.01 | |
| `quest_reminder_interval_ticks` | 1200; 0 turns reminders off | |
| `presence_tracking_interval_ticks` | 200 | |
| `boss_bar_update_interval_ticks` | 20 | |
| `mail_per_player_per_day` | 2 | Mail per player a day (0-20) |
| `mail_base_per_village` | 5 | Mail per village a day (0-50) |

### Development

Installing, building, adding to it and extending it from another mod are in [DEVELOPMENT.md](DEVELOPMENT.md).

### License

MIT, see [LICENSE](LICENSE).

### The core truth

**Villages are communities, not content hubs.**

**The player is a participant, not a hero.**

For the complete philosophy, read [ETHOS.md](ETHOS.md).
