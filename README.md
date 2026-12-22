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

Once you’ve set your spawn at a bed in the Overworld, look for a visitor with a speech bubble. Right-click to find out what they’d like and what they’ll pay. If you agree to cook, you’ll get an **Order Ticket** with the dish, ingredients and number of servings.

You can read the ticket in either hand. Put it in your offhand to keep the recipe in view while you cook. Ingredients you already have show up in green.

<p align="center">
  <img src="docs/order-ticket.png" width="800" alt="Avery’s order for fried rice held in the offhand. The carrot count is green.">
</p>

Right-click to bring the ticket closer and free your cursor. Use the arrows at the bottom to flip between orders and the mouse wheel to scroll through longer recipes.

If an ingredient has a little arrow beside it, click it to see how to make it. Click the dish at the top to go back. You can also right-click an ingredient to see substitutes. Click outside the ticket or press Esc to put it down.

Each guest has a row of friendship hearts under their portrait. Serving their meal on time helps fill it. Regulars can ask for their usual and pick up conversations from earlier visits. Wayfare includes over 3,000 lines of dialogue.

You can serve guests wherever you meet them. If you’d like to run a little restaurant, put a **Serving Table** near your kitchen and right-click it with an empty hand to lay out the cloth. You’ll get more visitors, sometimes in groups of three. They’ll walk right up to the table. Once they’ve eaten, they’ll pay you and head back out.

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

[Changelog](CHANGELOG.md) · [Build guide](DEVELOPMENT.md) · [License](LICENSE)
