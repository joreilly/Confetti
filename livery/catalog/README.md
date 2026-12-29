# Conference-styled Confetti, with Livery

An exploration of adopting [Livery](https://github.com/yschimke/livery) (server-driven Remote
Compose templates) in Confetti: each conference gets its own look for headers, sessions,
speakers and promotions, across form factors, and the look can change without an app release.

Three catalogs are designed here: the **Confetti** base (the app's own purple, orange and blue,
tonal Material cards), which every conference without designs of its own draws; **droidcon**
(dark, terminal-flavoured, Android green); and **KotlinConf** (the Kotlin gradient, soft corners,
a gradient that drifts on the player's clock).

The base catalog also holds looks made for some conferences, picked by their designs' audience
(Livery's `audience`, matched against the `conference` fact every slot sends):
**Android Makers** (`conference=androidmakers*`: cream cards, a coral band, the time in a stub)
and **DevFest** (`conference=devfest*`: outlined cards under the four-colour bar). A new
conference's look is a design like these, with no app change; see AGENTS.md.

Every query also carries the device's form factor (`form`: `phone`, `tablet`, `watch`, `tv` or
`car`), so a design with an audience of `form=tablet` (or `conference=devfest*` and `form=tablet`
together) draws only there.

**The source is always Kotlin.** Every design is a `@RemoteComposable` function in
`livery/catalog/src/main`; a `.rc` document is build output (`build/livery/captured/`, and the
APK's bundled catalogs) or lives on the `livery-templates` branch the workflow publishes. Neither
`.rc` files nor renders are committed: a design change in a pull request is a Kotlin diff, and its
pictures are the preview renders (below, from the `livery-templates` branch).

| | Confetti (base) | droidcon | KotlinConf |
| --- | --- | --- | --- |
| Header | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/confetti-header-in-app.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/droidcon-header-in-app.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/kotlinconf-header-in-app.png) |
| Session | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/confetti-session-in-app.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/droidcon-session-in-app.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/kotlinconf-session-in-app.png) |
| Speaker | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/confetti-speaker-in-app.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/droidcon-speaker-in-app.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/kotlinconf-speaker-in-app.png) |
| Promotion | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/confetti-promo-in-app.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/droidcon-promo-in-app.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/kotlinconf-promo-in-app.png) |
| Launcher widget | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/confetti-session-launcher.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/droidcon-session-launcher.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/kotlinconf-session-launcher.png) |
| Wear widget (large) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/confetti-session-wear-large.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/droidcon-session-wear-large.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/kotlinconf-session-wear-large.png) |
| Wear widget (small) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/confetti-session-wear-small.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/droidcon-session-wear-small.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/kotlinconf-session-wear-small.png) |

### Light, dark and Material 3 dynamic colour

Every colour in a design is a `theme.*` role, so a mode or a palette is data pushed beside the
slot's data, never a new document:

- **Light and dark.** Each catalog has a theme pack per mode (`confetti-light`, `droidcon-dark`,
  … in `catalogs/<series>/themes/`). A slot picks the
  one matching the app around it, judged from its `MaterialTheme`, so Confetti's own light or dark
  setting wins over the system's.
- **Material 3 dynamic colour.** When the user has dynamic colour on (`ConferenceMaterialTheme`
  sets `LocalDynamicColorInUse`), a slot pushes their `MaterialTheme.colorScheme` instead
  (Livery's `ColorScheme.toLiveryTheme()` from `livery-compose-material3`, one mapping for the
  app and these renders). Each
  conference keeps its layout and takes the user's wallpaper colours.
- **The rest of the app.** A conference's theme pack colours Confetti's own UI too
  (`LiveryTheme.kt` in `:livery:android`): it seeds the Material scheme in place of the server's
  `themeColor`, then lays the roles that come with their pairing over it (primary and onPrimary,
  onSurface, onSurfaceVariant, and `surface` as `surfaceContainerHigh`, the inverse of
  `toLiveryTheme()`). A conference on the base catalog keeps its own `themeColor`, and the base
  designs take that scheme instead of Confetti's purple, so they match the screen around them.
- **Type.** A series' headings (Material's display, headline and title styles) take the face its
  designs ship (Poppins, Space Mono), read from the catalog's own font files through Livery's
  `LiveryResources.typefaces`. Body and label text keep the platform's, and only the family
  changes, so no layout moves. The base catalog ships no face, so its conferences keep the
  platform's.

Changing the mode or the wallpaper recolours a slot live, without restarting its document.

| | Light | Dark | Dynamic (teal wallpaper) |
| --- | --- | --- | --- |
| Confetti | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/confetti-session-in-app-light.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/confetti-session-in-app-dark.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/confetti-session-in-app-dynamic-teal-light.png) |
| droidcon | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/droidcon-session-in-app-light.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/droidcon-session-in-app-dark.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/droidcon-session-in-app-dynamic-teal-light.png) |
| KotlinConf | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/kotlinconf-session-in-app-light.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/kotlinconf-session-in-app-dark.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/kotlinconf-session-in-app-dynamic-teal-light.png) |

### In the app

