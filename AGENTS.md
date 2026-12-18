# Agent rules for Confetti

## Livery cards: fix layouts in the templates, not the app

Livery (Remote Compose) cards are server-driven: a fix in a design ships through the catalog
channel to every installed app, while a change to app code only reaches people once they update.
So when a Livery card looks wrong (cut text, a gap, wrong sizing, colours, alignment):

- **Aim for a template-only fix.** Change the design in `livery/catalog/` (or `livery/wear-designs/`
  for Wear), so older clients get it too.
- **Flag any app change.** If the fix needs app code (the slots and host in `livery/android/`,
  the screens in `shared/` or `androidApp/` around a slot, or a contract's fields in
  `livery/contracts/`), say so plainly in the summary and the pull request description: what had
  to change in the app, why a template couldn't do it, and what older clients will still show.
  Don't bundle it silently with a template fix.
- **Keep contracts compatible.** Older clients bind the published contracts: don't change a field,
  its default or its examples in a way the Livery review reports as breaking.
- **Check the review's pictures.** The Livery review comment draws each changed design with its
  contract's examples; look at the long example before calling a layout fixed.

Changes to native (non-Livery) UI are ordinary app changes and need no flag.

## No conference-specific client code

A conference's look (or a year of one, a whole family like every DevFest, or one talk) is a
**design**, not app code. Avoid client code that names a conference, a series or a prefix unless
there is no other way, and flag it as above when there isn't.

- **Target with an audience.** Every slot sends the conference as a query fact
  (`ConferenceSeries.facts`: `conference=<id>`). Give the designs an audience that matches it
  (`designs(..., audience = mapOf("conference" to "devfest*"))`, globs allowed) and put them in the
  base catalog (`catalogs/confetti`). Livery picks them for matching conferences, ahead of the
  design for everyone; an app that sends no facts keeps the base design.
- **Target a device, a talk or a speaker the same way.** Every query also sends the form factor
  (`form=phone|tablet|watch|tv|car`) as a fact, a session's slots ask for `session=<id>` first and
  a speaker's for `speaker=<id>`: a layout for tablets is a design with an audience, a card for one
  talk or speaker is a design tagged with its id (with a variant of its own).
- **Draw with the look's own example.** Add an example for it to each contract it draws (additive
  only) and pass its name to `designs(...)`, so the review's pictures show that conference's data.
- **Don't add a series to `ConferenceSeries`** for a new conference: the droidcon and KotlinConf
  catalogs predate audiences and stay only for apps already installed.

