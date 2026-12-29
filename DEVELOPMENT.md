# Building Wayfare

Wayfare targets Minecraft Java 1.21.1. Use JDK 21 and Python 3.10 or newer. The wrapper runs Gradle 8.14.3 and the development environment uses NeoForge 21.1.268.

## Dependencies

Players need [RPG Dialogue](https://www.curseforge.com/minecraft/mc-mods/rpg-dialogue) 1.1.4 or later in the 1.x series. Building from source also needs the JARs for the optional integrations. Gradle uses them to compile Wayfare and leaves them out of the finished mod.

Put the NeoForge 1.21.1 JARs in `libs/` or use `-PmodsDir` to point to an existing mods directory. These versions work together for the build.

| Integration | Versions |
| --- | --- |
| Dialogue and guards | RPG Dialogue 1.1.4, Guard Villagers 2.4.14 |
| Hands-On workstations | Diegesis 1.0.0-beta.35, Hands-On Delight 1.11.1, Hands-On Vanilla 1.6.3 |
| Cooking and seasons | Farmer’s Delight 1.3.4, Vinery 1.5.7, Serene Seasons 10.1.0.3 |
| Order Ticket | Punchy 3.2c, Just Enough Items 19.76.1.484 |
| Libraries | Architectury 13.0.12, Cloth Config 15.0.166 |

## Build and check

From the repository root, run the command for your system. Omit the `-PmodsDir` argument if you used `libs/`.

**Windows PowerShell**

```powershell
.\gradlew.bat build "-PmodsDir=C:\path\to\instance\mods"
```

**Linux and macOS**

```sh
./gradlew build -Ppython=python3 "-PmodsDir=/path/to/instance/mods"
```

The finished JAR is in `build/libs/`. The build runs four checks that don’t need a Minecraft client.

- `verifyStories` checks story selection across guest types, personalities, interests and friendship ranks. It checks rotation before the pool runs out, every pairing of guest personalities and the mix of village topics for each profession and guard personality.
- `verifyNoteMotion` checks turning a note in both directions, stopping partway, changing direction, grabbing it mid-turn and using the keyboard.
- `verifyErrands` checks the selection and rotation of requests for villagers and guards.
- `verifyIngredients` checks the tools and pictures on Order Tickets for gathering, fishing and mob drops. It checks wild plants, seeds and shared harvests, and makes sure prepared foods keep their recipes.

## Editing dialogue

Edit the text under `content/`. Run `./gradlew generateContent` to check it and rebuild the language file, recipes, textures and mod metadata in `build/generated/resources/`. Use `.\gradlew.bat` on Windows. Gradle supplies the version from `build.gradle`.

| To change | Start in |
| --- | --- |
| Guest stories and later visits | `content/conversations/`, `content/tabletalk.txt` |
| Three-visit guest stories | `content/conversations/chapters.txt`, `content/conversations/second_helpings.txt` |
| Two guests and their next solo visits | `content/friends.txt`, `content/together.txt`, `content/apart.txt`, `content/news.txt` |
| Social visits, favorite meals and gifts | `content/drop_ins.txt`, `content/preferences.txt`, `content/mementos.txt` |
| Reactions and personal check-ins | `content/voices.txt`, `content/voices/` |
| Villager and guard conversations | `content/neighbors.txt`, `content/local_life.txt`, `content/watch_stories.txt`, `content/neighborhood.txt` |
| Errand goals, rewards and dialogue | `content/favors.txt`, `content/remembrance.txt` |
| Handwritten requests and paper art | `content/slips.txt`, `content/scraps.py` |

Keep story and errand IDs stable. Saved guests use them to remember the player’s choice, and active errands use them to find the right request.

### Writing a guest story

The first row sets the ID, who can tell the story, the minimum friendship rank, the situation and any flags. Use [the returning guest stories](content/conversations/regulars.txt) for examples.

- The first exchange pairs a player’s question with the guest’s opening line.
- The next two rows each follow a different answer. Keep the six parts in order — the player’s choice, the guest’s reply, the player’s follow-up, the guest’s answer, the question on a later visit and the guest’s response.
- The short option lets the player end the conversation. Optional `note1` and `note2` lines refer to the corresponding answer.

For a three-visit story, add four rows named `path11`, `path12`, `path21` and `path22`. The digits are the player’s first and second decisions. Each row holds the second choice, the guest’s reply, the question for the final visit and the ending. Read each path from the start. A follow-up should still make sense after a few days away.

### Writing for two friends

Keep the numeric IDs and the order of speakers in both pair files stable. The first 12 stories in `friends.txt` can happen to any pair. The stories in `together.txt` are written for specific combinations of personalities. Each of the three rows covers one outing. Write the topic, both accounts, one follow-up question per speaker, two individual answers and a short exchange they can have while waiting at the table. In `apart.txt`, give each guest one line about that outing for a later solo visit. Use `%s` for the other guest’s name.

In `neighborhood.txt` keep the order of rows within each job or guard personality. Each row starts with the speaker’s opening line. Write two branches with a choice, a reply, a question for a later visit, an update, a final question and an ending. Saved conversations remember which person told them, including after a job change.

### Adding an errand

Add the task under the appropriate profession in [favors.txt](content/favors.txt). Add its request under the same ID in [slips.txt](content/slips.txt). Use `%s` where the number of items, number of targets or distance belongs. The reverse side reads its progress and payment directly from the errand.

The physical item identifies a single errand. Its paper design stays with that errand across saves. The Order Ticket holds meal orders and messages from friends.

## Adding a wild crop

In [WildCrops.java](src/main/java/iron/wayfare/WildCrops.java), match the placed feature to the wild block and the ingredients it supplies. Use the block’s own item model or point to a ripe block texture. Check the wild block’s loot table before writing the hint. Some plants drop seeds that players have to grow first.

The server reads the biome placements after NeoForge applies biome modifiers. The client gets that list when it joins and after a data reload. To check a new crop in game, open an order that uses it. Verify the plant picture, biome pages and any recipe link. If two mods supply the same ingredient, check both plants and then return to the original order.

## Counting dialogue

Run `python content/count_dialogue.py build/libs/wayfare-neoforge-1.21.1-0.9.1.jar` on the finished build. Use the new filename when you change the version.

Every guest story, village story, shared outing and little moment counts once. The two sides of a conversation, later visits and alternate endings all belong to the same story. The counter checks for duplicate openings and checks the guest IDs against the story index.

The total comes from spoken English lines in the JAR. It includes short remarks guests make in the world. It ignores capitalization and punctuation and counts a line with a name or dish in it once, whichever name or dish you see in play. The story choice count is separate. Written notes, item names, hints and old save aliases are left out.
