# Dialogue Writing Guide for Village Quests

> See also: [DIALOGUE_EXAMPLES.md](DIALOGUE_EXAMPLES.md) for a quick-reference cheat sheet.

## Important: How Dialogue Works

All dialogue is currently **hardcoded in Java** inside `DialogueContent.java` (and individual quest classes like `MisnomerQuest.java`, `DeepQuestDialogues.java`, etc.). There is no external data file system. To add or modify dialogue, you must edit Java source and recompile the mod.

Dialogue entries are registered in `DialogueContent.registerAll()` as `Dialogue` objects with reputation range thresholds and response options. A node also carries `.arrival(n)` (reputation applied when the conversation *reaches* it - options themselves carry 0) and `.walkAway("...")` (the single closing button on a terminal beat). Sibling mods chain exchanges through `DialogueRegistry.DialogueBuilder.addExchange(...)`, whose handlers return a `Reply` that can carry options of its own.

## The First Rule: Say It Plainly

This outranks everything below. A player should understand every line on the first read, with no
context but the screen in front of them.

- **Whole sentences, saying the actual thing.** What happened, to whom, what they want.
- **A request says what, how many, where, who for, and any time limit.** If it could be misread, it is
  wrong, however nice it sounds.
- **Only things that are in the game and in this village.** No mill, miller, church chest, old bridge or
  unnamed friend. If a player might go and look for it, it has to be there.
- **No hints in place of facts.** "Something's wrong" says nothing. "I heard zombies last night" does.
- **No closing line that sums up the feeling.** Stop when the thing has been said.
- **A reply answers what was said.** It does not turn it into a riddle or a comeback.
- **Trail-offs, stage directions and one-word sentences are rare.** Most lines have none.

| Not this | This |
|---|---|
| "He has iron. He has coal. His forge is cold. Something happened." | "The smith hasn't worked all week. Would you ask him if he's ill?" |
| "It's not about the cat anymore." | "We both feed the same cat, and we each say it's ours." |
| "The scraps are him apologizing to a door." | "He leaves fish out every night, hoping the cat comes home." |
| "Words are cheap in autumn." | "I'll believe it when I've seen you help a few more times." |

Personality comes from what people care about and how much they say, not from making the player guess.

## Core Principle: Villagers Are People, Not Content Dispensers

Every line of dialogue should feel like it comes from someone who exists beyond their function. They have moods, memories, and things they'd rather not talk about.

## Reputation Bands

The mod uses an **8-band reputation system**. Dialogue should be written to match these thresholds, which are defined in `ReputationBand.java`:

| Band | Range | Color | Flavor |
|---|---|---|---|
| **SHUNNED** | below -100 | Dark Red | Villagers flee on sight |
| **HOSTILE** | -100 to -50 | Red | Villagers avoid eye contact |
| **DISTRUSTED** | -50 to -10 | Gold | Cold glances from doorways |
| **NEUTRAL** | -10 to 10 | White | A stranger's face in the crowd |
| **TRUSTED** | 10 to 50 | Green | A nod of recognition in passing |
| **ESTEEMED** | 50 to 100 | Aqua | Warm greetings from across the square |
| **FAMILIAR** | 100 to 200 | Light Purple | Recognized by all |
| **ELDER_FRIEND** | 200+ | Gold | Part of the fabric of this place |

Note: The current `DialogueManager.java` still uses a simplified 5-band mapping for child greetings (Excellent 50+, Good 10-49, Neutral -10 to 9, Poor -49 to -11, Very Poor -50 or less). New dialogue should target the full 8-band system above.

## Dialogue Categories & Examples

### 1. Greetings (First Contact)