The real Android path (`:livery`'s `LiveryComponentsTest`): the catalogs bundled into the
module's assets by `BuildLiveryCatalog`, picked by conference series, filled through the contract
and played in place of Confetti's row. droidcon and KotlinConf draw their own designs, and a
conference with no series (`fosdem2025`) draws the base catalog.

### An admin's change, as data

The same droidcon documents with a different theme pack (a venue blue for droidcon Berlin): no
new capture, no app release, just values.

| droidcon (catalog theme) | droidcon, Berlin theme pack |
| --- | --- |
| ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/droidcon-header-in-app.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/droidcon-header-in-app-berlin-theme.png) |
| ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/droidcon-session-in-app.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/droidcon-session-in-app-berlin-theme.png) |
| ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/droidcon-speaker-in-app.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/droidcon-speaker-in-app-berlin-theme.png) |

## How it fits together

```
livery/contracts/   Contracts.kt: the contracts, typed (KMP: Android, iOS, JVM, wasm)
        │  used by both sides
        ├── livery/catalog/   designs as @RemoteComposable functions (rc-players' CMP fork of
        │                     remote-creation-compose), captured to .rc on the JVM at build time
        │       └── catalogs/<series>/  each series' hand-edited data only: themes, placements,
        │                     asks, projections, experiments, fonts. The build adds the captured designs and
        │                     contracts in build/livery/captured/<series>/, what `livery build`
        │                     publishes to the livery-templates branch
        │
        ├── shared/ui/components  ConferenceComponents: what the screens draw a conference's
        │                     theme, header, session and speaker cards, section headers and promotions with
        │                     (a context parameter). Koin binds NativeComponents; no Livery
        │                     types: shared doesn't depend on Livery
        └── livery/android/   (Android library, in every variant of the phone and Wear apps)
                              LiveryComponents: contract-typed slots with the native row as the
                              fallback; Firebase Remote Config arms; the repositories (every
                              series catalog the build generates, bundled into its assets); Livery on the app's
                              OkHttpClient. sduiModule rebinds ConferenceComponents to
                              SduiComponents (choosing per conference); the phone app's
                              Application loads it, and Remote Config's livery_enabled
                              (on by default) decides whether Livery draws at all
```

```bash
./gradlew :livery:catalog:captureLiveryCatalog    # capture designs -> build/livery/captured/<series>/ (cached)
./gradlew :livery:catalog:renderLiveryCatalog     # preview renders -> build/livery/renders/
./gradlew :livery:catalog:test                    # contract checks on the generated catalogs
./gradlew :livery:catalog:buildLiveryChannels     # livery build --inspect per series -> build/livery-channels/
./gradlew :livery:contracts:jvmTest
./gradlew :livery:android:testDebugUnitTest       # slots, arms and fallbacks on Robolectric
```

## The contract

The contract between the app and a design is the one thing both sides must agree on, so it's
enforced at every step. `Contracts.kt` is the source of truth:

1. **Types.** Designs read `input(SessionContract.title)` and emit `emit(SessionContract.open)`,
   not strings. The app builds data with `SessionContract.data(mapOf(SessionContract.title to …))`.
   Renaming an input breaks both sides at compile time.
2. **Capture.** A template captured for one contract that reads another contract's input fails
   the capture. `reads` and `emits` in each `<template>.json` are recorded while capturing, so
   they can't drift from the document.
3. **Generation checks** (`CatalogTest`): every example binds through Livery's `ContractBinder`
   (the gate devices use), every design emits each of its contract's actions and shows every
   required input, theme packs only set Material 3 theme roles, and placements carry data their design's
   contract accepts. Each series' generated catalog holds only its own designs, and carries its
   hand-edited data unchanged.
4. **Livery's publisher**: `livery build --inspect` decodes every `.rc` and checks it against its
   sidecar (the Android build runs this through the Gradle plugin).
5. **Runtime**: binding refuses unknown or over-long values, so the app trims first
   (`Input.fit`). An action the contract doesn't declare, or a URL outside the allowlist, is
   dropped.

Contracts evolve per Livery's rules: within a major, only add optional inputs, lists and actions,
with `since` set to the new minor.

| Contract | Data from | Inputs | Actions |
| --- | --- | --- | --- |
| `confetti/conference@1` | app | name, dates, location, tagline, live, ticketsUrl | tickets (open-url) |
| `confetti/session@1` (minor 3) | app | title, speakers, room, time, tag, live, bookmarked, bookmarkable (default true, since 2); photo0 to photo3 (since 3); list `speakerList` (name, id; up to 4, since 1) | open, bookmark, openSpeaker (`id`, since 1) |
| `confetti/speaker@1` | app | name, tagline, photo, sessions | open |
| `confetti/promo@1` | decision | eyebrow, headline, body, cta, url | cta (open-url), dismiss |
| `confetti/break@1` | app | title, room, time, coffee, social, live | none |
| `confetti/title@1` | app | title | none |
| `confetti/speaker-header@1` | app | name, tagline, photo; list `socials` (label, url; up to 6) | openPhoto, openSocial (`url`) |
| `confetti/session-header@1` | app | title, time, room, roomLink | openRoom |
| `confetti/section@1` | app | title | none |
| `confetti/chat-item@1` | app | title, time, detail, person, photo, summary, expanded | `open`, `toggle` |
| `confetti/schedule-card@1` | app | title, bookmarked, trackColor, speakers (name, id), photo0, photo1, more | `open`, `openSpeaker` |

