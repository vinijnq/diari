# Liquid Glass

The core renderer in `ui/glass/DiariGlass.kt` uses the Android implementation of Haze
2.3.0 to sample a live Compose source without rasterizing a screenshot in application code.
Android 13+ uses a refractive shader: a 2.8 dp depth blur, 50 dp maximum displacement
(limited by the actual material size), a secondary refraction-detail pass and directional
specular/rim lighting. Tone mapping and a thinner tint preserve foreground contrast without
hiding the warp. Android 12 and 12L use Haze's hardware blur fallback, not refraction. On low-RAM devices, high system contrast, disabled effects, or unavailable source,
use opaque, high-contrast chrome. Material 3 is deliberately not a dependency.

Use one `rememberDiariGlassBackdrop()` inside each unlocked scene, tag only the content that
should appear behind the chrome with `diariGlassSource`, and place the `diariGlass` controls
as overlapping siblings. Never tag the controls themselves, password inputs, or the lock
screen. That would capture the wrong content. A separate private dialog should call
`diariGlass(backdrop = null)` instead; do not carry the source across a lock or window.
If a private source changes, key the composition on the scene/date and dispose the old scene.
Source retention is explicitly configured to clear unavailable background frames. There is no
diary bitmap persisted, no permission for screen capture, and no photo or remote dependency.

## Visual acceptance on an Android device

1. Temporarily put a 12 dp black/white grid (or parallel vertical strokes) and a large colored
   rectangle on the scrollable surface underneath one capsule; mark that surface as source.
   Use synthetic content only, not someone's diary. Use the default full shader on a phone
   running Android 13+. A moving line must visibly bend toward the capsule's curved edge,
   and the highlight must follow its shape. The foreground glyph/text must remain sharp.
   Merely blurred, translucent, or uniformly shifted lines do not pass.
2. Fling the backing content and tap or hold the capsule. Check accurate sampling while both
   layers move, a small spring response without moving the click target, and no trail or
   self-capture. Repeat with light and dark theme, large fonts and reduce effects.
3. Repeat on Android 12/12L: live blur and outline are expected, not refractive distortion.
   High contrast, low-RAM, null backdrop and disabled effects should draw opaque chrome
   with no source demand. The opaque fallback has a beveled edge, mild tonal gradient and contact
   shadow; it is an intentionally solid surface, not fake refraction. Confirm that all labels have adequate contrast and controls can
   be reached with TalkBack/keyboard and a minimum 48 dp hit target.
4. Exercise the real screen's native WritingView during editing, IME transitions, caret
   selection, and screen rotation. Verify no layout or text changes and no stale glyphs
   while scrolling. Lock/reopen the app and navigate between days: old private text must
   never be visible in a glass layer after leaving the scene.
5. Test release-like build on physical hardware at its normal refresh rate. Compare
   `FrameTimingMetric` (especially frame overrun) with glass disabled. If slow, reduce the
   surface area first; only then lower optical quality. Avoid glass on every diary entry.

The renderer-selection and tint/graded-contrast policy have host unit tests. A synthetic
grid/capsule fixture in `DiariGlassFallbackVisualTest` produces light and dark layout shots
when `DIARI_SHOTS` is set. It exercises both a source-backed control rendered to a software
canvas and an intentionally opaque control, with click semantics. Those images are **fallback
only**. CI and Robolectric do not validate the real GPU optics or AndroidView pixels:
those need the physical test above. On-device, Haze checks actual hardware Canvas and shader
support on each draw; its automatic fallback must not be reported as real refraction.
A blank uniform paper background naturally provides no lines to displace, so verify
refraction by scrolling a real line beneath the dock rather than judging a still empty page.

Upstream: https://chrisbanes.github.io/haze/2.3.0/ and
https://chrisbanes.github.io/haze/2.3.0/recipes/#privacy-sensitive-source-transitions.