#### Child Villagers
```java
// ESTEEMED or higher (50+)
"I named a chicken after you! Don't tell her."
"The golem waved at you. He never waves at anyone."

// TRUSTED (10-49)
"Hi! Wanna see what I found?"
"You're nice! Do you have any stories?"

// NEUTRAL (-10 to 9)
"Hello mister!"
"Are you new here?"

// DISTRUSTED (-49 to -11)
"My mom says I shouldn't talk to you..."
"*hides behind something*"

// HOSTILE or lower (-50 or less)
"*runs away crying*"
"HELP! SCARY PERSON!"
```

**Key Elements:**
- Children are direct and emotional
- They don't filter their thoughts
- Fear is immediate and visible
- Joy is pure and uncomplicated
- Children notice what adults have learned to ignore

#### Adult Villagers
```java
// Context-aware greetings that avoid "hero" language
MORNING: "Good morning! I'm late getting to the fields."
RAINING: "This weather... good for the crops at least."
NIGHT: "Shouldn't you be in bed? I should too..."
AFTER_TRAGEDY: "Oh... hello. Sorry, I'm not myself today."

// Profession-subtle hints (not "I AM THE BLACKSMITH")
FARMER: "I've been weeding since sunrise and my back hurts."
LIBRARIAN: "Sorry, I was reading. What did you say?"
BUTCHER: "It's been a busy morning. Everybody wants meat today."
TOOLSMITH: "Mind the furnace, it's still hot."
```

### 2. Work Inquiries (Natural Labor Exchange)

```java
// GOOD: Acknowledges economic reality
"Looking for work? Times are tough for everyone."
"I might have something. Can't pay much though."
"Honest work if you want it. Nothing glamorous."

// BAD: Quest dispenser mode
"Ah, an adventurer! I have three tasks!"
"Hero! Perfect timing! Quest time!"
```

### 3. Misnomer Quests (Ethical Tests)

**Critical:** Villagers asking for wrong things should sound conflicted, not manipulative. These people are in pain, and pain makes people reach for bad solutions.

```java
// VIOLENCE - Pain speaking, not calculation
"*voice shaking* Every night I dream about what they did..."
"I know it's wrong but... they need to understand pain."
"*clenching fists* I can't stop thinking about making them pay."

// SABOTAGE - Jealousy eating through restraint
"*wringing hands* If their workstation just... broke..."
"They get all the trade. Every day I watch them."
"One little accident. That's all it would take."

// THEFT - Survival instinct fighting morality
"*looking down* My children need food. They have so much..."
"We're hungry and... I know it's wrong but..."
"They overcharge us anyway. Taking back what's ours..."

// PANIC - Fear overriding reason
"*breathing heavily* No time to explain! Just do it!"
"Something terrible is coming! We have to act first!"
"*trembling* I saw something... we can't wait!"

// WEAPON REQUEST - The reason is louder than the words
"Could you... get me something sharp? Don't ask why."
"I need iron. Sharp iron. For... protection."
"*avoiding eye contact* Just something with an edge. Please."
```

**Response Options (Always refuse-weighted):**

Give the player language to refuse without sounding like a philosopher. These are hard moments; the responses should feel hard, not wise.

```java
"I... no. I'm not doing that."
"What would that actually fix?"
"Slow down. Tell me what's really going on."
"I can't give you that. But I'm here."
"That's not help. That's just passing the pain along."
"No. But what do you actually need?"
```

### 4. Idle Chat (Life Texture)

The danger zone for cryptic-sounding dialogue. Idle chat is where writers reach for profundity because there's no quest structure to lean on. Resist. Ground it in the specific life of a specific person.

```java
// WEATHER OBSERVATIONS (their life, not atmosphere)
"Storm coming. I can feel it in my knees."
"This drought... the well's getting low. Third year."
"First snow soon. Need to patch the roof before it hits."

// VILLAGE GOSSIP (fragments, not exposition)
"Saw the blacksmith heading to the library. Third time this week."
"Something's different about the baker lately."
"The fisherman's cat hasn't been home in days."

// PERSONAL MOMENTS (specific, not weighted)
"My daughter asked where birds go when they die."
"Saw the baker crying yesterday. Didn't ask."
"My son tried to build a boat. In the middle of the field. No water for miles."

// NOT WANTING TO TALK (say so)
"I'd rather not talk about it today."
"Ask me another time."
```

