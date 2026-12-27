# Building Wayfare

Wayfare targets Minecraft Java 1.21.1. Use JDK 21 and Python 3.10 or newer. The wrapper runs Gradle 8.14.3 and the development environment uses NeoForge 21.1.268.

## Dependencies

Players need [RPG Dialogue](https://www.curseforge.com/minecraft/mc-mods/rpg-dialogue) 1.1.4 or later in the 1.x series. Building from source also needs the JARs for the optional integrations. Gradle uses them to compile Wayfare and leaves them out of the finished mod.

Put the NeoForge 1.21.1 JARs in `libs/` or use `-PmodsDir` to point to an existing mods directory. These versions work together for the build.

| Integration | Versions |
| --- | --- |
| Dialogue and guards | RPG Dialogue 1.1.4, Guard Villagers 2.4.14 |
| Hands-On workstations | Diegesis 1.0.0-beta.33, Hands-On Delight 1.11.1, Hands-On Vanilla 1.6.1 |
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

The finished JAR is in `build/libs/`. The build runs two checks that don’t need a Minecraft client.

- `verifyStories` checks story selection across guest types, personalities, interests and friendship ranks. It also checks for repeated stories before the pool runs out.
- `verifyNoteMotion` checks turning a note in both directions, stopping partway, changing direction, grabbing it mid-turn and using the keyboard.

## Editing dialogue

Edit the text under `content/`. Run `./gradlew generateContent` to check it and rebuild the language file, recipes, textures and mod metadata in `build/generated/resources/`. Use `.\gradlew.bat` on Windows. Gradle supplies the version from `build.gradle`.

| To change | Start in |
| --- | --- |
| Guest stories and later visits | `content/conversations/`, `content/tabletalk.txt` |
| Reactions and personal check-ins | `content/voices/`, `content/friends.txt` |
| Villager and guard conversations | `content/neighbors.txt`, `content/local_life.txt`, `content/watch_stories.txt` |
| Errand goals, rewards and dialogue | `content/favors.txt` |
| Handwritten requests and paper art | `content/slips.txt`, `content/scraps.py` |

Keep story and errand IDs stable. Saved guests use them to remember the player’s choice, and active errands use them to find the right request.

### Writing a guest story

The first row sets the ID, who can tell the story, the minimum friendship rank, the situation and any flags. Use [the returning guest stories](content/conversations/regulars.txt) for examples.

- The first exchange pairs a player’s question with the guest’s opening line.
- The next two rows each follow a different answer. Keep the six parts in order — the player’s choice, the guest’s reply, the player’s follow-up, the guest’s answer, the question on a later visit and the guest’s response.
- The short option lets the player end the conversation. Optional `note1` and `note2` lines refer to the corresponding answer.

Read each path out loud from the start. A follow-up should still make sense after a few days away.

### Adding an errand

Add the task under the appropriate profession in [favors.txt](content/favors.txt). Add its request under the same ID in [slips.txt](content/slips.txt). Use `%s` where the number of items, number of targets or distance belongs. The reverse side reads its progress and payment directly from the errand.

The physical item identifies a single errand. Its paper design stays with that errand across saves. The Order Ticket holds meal orders and messages from friends.
