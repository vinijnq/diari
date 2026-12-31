# Liquid Glass

Only what floats is glass: the round buttons, the bar, the search and the sheets. What there is to read is
paper and never glass. The renderer is [Haze](https://chrisbanes.github.io/haze/2.3.0/) 2.3.0, without Material.

## The rules

- **What stands on the glass is easy to read, whatever passes behind it.** The page is blurred at full depth, with no
  sharp copy of it on top (`refractionDetailIntensity = 0`). Only the rim bends light.
- **Two thicknesses, `Pane.Control` and `Pane.Panel`**, and nothing else. A new control does not get its own numbers.
- **One bar for all the days.** The pager is the source and the bar is a sibling over it, so days pass under a glass
  that stays still. Never put a bar inside a page.
- **The glass is a sibling of its source, drawn after it.** Never a child: it would look at itself.
- **Sheets, not dialogs.** A `Dialog` is another window and cannot see the page. `GlassSheet` is drawn in the same
  window, inside the `SheetStage` around the app, which only samples while a sheet is up.
- **`Dissolve` at both ends.** Text goes out into the paper past the glass instead of being cut by it.

## Where things are

- `ui/glass/DiariGlass.kt`: the material, and when it is used.
- `ui/glass/GlassControls.kt`: the button, the search, and the measures they all share.
- `ui/glass/GlassScene.kt`: the screens that are not a page, the bar and the fades.
- `ui/glass/GlassSheet.kt`: the sheets.

## When it is not the full glass

- Android 12 and 12L blur without bending: there is no shader there.
- Low RAM and high contrast get the same shapes in a solid color. So does everything with a null backdrop: the locked
  page and the settings, where the key is typed.

Sources live in memory inside one unlocked scene, and `ClearWhenUnavailable` drops the last frame with it.

## Looking at it

```sh
DIARI_SHOTS=/tmp/shots ./gradlew :app:testReleaseUnitTest
```

`app/build.gradle.kts` puts Robolectric on the hardware pipeline, so these pictures run the real shader. `TourTest`
walks through the app with a status bar, gestures and a keyboard, in the light, in the dark and on Android 12. **Look
at the pictures before calling a change to the glass done.** Drawing a view on a `Canvas(bitmap)` takes the software
path, which never shows the glass.

What they do not show is how fast it is: scroll a long day and turn some pages on a real phone.
