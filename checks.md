# Checks, case by case

`text-fit`, `curved-edge`: 6 warnings already there before this change. Bounds are left, top, right, bottom in dp.

| | Case | dp | Found | Bounds | Pictures |
|---|---|---|---|---|---|
| warning (before too) | `kotlinconf-header/in-app 280-maxx0-maxdp level-7 androidx host/long` | 360×290 | text-fit: "A conference name that is forty chars xx" is cut to "A conference name that is fort…" | 22.0, 49.0, 338.0, 148.0 |  |
| warning (before too) | `kotlinconf-header/in-app 280-maxx0-maxdp level-7 androidx host/long` | 360×290 | text-fit: "A tagline at its ninety character limit, to check that the header wraps and sta…" is cut to "A tagline at its ninety character limit, to c…" | 22.0, 154.0, 338.0, 176.5 |  |
| warning (before too) | `kotlinconf-header/in-app 280-maxx0-maxdp level-7 androidx host/long` | 360×290 | text-fit: "A venue name that runs on for quite a while, sixty chars xx" is cut to "A venue name that runs on for quite a while, six…" | 32.0, 194.5, 328.0, 212.5 |  |
| warning (before too) | `kotlinconf-header-shader/in-app 280-4000x0-maxdp level-7 androidx host/long` | 360×290 | text-fit: "A conference name that is forty chars xx" is cut to "A conference name that is fort…" | 22.0, 49.0, 338.0, 148.0 |  |
| warning (before too) | `kotlinconf-header-shader/in-app 280-4000x0-maxdp level-7 androidx host/long` | 360×290 | text-fit: "A tagline at its ninety character limit, to check that the header wraps and sta…" is cut to "A tagline at its ninety character limit, to c…" | 22.0, 154.0, 338.0, 176.5 |  |
| warning (before too) | `kotlinconf-header-shader/in-app 280-4000x0-maxdp level-7 androidx host/long` | 360×290 | text-fit: "A venue name that runs on for quite a while, sixty chars xx" is cut to "A venue name that runs on for quite a while, six…" | 32.0, 194.5, 328.0, 212.5 |  |
