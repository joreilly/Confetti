# Checks, case by case

`text-fit`, `curved-edge`: 3 warnings already there before this change. Bounds are left, top, right, bottom in dp.

| | Case | dp | Found | Bounds | Pictures |
|---|---|---|---|---|---|
| warning (before too) | `confetti-header/in-app 280-maxx0-maxdp level-7 androidx host/long` | 360×250 | text-fit: "A conference name that is forty chars xx" is cut to "A conference name that is forty chars…" | 20.0, 41.0, 340.0, 106.0 |  |
| warning (before too) | `confetti-header/in-app 280-maxx0-maxdp level-7 androidx host/long` | 360×250 | text-fit: "A tagline at its ninety character limit, to check that the header wraps and sta…" is cut to "A tagline at its ninety character limit, to check that the header wraps and sta…" | 20.0, 112.0, 340.0, 147.0 |  |
| warning (before too) | `confetti-header/in-app 280-maxx0-maxdp level-7 androidx host/long` | 360×250 | text-fit: "A venue name that runs on for quite a while, sixty chars xx" is cut to "A venue name that runs on for quite a while, si…" | 20.0, 153.0, 340.0, 168.0 |  |
