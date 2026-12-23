# Configuration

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
| `full_moon_nights` | true | Full moon nights (on or off) |
| `reputation_decay_threshold` | 100 | Reputation decays above (0-1000) |
| `reputation_decay_rate` | 0.01 | |
| `quest_reminder_interval_ticks` | 1200; 0 turns reminders off | |
| `presence_tracking_interval_ticks` | 200 | |
| `boss_bar_update_interval_ticks` | 20 | |
| `mail_per_player_per_day` | 2 | Mail per player a day (0-20) |
| `mail_base_per_village` | 5 | Mail per village a day (0-50) |
