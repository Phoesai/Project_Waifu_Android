# Bundled Fonts — for `app/src/main/res/font/`

> **Why this note lives in `docs/fonts/` and not inside `res/font/`:**
> Android's resource compiler (aapt2) is strict about everything under `res/` —
> a Markdown file inside `res/font/` is treated as a font resource and fails
> the build (`failed to read file`). So this placeholder note is kept here,
> next to the project docs, and `res/font/` itself contains only a `.gitkeep`
> until real `.ttf` files are bundled in a later task.

## Status (P1-1)

`app/src/main/res/font/` is the intended home for the bundled
**Noto Sans Myanmar** font used to guarantee crisp Burmese (standard Myanmar
Unicode) rendering on devices such as the Xiaomi Civi 2.

For the **P1-1 scaffold**, the font is **documented but NOT yet bundled**, so the
build stays clean and the system Myanmar fallback font is used for the sample
Burmese line. Bundling is scheduled for a later task.

## How to add Noto Sans Myanmar (later task)

1. Download the **OFL-licensed** `NotoSansMyanmar-Regular.ttf`
   (and optionally `-Bold.ttf`) from the official source, e.g.
   <https://github.com/google/fonts/tree/main/ofl/notosansmyanmar>
   or <https://fonts.google.com/noto/specimen/Noto+Sans+Myanmar>.
   - License: **OFL-1.1** (free to bundle/redistribute). Never use Zawgyi.
2. Place the file(s) here:
   - `app/src/main/res/font/noto_sans_myanmar_regular.ttf`
   - `app/src/main/res/font/noto_sans_myanmar_bold.ttf`
   (Only `.ttf`/`.otf` font files or font-family XML may live in that
   directory — no Markdown/text files. Keep this note in `docs/fonts/`.)
3. Register a `FontFamily` (Compose) in `ui/theme/`:
   ```kotlin
   import androidx.compose.ui.text.font.Font
   import androidx.compose.ui.text.font.FontFamily
   import androidx.compose.ui.text.font.FontWeight
   import com.phoesai.waifuagent.R

   val NotoSansMyanmar = FontFamily(
       Font(R.font.noto_sans_myanmar_regular, FontWeight.Normal),
       Font(R.font.noto_sans_myanmar_bold, FontWeight.Bold),
   )
   ```
4. Apply it to `Typography` / the Burmese `Text` so rendering is explicit and
   identical across devices.

> Note: Keep to **standard Myanmar Unicode** only. Zawgyi-encoded text must never
> be bundled or rendered.
