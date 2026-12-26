# Quick Dialogue Reference Examples

> **Quick reference only.** For the full writing guide (reputation bands, technical implementation, writing process), see [DIALOGUE_WRITING_GUIDE.md](DIALOGUE_WRITING_GUIDE.md).

For when you need to write new dialogue quickly while maintaining the vision.

## The Golden Rule
**Say it plainly.** Every line is understood on the first read, and everything it names is in the game.
The full rule is at the top of the [writing guide](DIALOGUE_WRITING_GUIDE.md#the-first-rule-say-it-plainly).

## Quick Templates by Context

```java
// GREETINGS
"Good morning! You're up early."
"Hello again! Have you come to trade?"

// WEATHER
"This rain's good for the crops."
"My roof's leaking in this rain! Is yours all right?"

// WORK: what, how many, where, who for
"Would you bring me 4 iron ingots? I want to mend the golem."
"There are zombies by the east field. Would you deal with them before it gets dark?"

// DONE
"Thank you! I can finish my roof now."

// SAYING NO TO SOMETHING WRONG (player)
"No. That would only make it worse."
"I won't do that, but I'll listen."

// SMALL TALK: something from their own day
"I've been weeding since sunrise, and my back hurts."
"The chickens got out again! I found one on my roof."

// LIKING YOU MORE, OR LESS
"I'm glad you came back."
"You took something from our chest. Please put it back."

// CHILDREN: direct, excited, about something they saw
"I named a chicken after you! Don't tell her."
"Why is everything squares? Even the sun is a square."

// TALES: a true thing about the game
"If a creeper hisses, run away! It'll calm down if you get far enough."
```

## What NOT to Write

❌ "Greetings, traveler!"
❌ "Welcome, hero!"
❌ "I have a quest for you!"
❌ "Congratulations on completing the task!"
❌ "Your reputation has increased!"
❌ "Thank you for everything you've done!"
❌ "The village is safe thanks to you!"

Also avoid:
❌ "There's something I should... no, forget it." (the trail-off formula: once is human, twelve times is a writer's tic)
❌ "[Deep statement]. [Ellipsis]. Never mind." (every villager trailing off the same way kills the mystery it's reaching for)

### Moonfaced Prose (the biggest trap)

This is when dialogue sounds cryptically poetic instead of human. Villagers are NOT fortune cookies.

```java
// ❌ MOONFACED: sounds like a film trailer
"That matters."
"Knowing is enough."
"The silence between you holds."
"Just... different."
"You're just... in it."
"Something about this hour feels thin."

// ✅ GROUNDED: sounds like a person
"You've been here for a while now! Do you like it?"
"It's so quiet out there tonight."
"The children talk about you all the time."
"I'm in such a good mood today, and I don't even know why."
```

The difference: moonfaced prose strips the facts out until only atmosphere is left. Grounded prose says the thing, with the detail that makes it real.

## Quick Checks Before Adding Dialogue

1. **The Stranger Test**: Would this make sense if said to a stranger on the street?
2. **The Child Test**: Would a child understand this person has feelings?
3. **The Look Test**: If the player goes looking for what this names, will they find it?
4. **The Center Test**: Is this about the villager or the player?
5. **The Variety Test**: Does this sound like the last three lines you wrote? If yes, find a different shape.
6. **The Pool Test**: Look at the whole variant pool you're adding to. If more than a quarter of it shares one shape (trail-offs, bare emotes, aphorism closers), the pool is a formula — vary the pool, not just the line.
7. **The Button Test** (player-voice options only): buttons are the PLAYER speaking, and clicking does something. Does the label say what happens next? A trade button must ask to trade.
8. **The Scene Test**: before cutting a line for matching the banned lists, read the two lines before it. Earned payoffs stay; lines carrying profundity alone go.
9. **The Third Turn Test**: does the villager respond to what the player chose to say? Every option lands on a node; the villager closes the conversation, then the walk-away button closes the screen. An option with no answer behind it is a rating, not a line.
10. **The Move Test**: for every option ask "what does the villager say back?" If unanswerable, rewrite the option as a move (ask/press/stay/leave), not a verdict.
11. **The Model Test** (stage directions): can the villager model actually perform it on screen? Head shake, nod, turn away, work the station: yes. Wipe hands, lean in, half-smile: no - cut it, let the words carry it. Ellipses share this budget: at most one per conversation path.

## Formatting Patterns

- `*action in asterisks*` for physical actions — **also sparingly.** Most lines need no stage direction; when every line opens with `*wipes hands*` the body reads as template.
- `...` for trailing off: hardly ever. Finish the sentence.
- Whole sentences. Some villagers say more than others; none of them talk in fragments.

## Remember

When in doubt:
- Make it clearer, then shorter
- Make it about something real in their day
- If the player might go and look for it, make sure it is there

The moment it sounds like a video game NPC, start over.
The moment every villager sounds mysterious, start over.
