# Changelog

## 0.9.0

Wayfare now has **1,000 stories** and **14,332 unique lines of dialogue**. [Meet the regulars](README.md#meet-the-regulars) or [see who’s on duty](README.md#guard-personalities).

### Friends and regulars

- Rewrote the way guests talk about the weather, arrive with friends and say goodbye at sunrise. Each personality has its own lines.
- Added 72 guest stories that play out over three visits. There are two decisions in each story and four possible endings.
- Added 42 stories for pairs of visitors and expanded the original 12. Friends and rivals can chat while they wait, tell you different sides of the same outing and bring it up when they visit alone.
- You can ask about a mutual friend and pass along a hello. If the two meet again first, they’ll catch up in person.
- Best Friends and Favorites can stop by between orders in Survival. They might bring you a snack or stay to talk. There’s no ticket, payment or patience penalty.
- Regulars can ask for a favorite dish or something you made recently. Ask which ingredients they dislike, or hold a different meal and offer them a surprise.
- A Favorite can give you a named keepsake with a message about why they chose it.
- Wolves sometimes tilt their heads. Shy guests may glance away, and an excited animal can hop when you make them happy.

### Around the village

- Added 114 continuing stories for villagers, children and guards. Adults talk about their own work more often. Guards have different stories depending on their personality.
- The 58 village errands now have 200 different requests. Items, quantities, hunts and delivery distances vary. Villagers ask for help with their trade, and each guard personality has four requests of its own.
- When you come back from a hunt or a delivery, you can tell the person who sent you what happened. Ask them about it later to hear how things turned out.
- Harder errands pay more emeralds. The person asking also offers a gift from their own supplies. You can see both rewards before you accept.
- Wayfare remembers recent requests and skips hunts on Peaceful. Existing notes keep their original terms, even if you need a new copy.
- When a villager or guard dies, their errand ends and the space opens up for another one. Their name is crossed out on the note.
- Hold on to that note. If you show it to a neighbor who knew them, they may tell you why the errand mattered.

### Fixes and settings

- Paused the wait for all your guests during Wayfare conversations, including while you read or choose a reply.
- Kept unfinished village conversations through player deaths, job changes and children growing up.
- A story shared by two guests advances once per outing, even if you hear both sides.
- Added **Social visits (%)** to the settings. The default is a 22% chance between orders when a close enough friend is available. Set it to 0 to turn it off.

## [0.8.1](https://github.com/lexo07/Wayfare/releases/tag/v0.8.1)

### Features

- Expanded guest conversations from 96 to 500 stories. What you hear depends on the visitor, your friendship and what’s happening around you.
- Guests can ask about your day and check in next time. When two friends visit together, you can hear both sides of the same story.
- Close friends can leave you messages. Flip past your orders on the Order Ticket to read the last eight.
- Added conversations and friendship hearts for villagers, children and guards. Talk on different days, follow up on a story or help with an errand to earn hearts.
- You can talk to villagers and trade with them without RPG Villagers. Wayfare still requires RPG Dialogue 1.1.4 or later in the 1.x series.
- Added 58 errands, including six for village guards. Gather supplies, deliver messages or hunt mobs. Visit again later to hear how it went.
- Carry up to three errands at once, with no time limit. Each one gets its own handwritten note. A gold **!** marks a new request and a green **?** shows where to turn it in.
- Drag a note sideways, click it or press **Space** to turn it over. The back shows your progress, payment and where to return.
- Right-click a note to read it. If you lose it, ask the villager or guard who gave it to you for another copy. You keep your progress.
- Wayfare can pick up supported unfinished errands after you remove RPG Errands.
- With Guard Villagers installed, sneak and right-click a guard with an empty main hand. Ask them to escort you, guard a spot or return to their post. Willing guards can follow you without Hero of the Village. Some may refuse.
- Added a Village settings tab for errands, markers, guard conversations, patrols and escorts.
- The Order Ticket now looks like handmade paper. Notes and tickets rustle when you pick them up, bend them or turn a page.
- With Punchy installed, the ticket sways as you sidestep and settles back into your hand when you land.

### Bug Fixes

- Fixed friendship hearts sometimes missing when you opened a conversation.
- Fixed villagers repeating a follow-up you’d already heard and guests forgetting your answer if you skipped a visit.
- Rewrote unclear greetings, conversations and requests. Errand notes now match what the villager asked for.
- Fixed JEI items and controls covering the Order Ticket at crafting tables and other workstations.

## [1.7.3](https://github.com/lexo07/Wayfare/releases/tag/v1.7.3)

### Serving Table

- Setting a Serving Table now attracts guests without a bed, including in Creative.
- Fixed the first visit ignoring your settings. Changing the interval also updates the current countdown. Check it with `/wayfare status`.
- Up to three visitors now line up in front of the table. The next guest waits until the one ahead finishes eating.
- Guests take turns calling out their orders so you can read the words above their heads.
- Fixed visitors getting stuck on paths, snow and lower slabs.

### Conversations and rewards

- Added 96 conversations with follow-up questions. Returning guests remember which advice you gave them.
- Guests have new lines for ordering, waiting, trading and making up after a rough start.
- Added 84 optional goodbye exchanges. You can check in with a shy guest, tease a friend or apologize for a long wait.
- Extra servings, difficult meals and tips now pay out in items that fit the visitor.

## 1.7.2

- Order Tickets render faster in either hand with Punchy! installed.
- Turning back to an order reuses the previous page. Ingredient counts still update as you cook.

## 1.7.1

- Right-click a ticket in either hand to free your cursor. Click the printed arrows to turn pages, click ingredients to see their recipes and use the mouse wheel to scroll.
- The order number and visitor’s name now sit together in the middle of the ticket header.

## 1.7.0

- Visitors walk up to you or your Serving Table and head home after their meal.
- Guests are less likely to order a dish you’ve just served.
- Hold an Order Ticket in either hand and right-click to take a closer look. With Punchy! installed, the ticket follows your hand as you draw it and put it away.
- Payment goes straight into your inventory. If you’re out of space, the rest lands at your feet.
