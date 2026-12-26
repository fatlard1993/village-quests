# Village Quests - Development Guide

For what the mod is and how it plays, see [README.md](README.md).

## For Contributors

**Before contributing, read [ETHOS.md](ETHOS.md).**

This mod has a specific vision that must be protected. Features that optimize, gamify, or center the player will be rejected.

Also review:
- [VISION_ENFORCEMENT.md](VISION_ENFORCEMENT.md): Code patterns that preserve the vision
- [DIALOGUE_WRITING_GUIDE.md](DIALOGUE_WRITING_GUIDE.md): How to write human dialogue
- [DIALOGUE_EXAMPLES.md](DIALOGUE_EXAMPLES.md): Quick reference for dialogue

### Adding Dialogue

All dialogue is hardcoded in Java inside `DialogueContent.java` and individual quest classes. To add or modify dialogue, edit Java source and recompile. See the writing guide for tone, the 8-band reputation system, and what not to write.

### Key Files

| File | Responsibility |
|------|---------------|
| `VillageQuests.java` | Entry point, event registration, tick scheduling |
| `DialogueManager.java` | Dialogue flow, reputation-based response filtering, quest presentation, work requests |
| `DialogueContent.java` | Every dialogue line, hardcoded in Java; no external data files |
| `DialogueScreens.java` | A villager's line as Pandorical's shared dialog (`PandoricalApi.dialogs()`): title, item hint, pinned turn-in, responses coloured by what they do; the answer's index goes to `DialogueManager.handleResponse` |
| `Openings.java` | The generated openers (held reactions, accusations, callbacks, oddities) and the replies that answer them; one opening per conversation |
| `ReputationManager.java` | The 8 bands, percentage scaling, persistence. High trust is fragile; redemption stays open |
| `VillageManager.java` | Village discovery via POI bed clusters, center tracking, caching |
| `ActiveQuestManager.java` | Quest lifecycle |
| `VillagerQuest.java` | Quest base class and generation; the 10 quest types |
| `MisnomerQuest.java` | Ethical test quests |
| `PresenceTracker.java` | Per-player, per-village presence density and behavior |
| `ContextualLoreManager.java` | Item-triggered, biome-aware, reputation-gated lore |
| `RandomKindnessHandler.java` | Rare villager gifts (children at 25+ rep, adults at 75+) |
| `VillagerPersonality.java` | Per-villager personality traits |
| `FirstEncounterTracker.java` | First-time player guidance |
| `VillagerGatheringSystem.java` | A village's afternoons together: settled on and invited to in the morning, held noon to dusk, attendance by time spent |
| `NightOut.java` | A night a village is out by its bell instead of in bed, and the quiet round it |
| `NewYear.java` | New Year's Eve in a village: whose evening is due, lanterns, volleys, cider. All real time is asked of its clock, which tests replace |
| `Midnight.java`, `MidnightWatch.java` | The countdown and what each player gets where they are; the watch only ever sees one midnight pass |
| `Fireworks.java` | Rockets told to clients in packets and never added to the world |
| `Crowd.java` | Villagers called to a spot and let go again, used by both |
| `LightsDownQuest.java`, `PutOutLights.java` | The full moon's quest, and the lights hung back after |
| `ScheduledActions.java` | Things that happen later: a gift, a letter. Never text on screen |
| `VillageQuestsConfig.java` | The tunable values in `config/village-quests.properties` |
| `VillageQuestsCommands.java` | `/quest` |

## Mod Integration API

**Mod ID:** `village-quests-justfatlard`. Note the suffix: an integration guarding on the bare `village-quests` silently never fires.

External mods extend Village Quests through `justfatlard.village_quests.api`: `QuestRegistry` for profession-specific or universal quest generators, one that is told which player is asking (`registerProfessionQuestFor`), and putting back a quest its own mod saved over a restart (`resume`, with `VillagerQuest#keptByItsMod` and `#patienceMs`), `DialogueRegistry` for custom dialogue options and response handlers, `LessonApi` for a trade a villager teaches over several lessons, `QuestGivers` for hand-written errands offered by anything that is not a villager (an NPC, a statue, any entity a player can click), with the conversation, the slate, standing and the end of it handled here, `Vessels` for a mod whose ships carry a bell, to say which bells are ships so their villages go by the ship's name, skip work that needs land (`VillagerQuest#needsLand`) and offer the ship's own, and `VillageQuestsAPI` for reading a village's name, asking whether a player knows a village, reading or changing a player's reputation there, reading or changing what a villager is called, and claiming a chest built after worldgen as the village's. Usage is on the Javadoc of each. `BrewingLessons` and `BrewingKitDialogue` are the in-tree examples: the cleric's brewing goes through `LessonApi` and `DialogueRegistry` exactly as an outside mod would.

## Installation

Install server-side alongside its declared dependencies (see `fabric.mod.json`); connecting clients need only Pandorical. Version targets live in `gradle.properties` (Minecraft, loader, Fabric API) and `fabric.mod.json` (Java).

## Building

Village Quests builds against Pandorical's live source, not a published artifact: `settings.gradle` includes `../pandorical`. Check both out side by side or the build fails before it starts.

```bash
./gradlew build
```

The built jar will be in `build/libs/`.