The two page headers are only the top of the session and speaker pages: the bio, description,
tags, speakers and talks under them stay Confetti's own (long text belongs to the platform, not to
a fixed-height document). `confetti/section@1` is every section header: the agenda's and bookmarks' times, search's and
the detail pages' "Speakers" and "Sessions". It is sticky in a list, so a design paints its own
background, and it has no icon (Confetti's are vectors a document can't draw). All three
catalogs have designs for them, each grown from its own session card and its conference's site:
droidcon's keeps the green rule down the left and takes the droidcon London site's bracketed
labels (`( WHO? )`, `( WHEN? )`, `( WHERE? )`) and green-framed square photos; KotlinConf's keeps
the purple outline, the gradient ring and the time pill, with kotlinconf.com's soft gradient light
at the corners and its solid dark pills for links. A catalog without one draws Confetti's own. `openSocial` is an app action rather than `open-url`, since a
speaker's links go to any host, and the app opens only a URL that is one of that speaker's own.

**In the assistant's chat.** `confetti/chat-item@1` is a session or a speaker that an answer names,
under the answer: the conference's own card made small (`ChatItemDesigns.kt`), so the answer still
leads. The designs share a layout and take their surface, time and photo frame from the
conference's session and speaker cards. The arrow (`toggle`) shows the first paragraph of the
description or bio in place, and the rest of the card opens the page. The app keeps `expanded` and
binds it back. A catalog without one draws Confetti's own.

**In the schedule grid.** `confetti/schedule-card@1` is a session in the grid that wide windows show
(rooms across, times down); the grid stays the app's. A card is as tall as its session is long, so a
design has a template for each of four heights (`in-app`, `in-app-medium`, `in-app-short`,
`in-app-line`, `ScheduleCardDesigns.kt`) and the app asks at the card's size. Each speaker is a `SpeakerButton`
(`SpeakerButton.kt`): photo and name in the conference's look, opening their page. It is an element
any design that lists speakers can use. The web and Android apps draw this slot; the others, and
Android apps from before it did, draw Confetti's own card, as for a catalog without a design.

