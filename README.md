<h1 align="center"><img src="docs/wayfare.png" width="450" alt="Wayfare"></h1>

<p align="center">
  <a href="https://github.com/lexo07"><picture><source media="(max-width: 560px)" srcset="docs/buttons/github-compact.png"><img src="docs/buttons/github.png" alt="GitHub · lexo07"></picture></a>
  <a href="https://discord.gg/CzkPEhrVDC"><picture><source media="(max-width: 560px)" srcset="docs/buttons/discord-compact.png"><img src="docs/buttons/discord.png" alt="Join the Discord server"></picture></a>
  <a href="https://x.com/Iexo07"><picture><source media="(max-width: 560px)" srcset="docs/buttons/twitter-compact.png"><img src="docs/buttons/twitter.png" alt="Twitter / X · @Iexo07"></picture></a>
</p>

<p align="center">
  <strong>Minecraft Java 1.21.1 &nbsp;·&nbsp; NeoForge &nbsp;·&nbsp; Singleplayer and multiplayer</strong><br>
  <a href="https://github.com/lexo07/Wayfare/releases/latest"><strong>Download Wayfare</strong></a> &nbsp;·&nbsp;
  <a href="CHANGELOG.md">Changelog</a> &nbsp;·&nbsp;
  <a href="#playing-with-other-mods">Optional mods</a>
</p>

> A fox started showing up at the garden gate around suppertime. After the third visit, I took to making an extra bowl of stew.

**Wayfare** brings hungry visitors to your door. Take their orders, cook them a meal and get to know the regulars. Even a few of the mobs you’d usually keep outside will stop by for supper.

<p align="center">
  <img src="docs/first-order.png" width="800" alt="Maple the fox asks for beef stew on the edge of a village.">
</p>

Set a **Serving Table** in the Overworld or sleep in a bed to set your spawn. Look for a visitor with a speech bubble. Right-click to find out what they’d like and what they’ll pay. If you agree to cook, you’ll get an **Order Ticket** with the dish, ingredients and number of servings.

You can read the ticket in either hand. Put it in your offhand to keep the recipe in view while you cook. Ingredients you already have show up in green.

<p align="center">
  <img src="docs/order-ticket.png" width="800" alt="Avery’s order for fried rice held in the offhand. The carrot count is green.">
</p>

Right-click to bring the ticket closer and free your cursor. Use the arrows at the bottom to flip between orders and the mouse wheel to scroll through longer recipes.

If an ingredient has a little arrow beside it, click it to see how to make it. Click the dish at the top to go back. You can also right-click an ingredient to see substitutes. Click outside the ticket or press Esc to put it down.

Each guest has a row of friendship hearts under their portrait. Serving their meal on time helps fill it. Regulars can ask for their usual and pick up conversations from earlier visits. Wayfare includes over 3,000 lines of dialogue.

Ask a guest about their day. A creeper might tell you about the kitten that made them run across a field. A fox might have found a stash of berries with tiny paw prints leading away from it. Ask a follow-up question and you can hear how it turned out next time.

After the meal you can say goodbye, ask how the food was or stay for one last chat. If you hurt a guest's feelings or kept them waiting, you can apologize.

Guests bring different things to trade. A wolf might have meat or wool, a skeleton might have arrows, and a creeper might have gunpowder. Meals with more preparation steps earn bigger payments.

## Serving Table

Place the table while standing on the side where you want guests to line up. Right-click it with an empty hand to put the cloth on. Stay within 48 blocks and leave a clear path to the front. A set table works in Survival and Creative, even without a bed.

Up to three guests can wait at a time. They can come together or arrive one at a time. After a guest finishes eating and starts to leave, the next one steps up. Right-click again to clear the table and go back to serving travelers on foot.

Use `/wayfare status` to check the timer or see what's holding up a visit. In `config/wayfare-common.toml`, the game picks a time between `minimumSecondsBetweenVisits` and `maximumSecondsBetweenVisits`. A set table uses `setTableIntervalPercent` of that time. For example, a range of 120–240 seconds at 25% gives you a visit every 30–60 seconds when there's room.