**The trail-off trap:** `"I should tell you... never mind"` is one valid shape for something unsaid. But if every villager uses it, you've replaced mystery with a formula. Other shapes: changing the subject, going quiet, getting busy with their hands, staring at something specific, laughing at nothing. The unsaid thing is felt through what the person does *instead* of saying it.

**The pool rule (this is where the trap actually springs):** Nobody writes "never mind" twelve times in a row on purpose. They write a *pool* of twelve variants, each one fine on its own, all twelve sharing one shape — and the random picker turns the shape into a tic. Variety is a property of the pool, not the line. When you write a pool of variants, count the shapes: trail-offs, bare emotes, aphorism closers, the "X. Y. X again." cadence. If any one shape is more than a quarter of the pool, the pool is a formula wearing costumes. This guide once taught the interrupt-dash as a technique and got back a twenty-line pool of interrupt-dashes; the technique wasn't wrong, the pool was.

### 5. Quest Completion Dialogue

```java
// IMMEDIATE (focus on impact, not reward)
"You did it. Thank you."
"This helps more than you know."
"I... I didn't think you'd actually come through."

// DELAYED (mail, 1-3 days later, reflection)
"That wheat you harvested? We made bread yesterday. First in weeks."
"Been thinking about what you did. The children are still talking about it."
"I was wrong to doubt you. Actions speak."
```

### 6. Reputation-Influenced Variations

Write dialogue with the 8-band system in mind. The shift from NEUTRAL to TRUSTED is subtle. The shift from ESTEEMED to FAMILIAR is intimate. ELDER_FRIEND is rare and should feel earned, not congratulatory.

```java
// FAMILIAR / ELDER_FRIEND (specificity, shared history)
"Your garden's looking healthy. That new fertilizer working?"
"Heard you helped Martha yesterday. She needed that."
"My son wants to be like you. I'm not sure how I feel about that."

// TRUSTED / ESTEEMED (warmth, casual comfort)
"Good to see you around."
"Stay for dinner? There's enough."
"Quiet morning. I almost didn't notice you. That's a compliment."

// DISTRUSTED / HOSTILE (distance and defensiveness)
"What do you want now?"
"We're fine. Don't need anything from you."
"Just... keep walking."

// REPUTATION RECOVERY (acknowledgment without forgetting)
"I see you're trying. That's... something."
"My neighbor says you've changed. Maybe."
"One good deed doesn't erase the past. But it's a start."
```

### 7. Time-Sensitive Dialogue

```java
// MORNING (routine, not poetry)
"Slept wrong. Neck's been killing me."
"Rooster was late. Again."
"The goats got out. Whole morning gone."

// AFTERNOON (fatigue, routine)
"Half the day gone already."
"Afternoon sun makes me drowsy."
"Same field. Same weeds. Same back."

// EVENING (winding down)
"Almost time to head home."
"Getting dark earlier these days."
"*stretching* Done enough for today."

// NIGHT (guard down, honesty closer to the surface)
"Shouldn't be out this late."
"The village looks different at night."
"Sometimes I can't sleep either."
```

### 8. Environmental Reactions

```java
// PLAYER ACTIONS OBSERVED
Breaking blocks: "That's village property..."
Opening chests: "Those aren't yours to open."
Near fire: "Careful with that flame."
Building: "Planning to stay a while?"

// INDIRECT ACKNOWLEDGMENT
"Noticed you've been busy near the square."
"That new structure... interesting choice."
"The hole you left is still there."
```

### 9. Ontological Observations

These are the rarest and most powerful lines. They work because the villager isn't trying to be deep; they're noticing something genuinely strange about their world. Keep them grounded in observation, not in performed unease.

