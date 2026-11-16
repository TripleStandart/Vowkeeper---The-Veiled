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

## Step 8 · Bind a vow

1. Click **Binding**, then click one of your graded vows on the right (set stars on the card if it has none).
2. Hold **HOLD TO CHANT** (or Space). The words light up one by one.
   **You should see** a golden flash and a toast "Bound: ...", and a small lit candle on the Vow Altar.
3. Tick that task off in Super Productivity and wait up to a minute.
   **You should see** the candle go out with smoke. Press K: the reveal shows "BOUND VOW KEPT" with the chip
   "Bound by mantra +10%". Right-click the Votary again and click **Speak** on "Closing words" to remove the stub.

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
2. Right-click him: three rites, binding, his wares. **Farewell** sends him away and leaves you a Litany line.

## Settings

- `config\vowkeeper_veiled.json`: the Pilgrim's chances, `stayDays` (in-game days he stays at most, 0.1-2), `leaveAfterVowSeconds`, altar blocks, candles on/off, particles, test commands.
- `saves\<world>\vowkeeper_veiled\<your-uuid>.json`: your Litany, bindings and pledges. `world.json`: each Votary's Devotion and the candle places.

## German

Set Minecraft to Deutsch (Options > Language) and The Veiled follows: screens, messages and the mantra lines.
Or put `"language": "de_de"` in `config\vowkeeper_veiled.json`.

## Troubleshooting

| You see | Do this |
| --- | --- |
| Villager never takes the altar | He must be unemployed (no other workstation) and it must be day. Break and replace the altar. |
| "No vows to bind here" on the screen | Vowkeeper isn't loaded, or it isn't linked to Super Productivity yet (press K once). |
| "Waiting for your vows to be read again" | Super Productivity was read more than 2 minutes ago. Leave the screen open a few seconds and try again. |
| A crash or "Something went wrong" | Send `logs\latest.log` from the instance folder (Prism: right-click the instance > Folder). |