<p align="center">
  <img src="docs/serving-table.png" width="800" alt="Maple, a calico cat and a creeper at the Serving Table while a pot simmers on the stove.">
</p>

## Requirements

**Minecraft 1.21.1 · NeoForge 21.1.244 or newer**

Install Wayfare, [RPG Dialogue](https://www.curseforge.com/minecraft/mc-mods/rpg-dialogue) (1.1.4+) and [RPG Villagers](https://www.curseforge.com/minecraft/mc-mods/rpg-villagers) (1.3.3+) on both the client and server.

## Playing with other mods

### Recommended optional mods

- **[Farmer’s Delight](https://www.curseforge.com/minecraft/mc-mods/farmers-delight)** - adds the stove, cooking pot and hearty meals like the beef stew in Maple’s order.
- **[Let’s Do: Farm & Charm](https://www.curseforge.com/minecraft/mc-mods/lets-do-farm-charm)** - adds crops, cooking tools and more dishes for guests to order.
- **[Let’s Do: Bakery](https://www.curseforge.com/minecraft/mc-mods/lets-do-bakery-farm-charm-compat)** - adds bread, cakes and jam.
- **[Let’s Do: Candlelight](https://www.curseforge.com/minecraft/mc-mods/lets-do-candlelight-farm-charm-compat)** - adds counters, cabinets and dinnerware for your kitchen.
- **[Let’s Do: HerbalBrews](https://www.curseforge.com/minecraft/mc-mods/lets-do-herbal-brews)** - adds tea, coffee and copper kettles.
- **[Let’s Do: Brewery](https://www.curseforge.com/minecraft/mc-mods/lets-do-brewery-farm-charm-compat)** - adds tavern food and brewing equipment.
- **[Let’s Do: Vinery](https://www.curseforge.com/minecraft/mc-mods/lets-do-vinery)** - adds vineyards, apple presses and wine racks.
- **[Let’s Do: Beachparty](https://www.curseforge.com/minecraft/mc-mods/lets-do-beachparty)** - adds tropical drinks and outdoor seating.

### Compatibility

- **[Punchy!](https://www.curseforge.com/minecraft/mc-mods/punchy)** - animates your hand as you take out, read and put away an Order Ticket.
- **[Hands-On Vanilla](https://www.curseforge.com/minecraft/mc-mods/hands-on-vanilla)** - keeps your ticket in view at the crafting table.
- **[Hands-On Delight](https://www.curseforge.com/minecraft/mc-mods/hands-on-delight)** - shows your ticket while you chop ingredients or use the cooking pot.
- **[Hands-On Let’s Do](https://www.curseforge.com/minecraft/mc-mods/hands-on-lets-do)** - keeps your order visible at supported Let’s Do workstations.
- **[Diegesis](https://www.curseforge.com/minecraft/mc-mods/diegesis)** - lets you drag the ticket and flip between orders at Hands-On workstations.
- **[Serene Seasons](https://www.curseforge.com/minecraft/mc-mods/serene-seasons)** - changes which meals guests prefer throughout the year.

Run `/wayfare menu` to see which dishes your guests can order.

## Settings

Open **Mods → Wayfare → Config** to choose who can visit, how often guests arrive and how long they’ll wait for a meal. To invite land mobs from other mods, add their IDs to `visitorMobs` in `wayfare-common.toml`.

Each visit rolls a wait between `minimumSecondsBetweenVisits` and `maximumSecondsBetweenVisits`. With a table set, `setTableIntervalPercent` changes how much of that wait you use. At the default 25%, an 8–16 minute wait becomes 2–4 minutes. Set it to 100 for the full interval. The shortest wait is one second.

With commands enabled, run `/wayfare status` to check the timer, see if the line is full or find out why visits are paused.

[Changelog](CHANGELOG.md) · [Build guide](DEVELOPMENT.md) · [License](LICENSE)