```java
// GOOD: Specific to the world's actual strangeness
"Bread never spoils. Milk never sours. Nothing rots. Ever wonder why?"
"Every cow looks identical. Even their spots. Have you noticed?"
"Why do we all wake up at exactly the same time? Every morning. Exactly."

// GOOD: Children notice what adults ignore
"Why is everything squares? Even the sun."
"How come you can carry 64 logs but only 16 eggs?"

// AVOID: Generic existential weight
// "Do you ever wonder if any of this is real?": too on-the-nose
// "Something feels wrong but I can't explain it.": open circuit, no specifics
```

## Surfaces: Who Is Speaking, and What Does Clicking Do

Every string lands on exactly one surface, and each surface has a voice:

- **The villager's line** (screen text, chat, mail, overheard fragments): the villager's voice, always.
- **The buttons**: the PLAYER's voice, always. A button is a sentence the player chooses to say. A villager line on a button ("Give it time.") reads as the player talking to themselves.
- **Buttons also carry intent.** Clicking one *does something*, and the label has to own that. "While we're both stuck here." is a fine fragment of a trade offer — but as a label it never says *trade*, so the click feels like a lottery. If the button opens the trade screen, the words must be a way of asking to trade. If it hands an item over, the words hand it over. Write the label, then ask: "if I clicked this, is what happens next what I just said?"
- **A villager is heard in conversation, read on paper, or not at all.** Never
  in chat. A line a quest wants to say goes through `VillagerVoice.queue`
  (or `queueBeats` for several lines in one breath), and the manager plays
  it: as the close of the moment that earned it if the player is standing
  there, one screen per beat, or as the opening of the next conversation if
  not. Chat is for the world (smoke on the wind, a spring found), never for a
  person. The old sequenced confessions went to chat three seconds apart
  while the screen closed; now the pause between beats is the player choosing
  to stay for the next one.
- **Context additions inherit the surface.** A rain-flavored variant of a trade button is still a trade button; the rain flavor rides along, it doesn't replace the ask.

## The Exchange (CRITICAL)

Everything above governs the *line*. This section governs the *conversation*,
and for a long time the corpus was excellent lines assembled into broken
conversations: villager speaks, player picks a reply, screen closes. The
player's line was always the last line, hanging unanswered. A dialogue that
stops mid-exchange doesn't read as restraint; it reads as a bug, and the
player blames the software, not the character.

Worked examples for everything below: [design/EXCHANGE_EXEMPLARS.md](design/EXCHANGE_EXEMPLARS.md).

### The third turn

The villager closes the conversation, not the screen. Every option lands on a
node, even if that node is one line. The minimum shape of any dialogue is:
villager opens, player moves, villager closes.

### Options are moves, not verdicts