**On a watch.** With Livery on, the Wear app draws each conference's session cards, section
headers and page headers from its catalog too, with Wear designs of its own: a Wear *variant* of
each design (`<series>-<slot>-wear`, `variant` wear, tagged `device=wear` beside the series), in
`:livery:wear-designs`. They are written with Wear's own Material 3 components as Remote Compose
(`RemoteMaterialTheme`, `RemoteTitleCard`, `RemoteText` in the Wear type scale), from
[remote-m3-catalog](https://github.com/yschimke/remote-m3-catalog/tree/main/vendor)'s
multiplatform port of AndroidX's `remote-material3`, so they capture on the plain JVM like the
phone designs. Their colours are the series' `theme.*` roles over Wear's dark scheme, so a theme
pack recolours them too. A watch asks only for its device's designs, with no fallback to the
series' default, so a phone card never reaches a watch; a series without a Wear design for a slot
draws Confetti's own Wear composable. The phone's plain query still gets the series' default:
a tagged design needs a variant of its own. `assembleLiveryCatalogs` puts both captures into each
series' catalog (`build/livery/catalogs/<series>`), which the channels, the bundled copies and the
pull request review build from.

**Session previews.** The agenda, launcher and Wear session templates share `SessionTitle`.
Each launcher design uses its agenda card’s surface, live outline and bookmark fold. The launcher
keeps a single action and shows the time, title, Now or Next badge, room and speakers.
The debug Compose previews use the bundled catalogs and a fixed bookmark. Look in
`NextSessionPreviews.kt` for the three phone designs and `WidgetPreviews.kt` for Glance Wear.
The Livery PR comment picks one template per design. For every watch frame and the long examples,
open the workflow's `livery-renders` artifact or run `./gradlew :livery:catalog:renderLiveryCatalog`.

**The launcher widget.** Add “Next bookmarked session” from the home screen. The phone and watch
use the same cached bookmarks and the selected conference on each device. A tap opens the session.
The phone uses the published catalog, including during a pull request preview. When Livery is
disabled or the template cannot play, the widget opens Confetti instead. The launcher requests
periodic updates every 30 minutes, so a session change can take time to appear.

**Wear widget discovery.** All seven Glance providers use Livery regardless of the in-app
experiment. Each advertises the widget and tile actions with separate rectangular and circular
picker previews. The tile compatibility path requires a [compatible renderer](https://developer.android.com/training/wearables/widgets/get_started)
(1.6.1 or later). Livery lays a compatibility tile out over its outer frame, so the app must not
widen it too. Widget hosts already supply the full frame. A renderer that lacks an operation a design
needs gets Livery's prompt to update it, not the app's fallback, so keep the designs to the oldest one's. Verify both actions before opening the app after install.

**Now & Next.** Each step moves one widget's selected agenda slot. The app binds the visible
sessions, speaker photos and remaining count. A small card has one row. Large cards have two
rows or three when the usable height supports 108 dp at normal text scale. The template uses
the host font scale and padding to decide when to wrap a title or move the room to the heading.
A compact card keeps the time and session on one line. Each session action retains the full
bound title, room and speaker names. Keep the row limit in sync with `LiveryNowNextWidget`.

**The next-session widget.** The same build adds a Glance Wear widget, in a small and a large
container: the session the user bookmarked that is on now, or next, drawn from the series' session
design (`<series>-session`), whose `wear-small` and `wear-large` templates are captured here
(`WearWidgetDesigns.kt`). Both sizes read the watch's padding, corners and fill from the
`wear.container.*` named values. The small widget applies the host padding directly. The large one
uses separate insets so the title can use the wider middle of a round container.
It caps the title's side padding at 14 dp and keeps the host's full insets for the time and room
on round watches. The 240 dp round preview gives the title 132 dp and the other rows 90 dp.
When the small widget has less than 34 dp of height after padding, it puts the time and
title on one line. Taller slots stack them on separate lines.

The session layouts choose their breakpoints from the widget window and insets before the first
draw. The catalog renderer writes the preview size into the Wear document header as Glance does.
Wear OS 7 can render a blank widget with a `StateLayout` breakpoint. The Wear capture profile uses `TextLayout` because
the baseline Glance renderer cannot decode `CoreText` (operation 239). Below 150 dp of
title width, the large widget centres “Now” above the time. The title takes the most lines that leave room for the
time and the room, counted in the lines of the series' own face (`WearWidgetStyle.lineHeight`:
Space Mono and Poppins are taller than the platform's), so a larger system font shortens the title
and never cuts the room. The 240 dp round preview has 104 dp of usable height: three 14 sp title
lines in Confetti's face, 12 sp ones in the others while the session is on. Wider layouts show the speakers when the content is at least
90 dp tall. The renders cover round, squircle and rectangular frames from Glance Wear alpha25 plus
the earlier squircle sizes (`GlanceWearFrames`).

Each series uses `RcWearBackground` with its own illustration. Confetti has coloured glows and a
garland of confetti along the top and bottom edges. Droidcon has a green rule, outline and dot row.
KotlinConf has gradient glows and an edge. The illustration follows the watch's corner radius and
stays inside the vertical padding. The widget uses the series' dark pack (`baked:dark`).
The watch app loads the template's cached fonts and rasterizes static labels with custom faces.
Small session cards also fit single-line labels this way, keeping the full title for accessibility.
Live text stays native. Hosts without the image pass use platform fonts.
Each template is captured in its player's profile (Glance Wear's, a
launcher's, the app's), and a widget's at API level 7. A tap opens the session; with nothing to show
(no conference, signed out, nothing bookmarked ahead) the widget says so. It draws only what is on
the watch already: the bookmarks from Apollo's cache, the templates bundled in the APK or refreshed.

**Lists.** A list binds as `<list>.count` and `<list>.<i>.<field>` (Livery PROTOCOL §4.1). A design
unrolls it: one row per index it draws, each shown while its index is below the count. The session
designs do this for `speakerList` (`SessionSpeakers.kt`): each speaker is their own tap target
and sends `openSpeaker` with that speaker's `id`, so with two speakers, tapping the second opens
the second. The app opens that speaker's page where the screen can (the agenda and search), and
the session otherwise. `speakers` (the names as one string) stays for templates from before minor 1;
a template that reads `speakerList` needs minor 1, so an app still on minor 0 is never given one.

A session design has two templates in the app: `in-app-photos`, whose speakers are `SpeakerButton`s
with their photos (minor 3), and `in-app`, with their names alone (`SpeakerLinks`), which an app from
before minor 3 is given. The buttons wrap in a flow row, one of Remote Compose's experimental
operations, so that template's profiles list `experimental` and only an app that says it plays them
(`LiveryStyling.InApp`) is given it. In an updated app a catalog downloaded earlier doesn't declare the photos,
so `ConferenceSlot` sends only the values the catalog in use declares.

No contract lists colours. Theme roles (`theme.primary`, …, Livery's `ThemeRoles.MATERIAL3`) are
built into Livery: a design reads them with `themeColor(ThemeRoles.PRIMARY, brand.primary)`, the
app fills them from its `MaterialTheme.colorScheme`, and a theme pack replaces them.

## What each of the four goals looks like

1. **Conference-styled components.** Designs carry a `series` tag (`droidcon`, `kotlinconf`);
   the app maps a conference id to its series (`ConferenceSeries`) and asks for that tag. A
   conference with no series draws the base catalog (`ConferenceSeries.catalogFor`), and any
   build without the sdui module (every platform but Android), or with Livery switched off in
   Remote Config, keeps Confetti's own UI.
2. **Conference assets.** The header shows the conference's own branding and copy, and a theme
   pack per series (`catalogs/<series>/themes/`) holds the palette as data: change a colour there and every
   template follows, with no new document.
3. **Promotions.** `catalogs/<series>/placements/` holds rules for `home.feed`, `session.footer` and
   `speaker.footer`: schedules, conference segments (`conference:<id>`), sticky rollouts and
   frequency caps, decided on the device. None ships today: the sample promotions (a sponsor booth,
   a party, a survey, workshops) were placeholder copy and came out before testers saw them as real.
   Add one here with a conference's real content, and its screens make room for it.
   **Cards from the server** go in the same places. A rule in `catalogs/<series>/asks/` says where and
   when the server may have one, so the app knows ahead of a screen whether its place shows nothing (no
   rule), always something (a placement rule), or maybe something: only then does it ask
   (`placementCard` in the GraphQL API), keep the answer for the rule's `ttlSeconds`, and show each card
   at most as often as `answerFrequency` says. The answer is a kind and plain JSON;
   `catalogs/<series>/projections/` turns each kind into a contract's data. The two asks here are for
   the `test` conference only: add a conference's segment (`conference:<id>`) once its server has cards.
   See [Livery's guide](https://livery.coo.ee/use-cases/optional-slots/).
4. **Animation and polish.** Animations are remote expressions on the player's clock, not
   recomposition: the "live" pills breathe, the KotlinConf gradient drifts and its diamond
   turns. They cost nothing on the app side and work in a widget host that can play them.

## Form factors

| Surface | Status here |
| --- | --- |
| Phone and tablet (Android) | Wired: the agenda header, session and speaker cards, and promotions in the agenda, under sessions and on speaker pages. In every build, drawn unless Remote Config's `livery_enabled` turns it off (see below), then Confetti's own UI |
| iOS, desktop, web | The same shared components compile for every target; each platform root draws `App()` through `WithConferenceComponents`, which takes the implementation Koin binds (`NativeComponents` on iOS and desktop). The web app's `WebComponents` draws the schedule grid's cards from the hosted catalog (`LiverySchedule.kt`), and the assistant's sessions (`A2uiCards.kt`) |
| Launcher widget | Next bookmarked session on Android 16+ through `NextSessionProvider` for all three catalogs. Earlier versions show a rendered snapshot that opens the session on tap, with a link to Confetti if rendering fails. |
| Wear | The app's screens (Wear variants, `:livery:wear-designs`) and the next-session widget (`wear-widget`, `wear:small` and `wear:large`, a `LiveryWearWidget`), in every build, offered while Livery is on; otherwise the picker offers Confetti's own widgets (Now & Next, countdown, venue) |

## An admin changing a design from the app

Livery already has the pieces for an agent to change a design safely; the flow for a
conference admin would be:

1. In the app (admin role), long-press a styled slot and write a request ("make the droidcon
   header say Berlin and use the blue from the venue"). The app sends it with the slot's
   design id, contract and current data to an agent session.
2. The agent works on the generated catalog through `livery-mcp` (`livery-mcp
   livery/catalog/build/livery/captured/droidcon --preview-out …`, after
   `:livery:catalog:captureLiveryCatalog`): `get_contract` for what it may use; data-only changes
   (copy, a theme pack's colours, a placement's schedule) are edits to the hand-edited JSON in
   `catalogs/droidcon/`, checked by `validate_data`; a layout change edits the design's Kotlin and
   is re-captured. `render_preview` shows the result. Either way the change it proposes is source:
   Kotlin or data, never a `.rc`.
3. `build_preview` / `publish_preview` publish an unsigned preview channel; the admin's debug
   build plays it in place, with their real data.
4. Approved, it becomes a PR here: CI runs `CatalogTest` and `livery build --inspect`, then
   `livery check` against main marks any contract change that isn't compatible. Merging signs
   and publishes the catalog; apps pick it up on their next refresh.

The strong contract is what makes this safe: an agent can change everything about a design
except what it reads and emits, and anything that would break the app fails before review.
Most admin requests are data (copy, colours, schedules), which is why the palette lives in theme
packs and promotions in placements, not in the documents.

## In the apps: switched on by Remote Config, signed server templates, baked-in fallback

Every variant of the phone and Wear apps (`debug`, `release`, `githubRelease`) links `:livery`
and bundles the catalogs, and draws Livery unless Remote Config's `livery_enabled` is `false`
(see the switch below). Every build refreshes the catalogs from the server; release builds
accept only manifests signed with the workflow's key (see
[`livery/android/README.md`](../android/README.md#signing-the-templates-channel)).

```bash
./gradlew :androidApp:installDebug -Pconfetti.livery.arm=livery     # draw Livery without Remote Config (QA, screenshots)
./gradlew :androidApp:installDebug -Pconfetti.livery.arm=native     # pin the native arm
./gradlew :androidApp:installDebug -Pconfetti.livery.templates=https://host/catalogs   # another channel
```

**One catalog per conference, and a base.** `catalogs/confetti`, `catalogs/droidcon` and
`catalogs/kotlinconf` are separate Livery catalogs (`confetti-confetti`, `confetti-droidcon`,
`confetti-kotlinconf`), each with its own designs, theme packs, placements and fonts. They
publish, cache, expire and fail independently: a broken droidcon publish can't blank KotlinConf's
agenda. A new directory under `catalogs/` is bundled and published without build changes.

**Where a slot's design comes from, in order:**

1. **The server.** `livery-templates` on this repository, one static channel per series
   (`catalogs/<series>/manifest.json`, read from raw.githubusercontent.com). The *Livery templates*
   workflow publishes it on every merge to main that touches the catalogs, and weekly so the
   manifest doesn't expire, each manifest signed with the `LIVERY_SIGNING_KEY` secret. Slots ask for a refresh at most every five minutes; a downloaded
   catalog has a higher serial than the bundled one, so it wins, and open slots replan on the
   repository's revision.
2. **Baked in.** The same source trees, built and checked (`--inspect`) into the APK's assets at
   `livery/<series>/` by `:livery`'s `BuildLiveryCatalog` tasks, in every build of the app. First launch and offline
   draw these.
3. **Confetti's own composable**, while a slot plans, when no catalog has a template for it, or
   when the user is in the native arm (where Livery is never built). So the old composables can be deleted only once
   every slot has a template in the bundled catalog.

Later the channel can move to `joreilly/confetti-templates` (a repository of its own fits
`GitHubReleaseSource`'s `releases/latest`), signed with the same key.

**Different designs and fonts.** droidcon is set in **Space Mono** (terminal-flavoured, green on
black) and KotlinConf in **Poppins** (round, on the Kotlin gradient), both OFL-1.1; the base
uses the platform's default face, shipped in
each catalog's `fonts/` and downloaded with the templates that name them. `Label` sets every
text in its brand's face (`RemoteFontFamily.Named`), capture records it in the sidecar's
`fonts`, and `CatalogTest` checks every template names its brand's face and that the catalog
ships it. The renders use the same files.

| droidcon (Space Mono) | KotlinConf (Poppins) |
| --- | --- |
| ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/droidcon-session-in-app.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/kotlinconf-session-in-app.png) |

**Screens draw through `ConferenceComponents`.** The agenda, session and speaker screens take it
as a context parameter (`context(components: ConferenceComponents)`) and call
`components.SessionCard(…)`, `components.ConferenceHeader(…)`, `components.SpeakerCard(…)` and `components.Promo(…)`. The
parameter is threaded from `App()` down, with no CompositionLocal: every platform's root calls
`WithConferenceComponents { App(…) }`, which supplies the implementation Koin binds, and previews
use `ComponentsPreview { … }`. Shared's Koin module binds `NativeComponents`; the phone app's
Application adds `sduiModule`, whose later binding replaces it with `SduiComponents`. The interface has
no Livery types, so:

- `NativeComponents` is Confetti's own composables, and what every other platform uses;
- `LiveryComponents` draws the conference's designs, falling back to `NativeComponents`;
- `SduiComponents` picks one per conference from its arm, and builds the Livery side on first
  use, so a session where every conference is in the native arm never constructs a repository,
  reads a bundled catalog or fetches a template (`LiveryComponentsTest.nativeArmNeverBuildsLivery`).

**Designs made for some sessions.** A session card asks for a design made for it, most specific
first: this talk (`session=<id>`), each of its tags in order (`tag=<name>`: its track, which
Confetti keeps as a tag, and its categories, such as Sessionize's session format), then its format
(`type=<type>`), and then the series' own design. The first that the catalog has a template for
draws. KotlinConf's catalog shows two: its 2026 opening keynote (`session=1148503`, on the Kotlin
gradient; Sessionize marks a keynote only by its title) and lightning talks (`tag=Lightning talk`).
Each has a variant of its own, so the series' `default` design still wins for every other
session (`SpecificDesignsTest`).

The talks about Confetti itself (Android Makers 2023's and KotlinConf 2023's) draw as their
conference's card, and every press sprinkles confetti over it: the press stores the document's
animation time and each piece is drawn by expressions of the time since, so it needs no particle
system for the app to allow (`ConfettiTalkDesigns.kt`). Their ids are Sessionize's, which are unique
across conferences; the Android Makers one is also held to `conference=androidmakers2023`.

**Designs made for a speaker.** A speaker's card and page header ask for `speaker=<id>` first, as a
session's ask for `session=<id>`. John O'Reilly, who started Confetti, has a card of his own in every
catalog (`speaker=<his Sessionize id>`): Confetti's garland, his photo in a ring of its colours, and
a "Made Confetti" chip.

| Opening keynote | Lightning talk |
| --- | --- |
| ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/kotlinconf-session-keynote-in-app.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/kotlinconf-session-lightning-in-app.png) |

**The switch: Livery against the composables, in Firebase.** One Remote Config parameter,
`livery_enabled`, decides for every conference on the phone and the watch. The apps treat no
value (first launch before a fetch, no Firebase, an unreadable value) as `true`: every
conference draws Livery, from the catalogs bundled in the app until a refresh. Set it to `false`,
for everyone or a Remote Config condition's audience, to draw Confetti's own composables (and
the watch's own widgets) instead, with Livery not built at all: no repository, bundled catalog or
player. That is the kill switch. There's no per-conference setting: what a conference looks like is the server templates'
business, so change or remove its designs there. To measure it, run a Firebase A/B Testing
experiment on `livery_enabled`: Firebase assigns users, counts exposures and reads the outcome
from Analytics, where every event carries `exp_sdui`. It's read once per process, so a
background fetch never swaps the UI mid-session; it takes effect at the next launch after the app
fetches it. `-Pconfetti.livery.arm=native|livery` pins it for QA, whatever Remote Config says.

**Animated headers.** Each header is a slow mesh gradient: radial glows of the theme's colours,
layered over the card and drifting on `animationTime` (`meshGlows` in `Common.kt`). That needs no
shader, so it plays on every client.

**The shader experiment (KotlinConf header).** `kotlinconf-header-shader` draws the same header
over an AGSL mesh gradient (`MeshGradientAgsl` in `KotlinConfShaderDesigns.kt`). Its uniforms are
the player's `animationTime`, the card's size and the theme's primary, secondary and tertiary,
which a theme pack or dynamic colour sets as usual. It is `KotlinConfHeader(shader = true)`: the
same composable with `RemoteBrush.runtimeShader` (rc-players 2.28.0) in place of `meshGlows`.

| mesh (default) | shader | shader, dynamic colour |
|---|---|---|
| ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/kotlinconf-header-in-app.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/kotlinconf-header-shader-in-app-shader.png) | ![](https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/renders/kotlinconf-header-shader-in-app-shader-dynamic-teal-light.png) |

Not every client can run a shader. The design carries two templates, and Livery picks between them:

- `in-app-shader` holds the shader. Livery's publisher marks any document with `ShaderData` as
  `features: [shaders]`, and the selector serves it only to a player that lists that feature. The
  app lists it on Android 13+ (RuntimeShader). Skia-backed players (desktop, iOS) could list it
  too.
- `in-app` is the fallback for every other player: the default design's document, byte for byte.
  Within a design Livery prefers the narrower size range, so the shader template caps its width,
  far beyond any header's, and wins wherever it's eligible.

Only an experiment shows the design (`experiments/header_shader.json`: arms `mesh` and `shader`,
Android). A query without a design id draws the `default` variant, so nobody outside the experiment
sees it. Livery assigns the arm on the device and reports exposure as `exp_header_shader`.
`livery_shaders` in Remote Config (`true` by default) stops the app listing the feature, so a shader
that misbehaves on some devices can be turned off without turning Livery off. Every player then
gets the fallback. The fallback could later be a server-rendered still of the shader (a Livery
asset), for clients that should keep the look without running it. `ShaderExperimentTest` checks
all of this against the channel the publisher builds.

**Interaction tracking.** Every event goes to Confetti's own `AnalyticsLogger`, as Livery's flat
analytics events (logcat in debug, Firebase in release):
- `livery_impression`, `livery_viewable` and `livery_leave` with `duration_ms`;
- `livery_action`, whose `action` is the contract action (`open`, `bookmark`, `tickets`, `cta`).

Every event carries `exp_sdui` with the arm, and says what was served and where: `design_id`,
`template` (the first 12 hex of the template's hash, so the exact build of the design),
`livery_catalog` (the catalog it came from: `confetti` for the base, `droidcon`, `kotlinconf`),
`catalog_serial` (that catalog's publish; 0 for the copy bundled in the APK) and, for a slot's
events, `conference`. To report on them in Firebase, register them as event-scoped custom
dimensions; DebugView shows them live from a test device. In the native arm, Confetti's own session row
(in either arm, the livery arm's fallback rows included) reports its impression and taps under the same action names with `design_id=native`, through
`SduiTracking`, which logs without loading Livery. So tap-through compares across arms.

## Findings

### What works well

- **The contract as Kotlin objects.** Designs and app both use `SessionContract.title`, so a rename
  breaks both at compile time, and capture refuses another contract's input. Nothing about the
  per-conference split or the experiment needed a contract change.
- **Data-only changes.** Colours (theme packs per mode), promotions (placements), the experiment
  split and the fonts are files in the catalog. Only layout needs a re-capture.
- **Fallback by construction.** `LiverySlot` draws the fallback while planning and whenever there's
  no template, so the composables were the native arm for free.
- **Publishing as static files.** `livery build` output is a plain directory. A branch plus
  raw.githubusercontent.com was enough, and the bundled copy uses the same builder, so "baked in"
  and "from the server" can't drift apart.
- **Analytics shape.** `AnalyticsEventSink` fit Confetti's existing `AnalyticsLogger` with a
  three-line adapter, so iOS and web get the events through their own loggers too.
- **One HTTP stack.** Livery's `KtorFetcher` takes any Ktor client, so `liveryHttpClient` builds it
  on the app's own `OkHttpClient` (its pool, cache and interceptors) with Livery's settings: no
  automatic redirects (Livery checks each hop) and its timeouts. The Remote Compose player gets
  the same from rc-players 2.24 (yschimke/rc-players#825): OkHttp as its engine on Android and the
  JVM instead of CIO, and `rememberCoilRcImageLoader(httpClient)` to pass the app's client.

### Friction and boilerplate (candidates for Livery)

- **Native vs Livery isn't a Livery experiment.** A catalog experiment can only be read once the
  catalog is loaded, which is exactly what the native arm must avoid. So the arm comes from
  Firebase, before Livery. The app also tracks native rows in Livery's event shape itself
  (`SduiTracking`). **Livery could provide this pattern** as a small Livery-free module:
  - a `components` interface split, as here;
  - an `ArmSource` (Remote Config, local bucketing) read before any repository is built;
  - a native tracker that emits Livery's event names without its runtime.

  Then "Livery vs what we had" is configuration, not app code.
- **Arms ignore slot context.** `Experiments` takes one `DecisionContext` provider, but per
  conference arms depend on the conference. `arm(id, context)` would fix it, for design arms
  inside a catalog.
- **One catalog per Gradle plugin.** The plugin bundles one source tree into every variant. Per
  conference and per build type meant registering `BuildLiveryCatalog` tasks by hand (the class is
  public, which saved it). A `livery { catalogs { register("droidcon") { … } }; variants = … }`
  DSL would remove that.
- **A repository per catalog is a lot of wiring.** Each series needs its own `TemplateRepository`
  with separate blob and key-value stores, its own `Experiments`, `SlotPlanner`, `Decider` and
  `LiveryHost`. A `LiveryCatalogs(sources, bundled = { "livery/$it" })` would keep apps from getting
  the store separation wrong.
- **Refresh is the app's job.** Nothing calls `TemplateRepository.refresh()`. Slots here call it
  throttled. Livery could offer `repository.refreshWhileObserved()` or a WorkManager helper.
- **Expiry needs a scheduled republish.** `expiresInDays` applies to downloaded manifests, so an
  idle catalog must be rebuilt (the weekly cron). That's correct for signed catalogs, but it's
  easy to miss: the app silently drops back to the bundled copy.
- **Font names are case-folded by the player.** A custom `RcTypefaceLoader` (the renders here) must
  match families case-insensitively. `LiveryTypefaceLoader` does, and `livery-render` could take
  a catalog's `fonts/` directly.
- **Unchanged from 0.2.0:** slot height is the capture height, so wider faces (Space Mono) clip
  sooner. `open-url` builds `{"url":"…"}` in the document. Sidecars and typed contracts are still
  hand-rolled (`Authoring.kt`; `livery-capture`'s `LiveryValues` isn't published to Maven yet).

### Contracts and the app's model (DAO objects)

Options weighed for getting Apollo's `SessionDetails` into a slot:

- **Interfaces the model implements.** Not possible: the models are generated, and they carry
  fields a design must not see.
- **`Map<Input, Any>` built at each call site** (0.2.0 branch). Type-safe keys, but not values or
  completeness. It's easy to forget an input or to skip `fit`.
- **Copy into a data class per contract (chosen).** `SessionCard`, `SpeakerCard` and
  `ConferenceCard` in `:livery:contracts` (`ContractData.kt`):
  - one mapping function per model (`SessionDetails.toSessionCard`);
  - `values()` fits every string, drops blanks and refuses non-https images;
  - `ContractDataTest` fails when a contract gains an input its class doesn't fill.

  The native composable can take the same class. Then both arms draw the same data, and deleting
  an old composable touches nothing around it. That's the next step here: `SessionItemView`
  still takes `SessionDetails`.

What Livery could add: generate these classes, the JSON and the checks from the contract (KSP
or a Gradle task over `contracts/*.json`), validated at the same `ContractBinder` gate.

### Does Livery need a way to publish themes?

Partly. Theme packs already publish as catalog data: they ship in the manifest, an admin changes
them as JSON, and `repository.theme(id)` reads them. What's missing:

- **Theme-only publishing.** A colour change rebuilds and republishes the whole catalog. A
  `themes` channel, or a manifest that can reference a theme document by hash, would make a
  recolour a tiny, fast update.
- **Typography in themes.** Fonts sit in `fonts/` and are named per template. A theme pack that
  could map `theme.font.display`/`theme.font.body` roles to families would let a conference change
  its face without a re-capture, the way colours already work.
- **One theme for the whole app.** Confetti now does this itself (`withThemePack` in
  `:livery:android`'s `LiveryTheme.kt`): a pack seeds and overlays the Material 3 `ColorScheme`,
  the inverse of `toLiveryTheme()`. It belongs in `livery-compose-material3` beside
  `toLiveryTheme()`, so the two mappings can't drift.

## Friction found in 0.1.1, fixed in Livery 0.2.0

Found doing this, fixed in [yschimke/livery#14](https://github.com/yschimke/livery/pull/14) and
released in Livery 0.2.0 (this branch is on 0.4.0):

- **Compose version.** Livery 0.1.1 is built against Compose Multiplatform 1.13.0-beta02. Confetti
  pins the stable androidx Compose BOM (runtime 1.12.1), so the app compiles and then every slot
  crashes with `NoSuchMethodError`. It also pulls a beta CMP into `shared`'s other targets. 0.2.0
  builds on stable 1.12.2.
- **Bundled catalog without placements or themes.** `manifest()` is only the downloaded catalog,
  so a fresh install never decided a placement. 0.2.0 adds `current()` and `theme(id)`, which
  `LiveryStyling` uses.
- **Opaque agent errors.** `livery-mcp` said "internal error" when Skia failed to load on a
  headless host. It now says why and how to fix it.
- **Stale getting-started step**, pointing at a snapshot composite build.

The ones still open are under **Findings** above.
