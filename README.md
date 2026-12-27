# Village Quests

<a href="https://fatlard1993.github.io/ender-index/mod/github/fatlard1993/village-quests"><img src="https://fatlard1993.github.io/ender-index/badge.svg" alt="Get it on ender index"></a>

Villagers with lives of their own: they talk, they remember, they ask for real help, and sometimes they ask for something you ought to refuse.

![A conversation with Roger the farmer, who squints at the sky and asks if you are new here, with three answers to pick from](screenshots/conversation.jpg)

**The player is a participant, not a hero.** A frightened villager begs you to burn down a house with mushrooms growing through its walls before it spreads to the others. Saying no to their face is the right answer, and the village may remember it days later.

## What villagers do

- **Right-click a villager to talk**; sneak + right-click to go straight to vanilla trading. Small talk with a given villager is offered once per day.
- **Reputation as trust**: each village has its own sense of each player, earned through presence, restraint, and behavior, not grinding. Never displayed as a number.
- **You can carry three quests, not thirty.** A small errand still unfinished half an hour after you took it goes quiet on its own, no reputation lost; building work and journeys have a week. The quest book says how long is left, and quests carry on after a server restart.
- **Misnomer quests**: a villager asks you to do something harmful out of fear or anger. Refusal is the right choice. Recognition comes days later, if at all.
- **What the village notices**: breaking beds, destroying job blocks, taking from a village's own chests, hitting villagers, and killing iron golems all affect reputation. Building beds, placing job blocks, building golems and mending them, and spending time in the village improve it. Put back a bed or a job block you broke and nothing more is said. Taking supplies uses up goodwill but never makes you an enemy; past that you owe the village, and what you give pays it off.
- **One night in eight they stay up**: under a full moon the bell goes at dusk and the village comes out to it, and is home in bed before midnight. Keep them company a while and somebody feeds you.
- **New Year's Eve, by the real calendar**: on 31 December villages come out at dusk with lanterns, fireworks and hot cider, and at real midnight everybody online gets a countdown and fireworks overhead, wherever they are.
- **Village chests are marked** with a villager's nose where the clasp would be. A chest you place is yours, wherever you place it.

![Villagers standing about by the bell and the well at night, an iron golem among them and the full moon over the church](screenshots/full-moon.jpg)

![A gold firework bursting over a village at night, with villagers out by the well](screenshots/new-year.jpg)

## Commands

- **`/quest`**: Opens your quests as a book, one to a page. Same thing the "Quests" button in Pandorical's action menu opens, because a controller has no way to type a command. No quests? The book says so.
- **`/quest abandon`**: Begin abandoning the oldest quest you are carrying. The villager will remember.
- **`/quest abandon confirm`**: Confirm the abandonment. There's no undo.

Any player can use these.

For ops, to see New Year's Eve before the night:

- **`/quest newyear midnight`**: The last ten seconds and the fireworks, now, for you alone.
- **`/quest newyear village`**: The village you are in keeps New Year's Eve at its next dusk.

## Learn more

- [Features](docs/features.md): everything villagers do, from deep quests and messages you carry to lamp posts, the cleric's brewing lessons, small kindnesses, plots and the village name bar.
- [With other mods](docs/other-mods.md): the letters [Village Mail](https://github.com/fatlard1993/village-mail) delivers, the trades villagers teach and the errands they ask with the rest of the suite installed, and what they sell, remark on and mark besides.
- [Standing, in numbers](docs/standing.md): for operators, the standing at which each thing opens, and the bands.
- [Configuration](docs/configuration.md): every key in `config/village-quests.properties`, its default, and where it shows in the mod menu.

## For server owners

### Village chests

The villager's nose on a village chest needs Pandorical on the client, which is what draws it. A chest looted before this existed cannot be recovered: its loot table is gone and nothing else tells it apart.

### Pandorical

Village Quests runs server-side, beside [Fabric API](https://modrinth.com/mod/fabric-api), and [Pandorical](https://github.com/fatlard1993/pandorical) is required: the server will not load this mod without it. Every villager dialogue interaction (conversation text, response options, quest presentation, work requests) is shown on Pandorical's dialog screen, the same one NPCs and copper golem programs ask on, so every conversation on the server looks and works alike.

Clients are the optional half only in the sense that no Village Quests jar is needed on one. Pandorical itself is not optional: a player without it cannot talk to a villager through this mod at all. A plain right-click on a villager opens nothing for them; sneak + right-click still opens vanilla trading. `/quest` works either way, since the quest book is vanilla's own book reader.

### Development

Installing, building, adding to it and extending it from another mod are in [DEVELOPMENT.md](DEVELOPMENT.md).

### License

MIT, see [LICENSE](LICENSE).

### The core truth

**Villages are communities, not content hubs.**

**The player is a participant, not a hero.**

For the complete philosophy, read [ETHOS.md](ETHOS.md).
