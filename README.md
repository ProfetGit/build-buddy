![Build Buddy](https://raw.githubusercontent.com/ProfetGit/build-buddy/main/docs/banner.webp)

<p align="center">
<a href="https://github.com/ProfetGit"><img src="https://raw.githubusercontent.com/ProfetGit/assets/main/buttons/github.webp" alt="GitHub" width="23.96%"></a>
<a href="https://ko-fi.com/profetgit"><img src="https://raw.githubusercontent.com/ProfetGit/assets/main/buttons/kofi.webp" alt="Ko-fi" width="23.96%"></a>
</p>

**Blueprints, made easy.** Load a build, see it as a see-through ghost in your world, and put it up block by block while the screen tells you what to do next. For Minecraft 26.4.1, 26.3, 1.21.1 and 1.20.1 on Fabric, NeoForge and Forge. It runs on your client alone, so it works on any server, and you never need a tutorial to use it.

![Features](https://raw.githubusercontent.com/ProfetGit/build-buddy/main/docs/desc/title-features.webp)

- **Ghost it.** Load a `.litematic` build and it floats where you aim. Scroll to turn it, Shift + scroll to lift it, press M to mirror it, click to lock it down. Grab it by its body and carry it, however big it is.
- **See what's left.** Blocks you got right disappear from the ghost, wrong ones turn red, and a progress bar fills up. A pulsing marker shows the next block, and Layers lets you work one level at a time.
- **Know what to fetch.** The materials list compares what the build needs with your inventory, written as stacks ("3 stacks + 12"). Click a row to light up where those blocks go, or copy the shopping list.
- **Save your own.** Click a build in your world and a box fits round it. Drag the sides, choose whether the ground, trees and plants come along, and save it as a `.litematic`.
- **A library, not a folder.** Previews you can spin, search, tags, and drag a file onto the window to add it.
- **Auto-placing, if you want it.** One press places the ghost block you are looking at, or everything in reach. Off by default, and on a server it asks first.
- **Paste in creative.** In a world you host, press P to drop the whole build in at once. Ctrl+Z puts everything back.
- **It explains itself.** Little hints by the cursor show the mouse button or key for what you can do right now.

<p align="center">
<img src="https://raw.githubusercontent.com/ProfetGit/build-buddy/main/docs/clips/ghost-lock.webp" alt="Aim the ghost, turn it, click to lock it down" width="49%">
<img src="https://raw.githubusercontent.com/ProfetGit/build-buddy/main/docs/clips/auto-build.webp" alt="Auto-placing builds the ghost block by block while the progress bar fills" width="49%">
<img src="https://raw.githubusercontent.com/ProfetGit/build-buddy/main/docs/clips/smart-pick.webp" alt="Smart Pick: click a build and a box fits round it" width="49%">
<img src="https://raw.githubusercontent.com/ProfetGit/build-buddy/main/docs/clips/materials.webp" alt="The Materials list in stacks, with gold boxes in the world showing where a block goes" width="49%">
</p>

![How to use](https://raw.githubusercontent.com/ProfetGit/build-buddy/main/docs/desc/title-how-to-use.webp)

The first time you play, a small card reminds you of the keys. Press **J** any time for a short lesson on every tool. An empty Library has an "Add a sample house" button so you can try it straight away.

Tap **V** to start or stop editing. Hold **V** to open the wheel: Library, Edit, Layers, Build, Materials and Save.

Put your builds in `config/buildbuddy/blueprints` or the game's `schematics` folder, open the Library, and click one. It follows your crosshair: scroll to turn, Shift + scroll to lift, **M** to mirror, click to lock it. To move it later, tap **V** and drag an arrow or the ring, or press on the build and look where you want it.

**Ctrl+Z** undoes and **Ctrl+Y** redoes. **H** hides every ghost. **Delete** removes the one you are on. You can rebind the keys in Controls.

To save a build, hold **V**, choose Save, and click the build you want. Right click to save it.

![Compatibility](https://raw.githubusercontent.com/ProfetGit/build-buddy/main/docs/desc/title-compatibility.webp)

- Minecraft Java 26.4.1, 26.3, 1.21.1 and 1.20.1 on Fabric, NeoForge and Forge. NeoForge on 1.20.1 uses the Forge file.
- Quilt on 26.3, 1.21.1 and 1.20.1, with the Fabric file.
- On Fabric and Quilt, [Fabric API](https://www.curseforge.com/minecraft/mc-mods/fabric-api) is required: it serves the mod's art and sounds. NeoForge and Forge need nothing else.
- Works with Sodium, and with Iris shaders (checked with Complementary).
- Client side only. Nothing has to be installed on a server.

![Installation](https://raw.githubusercontent.com/ProfetGit/build-buddy/main/docs/desc/title-installation.webp)

Put the Build Buddy jar for your game version and loader in your `mods` folder, with Fabric API on Fabric and Quilt. Builds go in `config/buildbuddy/blueprints`, or in the game's `schematics` folder where Litematica keeps them.

![Good to know](https://raw.githubusercontent.com/ProfetGit/build-buddy/main/docs/desc/title-good-to-know.webp)

- Auto-placing uses the game's own block placing, at your normal reach and at most 20 blocks a second, and you can see your arm swing. Some servers don't allow building aids, so on a server it asks first and remembers your answer for that server. Check the server's rules before you turn it on.
- Chest contents and mobs are not saved with a build. Sign text is kept.
- Pasting only works in creative, in a world you host. On other servers the game's command limits make a build of any size impractical, so use the ghost and the progress bar there.

![More from Profet](https://raw.githubusercontent.com/ProfetGit/build-buddy/main/docs/desc/title-more-from-profet.webp)

<!-- promo:start -->
<p align="center">
<a href="https://www.curseforge.com/minecraft/mc-mods/tidy-pockets"><img src="https://raw.githubusercontent.com/ProfetGit/assets/main/promo/tidy-pockets.webp" alt="Tidy Pockets: One click. All sorted. Client side." width="49%"></a>
<a href="https://www.curseforge.com/minecraft/mc-mods/travelers-lantern"><img src="https://raw.githubusercontent.com/ProfetGit/assets/main/promo/travelers-lantern.webp" alt="Traveler's Lantern: Your light. Hands free. Client or server." width="49%"></a>
<a href="https://www.curseforge.com/minecraft/mc-mods/far-out-zoom"><img src="https://raw.githubusercontent.com/ProfetGit/assets/main/promo/far-out-zoom.webp" alt="Far Out Zoom: The horizon, up close. Client side." width="49%"></a>
<a href="https://www.curseforge.com/minecraft/mc-mods/having-a-blast"><img src="https://raw.githubusercontent.com/ProfetGit/assets/main/promo/having-a-blast.webp" alt="Having a Blast: One boom. Bouncy blocks. Client or server." width="49%"></a>
</p>
<!-- promo:end -->

![Support](https://raw.githubusercontent.com/ProfetGit/build-buddy/main/docs/desc/title-support.webp)

Build Buddy is free. If it saves you some building time, a coffee helps fund the next update.

[![Support me on Ko-fi](https://raw.githubusercontent.com/ProfetGit/assets/main/kofi-banner.webp)](https://ko-fi.com/profetgit)

Want your own server to play on with friends? My BisectHosting affiliate link gives you 25% off the first month, and I get a small commission.

[![Get 25% off your first month at BisectHosting](https://raw.githubusercontent.com/ProfetGit/assets/main/bisecthosting-banner.webp)](https://url-shortener.curseforge.com/Pp2BN)

![License](https://raw.githubusercontent.com/ProfetGit/build-buddy/main/docs/desc/title-license.webp)

All rights reserved, with permissions: you can use it anywhere, include it in modpacks with credit, and show it in videos. Full terms: [LICENSE](https://github.com/ProfetGit/build-buddy/blob/main/LICENSE).

Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.

![](https://raw.githubusercontent.com/ProfetGit/build-buddy/main/docs/desc/divider.webp)
