# Checks, case by case

`text-fit`, `curved-edge`: 4 warnings already there before this change. Bounds are left, top, right, bottom in dp.

| | Case | dp | Found | Bounds | Pictures |
|---|---|---|---|---|---|
| warning (before too) | `droidcon-header/in-app 280-maxx0-maxdp level-7 androidx host/default` | 360×250 | text-fit: "The Android developer community, in person." is cut to "The Android developer community,…" | 20.0, 97.0, 340.0, 119.0 |  |
| warning (before too) | `droidcon-header/in-app 280-maxx0-maxdp level-7 androidx host/long` | 360×250 | text-fit: "A conference name that is forty chars xx" is cut to "A conference name that is forty ch…" | 20.0, 45.5, 340.0, 134.5 |  |
| warning (before too) | `droidcon-header/in-app 280-maxx0-maxdp level-7 androidx host/long` | 360×250 | text-fit: "A tagline at its ninety character limit, to check that the header wraps and sta…" is cut to "A tagline at its ninety character…" | 20.0, 140.5, 340.0, 162.5 |  |
| warning (before too) | `droidcon-header/in-app 280-maxx0-maxdp level-7 androidx host/long` | 360×250 | text-fit: "◉ A venue name that runs on for quite a while, sixty chars xx" is cut to "◉ A venue name that runs on for quite…" | 20.0, 168.5, 340.0, 188.0 |  |
