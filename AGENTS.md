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
