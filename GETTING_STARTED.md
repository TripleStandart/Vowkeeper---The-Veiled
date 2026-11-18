# The Veiled: getting started

The Veiled is an add-on for Vowkeeper. GitHub builds it for you; each step says what you should see afterwards.

## Get the jar

1. Open the repository on GitHub and click **Releases** (right side).
2. Download `vowkeeper-veiled-<version>.jar` from the newest release.
   **You should see** the file in your Downloads folder.

To build it yourself instead: install Java 25, run `.\gradlew.bat build` in this folder (Vowkeeper's source in
`deps\vowkeeper` is built along with it), and take `build\libs\vowkeeper-veiled-<version>.jar`.

## Step 6 · Install in Prism Launcher

1. In Prism, select your Minecraft 26.3 Fabric instance, click **Edit** > **Mods** > **Add file**.
2. Pick the downloaded `vowkeeper-veiled-<version>.jar`. Keep `vowkeeper-1.3.0.jar` and Fabric API in the list.
   **You should see** three enabled mods: Fabric API, Vowkeeper, Vowkeeper: The Veiled.
3. Start the instance.

## Step 7 · Meet a Votary

1. Open a world (creative is easiest for testing). Find or spawn an unemployed villager (spawn egg).
2. Place a **Vow Altar** next to him. Wait up to a minute (in daylight).
   **You should see** green sparkles over him, then a midnight-blue robe with gold trim and a hood with no face.
   If he ignores an altar you placed before installing The Veiled, break it and place it again.
3. Right-click him.
   **You should see** the rite screen: "THE VOTARY", "Acolyte", rites on the left, your vows on the right.

## Step 8 · Kindle a vow into a candle

1. Craft Vow Candles (candle + gold nugget gives 2) or, in creative, type `/give @s vowkeeper_veiled:vow_candle 4`.
   Hold one in your main hand.
2. Right-click the Votary. Click **Kindling**, then one of your graded vows on the right.
   **You should see** above the vow text a line with your candle: "Vow Candle I - power +15 %".
3. Hold **HOLD TO CHANT** (or Space). The words light up one by one.
   **You should see** a golden flash and "Kindled: ... - place the candle on a Vow Altar". The candle in your hand is
   now coloured (by difficulty), glows, and its tooltip shows "Kindled Vow Candle I", the vow and the deadline.
4. Right-click the top of the Vow Altar with it.
   **You should see** "It burns on the Altar..." and a single tall candle with a flame and rising runes.
   With Jade installed, look at it: name, level, your vow, deadline, and what keeping or missing does.
5. Tick that task off in Super Productivity. You don't need to go anywhere; wait up to a minute.
   **You should see** the flame go out. Press K: the reveal shows "KINDLED VOW KEPT", "The candle rises to level II",
   and the chip "Candle I on the Altar +15%". Right-click the candle with an empty hand: it's yours again, blank, level II.
6. To see the other outcomes: kindle a vow and keep the candle in your inventory (kept = half, missed = candle lost),
   or leave it on the Altar past a deadline (it stays and falls a level).

## Step 8b · Try the boons, tolls and Vesper

1. Type `/veiled boon 3 3`. **You should see** a green chat line "Forge Ember: Haste 6 min, Fire Resistance 3 min,
   3 Emerald..." and the effects in your inventory screen.
2. Type `/veiled boon 3 3 lost`. **You should see** a red line "Cold Wax: Slowness 4 min, Weakness 4 min" (double, as if
   the candle was lost).
3. Type `/veiled vesper 5`. **You should see** a violet figure with seven small flames over her head appear a few
   blocks away, and her greeting in chat. Right-click her: the normal trading screen with 9 wonders for emeralds.
4. Hit her once. **You should see** her vanish in violet smoke.

## Step 8c · Change the words

1. Press Esc in the game, then open the instance folder (Prism: right-click the instance > **Folder**), then `config`.
2. Open `vowkeeper_veiled_story.json` in Notepad. Change `"mantra"` under `"en_us"` to e.g.
   `"{opening} Hear my oath: {vow}, {weight}, {when}. {closing}"` and save.
3. In the game, type `/veiled reload`. **You should see** "The Veiled re-read its story, candles and Vesper files."
4. Open a Votary's screen and pick a vow. **You should see** the new wording in the mantra.
   If the chat says "Couldn't read ...", a comma or quote is missing; your file was saved as `.broken`.

## Step 9 · Try a pledge

1. Carry 3 iron ingots (for an easy or medium vow). Pick **Votive Offering**, pick a vow, click the iron icon.
   **You should see** under it what keeping and breaking do. Chant.
2. The iron leaves your inventory. When the vow is kept, it comes back with +15 % Favor.
3. To try higher ranks quickly, stand next to the Votary and type `/veiled devotion 150`. **You should see** him become an
   Oracle (more gold motes, level badge), and Twin Seal and Omen unlock.

## Step 10 · Call the Pilgrim (for testing)

1. Stand outside on the surface and type `/veiled pilgrim`.
   **You should see** "A bell tolls far away..." and, 24 to 40 blocks away, a black-robed figure with two soul-fire
   lanterns circling him. Normally he comes at most once a day by himself, after 15 minutes of play.
2. Right-click him: three rites, Kindling, his wares. **Farewell** sends him away and leaves you a Litany line.

## Settings

- `config\vowkeeper_veiled_story.json`, `..._candles.json`, `..._vesper.json`: the words, boons and tolls, Vesper's wares (see the README).
- `config\vowkeeper_veiled.json`: the Pilgrim's chances, `stayDays` (in-game days he stays at most, 0.1-2), `leaveAfterVowSeconds`, altar blocks, candles on/off, particles, test commands.
- `saves\<world>\vowkeeper_veiled\<your-uuid>.json`: your Litany, kindled vows and pledges. `world.json`: each Votary's Devotion and the book of all kindled candles.

## German

Set Minecraft to Deutsch (Options > Language) and The Veiled follows: screens, messages and the mantra lines.
Or put `"language": "de_de"` in `config\vowkeeper_veiled.json`.

## Troubleshooting

| You see | Do this |
| --- | --- |
| Villager never takes the altar | He must be unemployed (no other workstation) and it must be day. Break and replace the altar. |
| "No vows to kindle here" on the screen | Vowkeeper isn't loaded, or it isn't linked to Super Productivity yet (press K once). |
| "Waiting for your vows to be read again" | Super Productivity was read more than 2 minutes ago. Leave the screen open a few seconds and try again. |
| "Hold a Vow Candle in your hand to kindle a vow." | Put a blank Vow Candle in your main hand, close the screen and right-click the figure again. |
| A candle won't go on the Altar | Only a candle with an open vow of yours burns there, and only on the Altar's top. |
| A crash or "Something went wrong" | Send `logs\latest.log` from the instance folder (Prism: right-click the instance > Folder). |
