# Sync profile search

[![Build](https://github.com/Krokette/revanced-sync-profile-search/actions/workflows/build.yml/badge.svg)](https://github.com/Krokette/revanced-sync-profile-search/actions/workflows/build.yml)

[ReVanced](https://revanced.app) patches for **Sync for Reddit v23.06.30-13:39** (free version,
`com.laurencedawson.reddit_sync`):

| Patch | What it does |
|---|---|
| **Search hidden profile posts** | When a profile shows "This user has no posts", or only posts on the user's own page while their karma says there are many more, Sync offers a **Search** button that finds their posts with a search of `u/<user>` |
| **Search posts from profiles** | Adds **Search posts on Reddit** to the Profile sheet of every profile, to run that same search whenever you want |

It works next to the official ReVanced patches and the other Sync bundles
([Sync fixes](https://github.com/Krokette/revanced-sync-fixes),
[Sync share links](https://github.com/Krokette/revanced-sync-share-links)).

## Install

1. In ReVanced Manager, go to **Patches**, tap the **pencil icon** (bottom right), then **Add patches** →
   **Enter URL**, and paste:

   ```
   https://raw.githubusercontent.com/Krokette/revanced-sync-profile-search/main/bundles/stable.json
   ```

   Use this link, not the `.rvp` file: Manager reads it to find each new release.
2. Patch Sync v23.06.30-13:39 again with the same patches as before, and turn on **Search hidden profile posts**
   and **Search posts from profiles** (each works on its own). To turn one off, patch again without it.
3. Install. Sync updates in place and keeps your accounts and settings, as long as the same Manager patched it
   before.

If a patch says it couldn't find what it expected, the APK isn't the free Sync v23.06.30-13:39. Each patch checks
the code it changes and stops rather than patching the wrong place.

## Why profiles look empty, and what the patches do

Since June 2025, Reddit lets people hide their posts and comments from their profile ("Curate your profile"), for
every community or only some. The profile then returns nothing, or only the posts made on the user's own page
(`u/<user>`): `/user/<user>/submitted.json` comes back empty while `/user/<user>/about.json` shows thousands of
post karma. The posts are still in their communities, and Reddit's search finds them.

Sync dates from 2023 and only knows the profile, so it says "This user has no posts". **Search hidden profile posts**
changes two things, on the **Overview** and **Submitted** tabs of a profile:

- **Empty profile**: the snackbar "This user has no posts" keeps its text, and its **Retry** button becomes
  **Search**. Pull down to reload the profile, as before.
- **Only posts from the user's own page**: when the profile shows fewer than 25 posts, all on `u/<user>`, and their
  post karma is at least 500 more than those posts' scores (and more than those scores), a snackbar says
  "u/<user>'s other posts may be hidden from this profile" for 10 seconds, with the same **Search** button. Once per
  profile screen.

**Search** opens Sync's own search screen for `u/<user>`, across all of Reddit.

**Search posts from profiles** lets you run that search on any profile, when you want: tap the section chip at the
top of the profile (**Overview ▾** by default), or the profile's title in the header, to open the **Profile** sheet, and
tap **Search posts on Reddit** at the bottom, under Overview, Comments, Submitted and the others.

## Build

```
./build.sh
```

Needs a JDK 17 or newer and curl. It downloads the pinned compilers into `.tools/` (checked by SHA-256), runs the
tests and writes `build/patches.rvp`. The extension compiles against stubs of the Android and Sync classes it calls
(`extension/stubs`), which are never packaged.

With the original Sync APK at hand, also run `test/check-apk.sh sync.apk`: it checks that every icon and text the patches
use really is in the app. Sync's APK keeps the names of many icons whose files are empty, and showing one crashes the app.

## License

GPL-3.0, like the ReVanced patcher it builds on. See [LICENSE](LICENSE).
