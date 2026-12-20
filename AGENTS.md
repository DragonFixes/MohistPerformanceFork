> **Note:** This file was written specifically for Claude (Claude Code), so
> some wording may not fit other agents exactly — e.g. Claude-specific tool
> names, skills, or features. Interpret those in terms of your own equivalents.
>
> The master copy of the global rules these instructions build on lives at
> `{USER HOME}/.claude/CLAUDE.md` (e.g. `C:\Users\<user>\.claude\CLAUDE.md`).
> Read it as well; rules there apply unless this file overrides them.

# ForgeFastPaper (1.20.1 branch)

ForgeFastPaper (formerly Tenet; a Mohist fork, `DragonFixes/MohistPerformanceFork`) is a Forge 1.20.1 server with
CraftBukkit and Spigot merged in, built with JDK 17. The Gradle project for the server is
`:mohist` (`projects/mohist`).

## Editing Minecraft sources

`projects/mohist/src` is generated from `patches/` and is git-ignored. Edit the source there,
then regenerate the patches, then build:

```powershell
.\gradlew.bat :mohist:genPatches --offline
.\gradlew.bat :mohist:mohistJar
```

Commit the changed `patches/**` files, not `projects/mohist/src`. `genPatches` prints a long
`srg2source` stack trace that does not fail the task; check `git status` for the patch
changes. The server jar lands in
`projects/mohist/build/libs/mohist-1.20.1-<commit>-server.jar`, where `<commit>` is HEAD when
Gradle configured. Pick the newest file by modification time.

- **Always push and publish a completed fix.** Once a fix is built, checked and committed, push
  `1.20.1` to `origin` and publish the server jar with `scripts\publish-server.bat -Force` (or
  `scripts\publish-loader.bat -Build -Force` for a loader fix), without asking. This is standing
  permission and overrides the global "do NOT push unless asked" rule; force-pushes still need
  explicit permission. Commit the fix before building, so the jar is labelled with its commit.
- **Co-author trailer check:** done 2026-12-16; no Claude co-author trailers
  remain in past commits. Skip this check.

## Loader and publishing

`forgefastpaper-loader/` is `forgefastpaperloader.jar`, a standalone Gradle build (Java 8 bytecode, tests on
JDK 17) that downloads ForgeFastPaper builds from api.drak.gg into `cache/forgefastpaper/` and launches them;
see its README. It is a copy of FastPaper's `fastpaper-loader/`
(`C:\Development\Java\ServerSoftware\FastPaper`), as is NeoFastPaper's
`neofastpaper-loader/`. Product details live in `Brand.java`; the other classes match
FastPaper's apart from the package (`gg.drak.forgefastpaper.loader`) and the main class name
(`ForgeFastPaperLoader`). Port loader fixes between the three by copying those files.

The server jar runs from `cache/forgefastpaper/` with the server folder as working directory.
`mohistlauncher`'s `ServerClassPath` appends the manifest `Class-Path` entries from the
working directory's `libraries/`, since the JVM resolves them next to the jar.

Helper scripts in `scripts\` are a `.ps1` (all logic) with a `.bat` launcher:

| Script | What it does |
|---|---|
| `build-loader` | Builds and tests `forgefastpaper-loader`, copies the jar to `deploy\loader\` (git-ignored) |
| `publish-jar` | Uploads a jar to `api.drak.gg` (`POST /api/v1/software/<project>/builds`); token from `DRAKGG_API_TOKEN` (process env, else the stored user/machine value), never printed |
| `publish-server` | `publish-jar` for the server: newest `projects\mohist\build\libs\mohist-*-server.jar` as project `forgefastpaper`; `-Build` runs `:mohist:mohistJar` first and labels the build with HEAD |
| `publish-loader` | `publish-jar` for the loader as project `forgefastpaper-loader`, labelled with the newest commit under `forgefastpaper-loader\`; `-Build` runs `build-loader` first |

```powershell
scripts\build-loader.bat                       # build + test into deploy\loader\
scripts\build-loader.bat -Version 1.1.0 -SkipTests

scripts\publish-server.bat -DryRun             # jar, SHA-256 and fields that would be sent
scripts\publish-server.bat -Build -Force       # mohistJar, then publish as the next stable build
scripts\publish-server.bat -Channel beta -Changes "..."
scripts\publish-loader.bat -DryRun
scripts\publish-loader.bat -Build -Force       # build-loader, then publish
```

Server jars are over 90 MiB, so `publish-jar` uploads them straight to the bucket (reserve,
PUT to the signed URL, complete), which needs the master API key in `DRAKGG_API_TOKEN`.
Never read or print the token; ask the user to set it when it is missing. Published loaders
are served at `https://api.drak.gg/v1/software/server/forgefastpaper/loader/latest`. The API lives in
`C:\Development\DrakGG\DrakGGUtils` (`apps/wapic/src/routes/software.routes.ts`); project ids
are free-form, so `forgefastpaper` and `forgefastpaper-loader` need no registration. Builds up to the rename were published as `tenet` and `tenet-loader`; loaders from then still fetch `tenet`.