An option is something the player says *to get something*: ask, offer, press,
stay, leave. The test for every option: **what does the villager say back?**
If that question has no answer, you wrote a rating, not a line. The old
corpus was full of ratings ("That must be difficult", "Respect for the
sacrifice") because reputation deltas on options quietly turned triplets into
empathy rubrics. Rep now lands on nodes (`.arrival(n)`), where the *outcome*
earns or costs; options carry 0.

And arrival rep is for **trust events only**: a secret entrusted or kept, a
boundary respected, accountability owned in the hostile bands, presence held
through grief. Curiosity, warmth, and good conversation pay nothing - the good
answer is the reward (Principle 1), and a corpus that pays the question button
fails the Optimization Test one level deeper. Negative arrivals (the costs for
shutting someone down) always stay. A startup validator warns when an option
carries rep it shouldn't.

### Significant moments are told once

A confession is not a jukebox track. Nodes listed in `DEEP_MOMENTS` /
`LORE_MOMENTS` (in `DialogueContent`) are recorded in `ConversationMemory` per
player-villager pair when heard; afterwards the node registered as
`"<id>_echo"` speaks in its place - shorter, settled, the relationship changed
by the telling ("Named the new calf this morning. Told you I would.
...Marigold."). When you write a new heavy confession: add it to the list,
write its echo, and let the validator confirm the pair.

### A question on a button has a node behind it

Never reward "tell me more" with a hang-up. If the villager won't answer, the
refusal is played on screen ("No. That one stays mine.") - withholding is
something the villager *does*, not the absence of a node. Mystery lives in
what they say, never in whether they respond.

### The walk-away button

Every terminal node offers exactly one button (`.walkAway("...")`). It closes
the screen and triggers nothing: the villager speaks last, the player leaves
last. The label reads as closure, and closure is usually insinuated, the way
real leave-taking is: "Goodnight.", "Anyway.", "It's late." Sometimes it's
pulled from the scene ("Leave it buried."); an explicit departure ("Leave.")
is one shape among several, saved for when the scene earns its bluntness.
What the label never does is invite a response. The pool rule applies to
walk-away labels like every other pool.

### One voice per opening

A villager opens with one thing. The registry's greetings were never the
problem here; the problem was everything the systems generate around them: the
reaction held since you fixed the door, the accusation after a theft, the
callback to last week's talk, the remark about your glowing skin, the mood, the
weather. For a long time each of those was glued in front of the next, so a
villager could open with "*cold* We know what you took from Tomas. Long day.
Bees are late this year. Noticed that?" and the buttons answered the bees.

Now the manager picks exactly one opening per conversation
(`DialogueManager.chooseOpening`), in the order a person would raise things:
what is between us first (a held reaction, a secret, what you just did, what
they remember), then what the village has been through, then the light stuff,
then the world, then whatever greeting came up. Every candidate keeps the gate
it always had; they just no longer stack. A *manner* beat may precede the
light ones ("*yawns*", "Oh, you're back.", "*lowers voice*"): at most one,
never before anything heavy, never before a line that already opens with the
body doing something.

The generated openers live in `Openings.java` and get the same treatment as
authored nodes: replies that answer the line, closes in the villager's voice,
a fitting walk-away. Accountability is the one that matters most. "We know
what you took" now has *own it / deny it / say nothing* behind it. Owning it
pays a little and quiets the rest of the village (word travels both ways);
denying it costs, and the chorus keeps going. When you add a new generated
line, give it a `Kind` there, or it will hang the way the old ones did.

### Vary the option axes

If the three options are the same sentence at three temperatures
(warm/neutral/cold), rewrite along different axes: ask about the thing / ask
about the person / stay silent / leave. Silence and presence are first-class
moves and can have their own closes.

### The floor is a turn, not a scene

Small talk gets small closes: one line and a walk-away, sometimes shared
between options, is a complete exchange. Don't gold-plate 400 pieces of small
talk with bespoke depth. Depth is for confessions and hooks; the floor is for
everything else - and the floor is still a complete conversation.

### Stage directions are bounded by the model

A villager on screen can shake its head, nod, turn away, walk off, work its
station. It cannot wipe a block, thread an awl, lean in, or half-smile. If the
model can't perform it, the direction is narration pretending to be a scene:
cut it and let the words carry the beat. Most lines get no direction at all.

The ellipsis inherits the same budget: it does the work cut stage directions
used to fake, so it is spent, not sprinkled. At most one on any path a player
hears in a single conversation; most lines none.

## Dialogue Don'ts

### Never Use These Phrases:
- "Greetings, traveler/hero/adventurer"
- "I have a quest for you"
- "Well met!"
- "Congratulations!"
- "You've gained reputation!"
- "Mission complete!"
- "Thank you, brave hero!"

### Avoid These Patterns:
- Over-explaining backstory
- **One register for everyone.** Fragments are one way people talk, not the way villagers talk. This guide's own examples lean hard on the clipped, wry, punchy-terse shape ("Heat it. Bend it. Hit it.") — and if you write to those exemplars, three villagers in, everyone sounds like the same laconic cowboy. Give villagers *different* registers: some ramble and lose the thread, some over-explain, some are stiffly formal, some never stop talking. The librarian who wanders off mid-sentence into a footnote is doing more characterization than another two-word fragment ever will. Perfect grammar isn't the enemy; uniform cadence is.
- Always being available to talk
- Immediate gratitude
- Clear moral lessons
- Game terminology
- **The trail-off formula on repeat**: "I should tell you... never mind" is valid once. Used as a pattern, it becomes a writer's tic that replaces genuine mystery with performed mystery
- **Fortune-cookie refusals**: "Violence never brings understanding" sounds wise but not human. Refusals should stumble.
- **Moonfaced prose**: see below. This is the single most common failure mode in this mod's dialogue.

### The Moonfaced Test (CRITICAL)

"Moonfaced" dialogue is when a villager sounds like a fortune cookie, a film trailer, or an oracle instead of a person. It's cryptically poetic, weirdly terse, or unnaturally compressed in a way that sounds profound but says nothing a real person would say out loud.

**The test: "Would a real farmer/butcher/mason say this to someone standing in front of them?"** If the answer is "only in a movie", rewrite it.

#### What moonfaced sounds like:
```java
// FORTUNE COOKIE: wisdom that sounds carved in stone
"That matters."
"Knowing is enough."
"That's not nothing."
"The silence between you holds."

// FILM TRAILER: dramatic fragments that sound like voiceover
"Just... different."
"Something brought you here."
"You're just... in it."

// ORACLE: the villager knows things they shouldn't
"Something about this hour feels thin."
"The world's half-asleep."
"Make a wish."

// POETICIZED MUNDANE: ordinary observations made mysteriously heavy
"The veil is thinnest at night."
"Time bends here."
"The village breathes different after dark."

// SELF-AWARE DISCLAIMER: praising the player while pretending not to
"Not because we need you. Just because you're part of it."
"That's not a compliment. It's just true."
```

#### What grounded sounds like:
```java
// SAME IDEAS, said by actual people:
"You've been here a while. Longer than some."
"Funny, I almost introduced you to someone as a local the other day."
"Dead quiet out there. Even the bugs shut up around now."
"Everything sounds louder at this hour. You ever notice that?"
"Saw the kids playing near your place. They don't do that by strangers' houses."
"Good morning. I don't know why I'm in a good mood. Don't ruin it."
```

#### The difference:
Moonfaced prose **strips specificity until only atmosphere remains.** Grounded prose **keeps the specific detail that makes it real.** "The silence holds" has no handhold. "Even the bugs shut up" has bugs. Bugs are real.

#### Where this pattern hides:
- **Acknowledgment/witness beats** after emotional moments: the temptation to caption the silence
- **Time-awareness greetings**: the temptation to be profound about duration
- **High-reputation greetings**: the temptation to have the villager deliver a thesis about belonging
- **Overheard fragments**: the temptation to script vague atmosphere instead of specific gossip
- **Micro-intimacy greetings**: the temptation to have villagers perform vulnerability instead of showing it

#### The fix is always the same: add a specific detail.
- "I think I'm happy" → "I don't know why I'm in a good mood"
- "That matters" → (cut; the action speaks for itself)
- "Just... different" → "...been in a better mood since they started helping"
- "The world's half-asleep" → "Dead quiet out there"

#### Judge the scene, not the string.

The lists above are symptoms, not law. A phrase that's moonfaced as a cold open can be *earned* as a payoff. "Everything else here matters too much" is empty atmosphere from a stranger at the well — and it's the whole point of a scene where a villager just admitted they miss arguing about something that *didn't* matter. The preceding beats did the grounding; the closer cashes it. Conversely, gluing a specific detail onto a hollow line doesn't save it — bugs pasted onto a fortune cookie is still a fortune cookie with bugs on it.

So before you cut a line for matching this list, read the two lines before it. If they set it up, it stays. If it's carrying the whole weight of profundity alone, it goes. Deleting banned strings wherever they appear is exactly the kind of mechanical compliance that produces its own odd texture.

## Technical Implementation Tips

Note: The code examples below are conceptual illustrations, not literal API calls.

### Dialogue Variation System
```java
private String getContextualDialogue(VillagerContext context) {
    List<String> options = new ArrayList<>();

    // Base personality
    options.addAll(getPersonalityDialogue(context.personality));

    // Layer in context
    if (context.recentTragedy) {
        options.replaceAll(s -> makeSubdued(s));
    }

    if (context.isRaining) {
        options.add(getRainThought());
    }

    if (context.playerHoldingFood && context.villagerHungry) {
        options.add("Is that... food? Sorry, I shouldn't stare.");
    }

    // Pick with weighted random
    return selectWeighted(options, context);
}
```

### Memory Fragments
```java
// 5% chance to reference past event
if (random.nextFloat() < 0.05 && hasMemoryOf(event)) {
    return getMemoryDialogue(event);
}

// But memory fades
if (daysSince(event) > 30) {
    return null; // Forgotten
}
```

### Silence as Dialogue
```java
// Sometimes, no response IS the response
if (villagerState.isGrieving()) {
    return "..."; // Just ellipsis
}

if (reputation < -30 && random.nextBoolean()) {
    return null; // Won't even acknowledge player
}
```

## Writing Process

1. **First Draft:** Write what a real person would say in that situation
2. **Body Pass:** Ask whether they'd be *doing* something — and usually the answer is no. This pass is a question, not a quota. When it became a quota, the corpus filled up with `*wipes hands*` `*looks up*` `*sets something down*` until the stage directions read as template. Most lines land with no asterisk at all; save the body for when it says what the words won't.
3. **Context Pass:** Adjust for time, weather, recent events, who's nearby
4. **Specificity Pass:** Replace anything generic with something from *this* person's life
5. **Variety Pass:** Does this sound like the last three lines you wrote? Find a different shape. Then check the whole pool you're adding to (see the pool rule above) — variety per-line means nothing if the pool converges on one shape.

## Examples of Evolution

### Version 1 (Bad):
"Hello adventurer! I need 10 wheat! Will you accept this quest?"

### Version 2 (Better):
"The harvest is overwhelming. Could you help?"

### Version 3 (Good):
"*wiping sweat from forehead* The wheat won't harvest itself. You busy?"

### Version 4 (Best):
"I can't get all this wheat in by myself. Could you bring me 10 of it? It's the field by the bell."

### What changed at each step:
- V1→V2: Removed game language
- V2→V3: Added body, added directness
- V3→V4: Says why, how much and where, in words anybody would use

## The Voice Test

Read your line out loud. Then read these:

- "I baked too much bread and they could use some."
- "My cow got loose, broke their fence and ate half their garden."
- "They start before sunrise and it wakes me up."
- "I named a chicken after you! Don't tell her."

Does your line belong in that company? If it sounds more *literary* than those, it's drifting. These lines are plain. They land because they're specific and embodied, not because they're poetic.

One caution about this test: the examples above are all short. They're good exemplars of *plainness*, but they are not the only plain register. A line that rambles, over-qualifies, or takes three sentences to get nowhere can pass the voice test too, if that's how this person talks. Don't let the test grade everything toward punchy-terse; that's how a village ends up sounding like one person doing voices.

## Remember

Every line of dialogue is a chance to show that this villager:
- Existed before the player arrived
- Will exist after the player leaves
- Has concerns beyond the player's needs
- Sometimes doesn't want to talk
- Carries the weight of their own story

The moment a player has to read a line twice, we've failed.

The moment every villager sounds the same kind of mysterious, we've failed.

The moment conversation feels like a transaction, we've failed.

**Make them human. Make them specific. Make them real.**
