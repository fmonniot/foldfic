# Foldfic

An Android app to find fanfiction on [AO3](https://archiveofourown.org) and
[FanFiction.net](https://www.fanfiction.net), save it to the phone, and read it offline.
It is laid out for foldables, and for the Galaxy Z Fold 8 in particular.

| Unfolded | |
| --- | --- |
| ![Library beside a story](docs/library-inner.png) | ![Two pages side by side](docs/reader-inner.png) |

| Cover screen | Half open on a table |
| --- | --- |
| <img src="docs/library-cover.png" width="320" alt="Library"> | <img src="docs/reader-tabletop-dark.png" width="380" alt="Text above the fold, page buttons below"> |

## Install

Download the APK from [Releases](../../releases) on the phone and open it. Foldfic needs Android 13 or later.

## Use

- **Find:** the Browse tab opens either site. Its search box searches the selected site, or opens a pasted link.
  Find in page works on the page you're on.
- **Save:** tap Save on a story page, or share a story link to Foldfic from another app. Saving continues in the background.
- **Read:** everything in the Library works offline, and can be searched by title, author, fandom, summary, or tag.
  Chapters you've read to the end get a tick.
- **Update:** fetches new chapters. The sort menu can check every unfinished story at once.

Finding and saving need a connection. Images inside stories are not saved, and there is no sign-in,
so stories that AO3 limits to members can't be saved.

## On a foldable

- Unfolded, the library shows next to the open story, and the reader shows two pages.
- Half open like a book, pages split at the fold. Half open on a table, the text sits above the fold and the page buttons below it.
- Folding or unfolding keeps your place to the word, and keeps the page open in Browse.

## How saving works

Neither site has a public API, and FanFiction.net turns away ordinary download tools. Foldfic loads
pages in an off-screen WebView that shares cookies with the Browse tab, one page at a time with a pause
between them. When a site asks for proof that you're a person, Foldfic does not try to get around it.
The story is marked, and you pass the check yourself in Browse.

An AO3 work is one page load. A FanFiction.net story is one page load per chapter.

The parsing is in [`site/StoryPage.kt`](app/src/main/java/io/github/fmonniot/foldfic/site/StoryPage.kt),
which is the place to look if a site changes its pages.

## Build

```sh
./gradlew assembleDebug        # installs alongside the release as a separate app
./gradlew testDebugUnitTest
./gradlew testDebugUnitTest -Proborazzi.test.record=true   # also writes screenshots to app/build/screens
```

`./gradlew connectedDebugAndroidTest` checks page loading in a real WebView, so it needs a phone or a hardware-accelerated emulator.

Release builds are signed when `FOLDFIC_KEYSTORE` (a path) and `FOLDFIC_KEYSTORE_PASSWORD` are set.
Android only installs an update signed with the same key as the installed app.
