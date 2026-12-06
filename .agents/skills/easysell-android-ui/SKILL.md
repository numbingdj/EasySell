---
name: easysell-android-ui
description: Design system, Material 3 tokens, SDK 36 edge-to-edge WindowInsets patterns, ViewBinding component rules, accessibility touch targets, and static verification checklist for EasySell Android Seller App XML/Java UI work.
---

# EasySell Android UI Guidelines

Use this skill whenever building, modifying, or reviewing Android XML layouts, themes, styles, dialogs, or Activity/Adapter UI code in `android/app/src/main/`.

## 1. Architecture & UI Stack

- **Language & Views**: Pure Java (`JavaVersion.VERSION_11`) + Android XML Views + ViewBinding (`viewBinding = true`) + Material Components (`com.google.android.material:material:1.13.0`) + `androidx.activity:activity:1.11.0`. Do not introduce Kotlin or Jetpack Compose.
- **ViewBinding Everywhere**: All Activities and adapters must use generated ViewBinding classes (no `findViewById` in Activities).
- **App Brand**: Use `@string/app_name` (`EasySell`); never hardcode `"Vyparsetu"` or `"easySell"`.
- **String Scope Rule**: Keep shared common strings (`cd_back`, `cd_close`, `action_cancel`, `action_delete`, `action_save`, `action_retry`) in `res/values/strings.xml` and place screen-specific strings in modular `res/values/strings_<scope>.xml` files.

## 2. Themes & Material 3 Color Tokens

### Themes (`res/values/themes.xml`)
- **`Theme.EasySell`** (`parent="Base.Theme.EasySell"` -> `Theme.Material3.DayNight.NoActionBar`): Default application theme supporting automatic system light/dark parity.
- **`Theme.EasySell.MediaViewer`** (`parent="Theme.Material3.Dark.NoActionBar"`): Full-screen dark media viewer theme for `FullScreenImageActivity`, `FullscreenPhotoActivity`, and dark image preview dialogs.
- Never use `Theme.Material3.Light.NoActionBar` directly on Activities or layouts, and never add `android:statusBarColor`, `android:navigationBarColor`, `colorPrimaryVariant`, `colorSecondaryVariant`, or `android:fitsSystemWindows` in `themes.xml`.

### Color Roles (`res/values/colors.xml`, `res/values-night/colors.xml`, `res/values/attrs.xml`)
Always reference theme attributes (`?attr/...`) in layouts and `MaterialColors` / `ContextCompat` with `@color/md_theme_*` in Java—**zero hardcoded `#RRGGBB`/`#AARRGGBB` hex colors in UI layouts or `Color.parseColor` in Java**:

| Surface / Role | Layout Attribute | Color Token (`colors.xml` & `values-night/colors.xml`) |
| --- | --- | --- |
| Screen canvas | `?attr/colorSurface` | `@color/md_theme_surface` |
| Primary text / headings | `?attr/colorOnSurface` | `@color/md_theme_onSurface` |
| Secondary / helper text | `?attr/colorOnSurfaceVariant` | `@color/md_theme_onSurfaceVariant` |
| Elevated/outlined cards, toolbars | `?attr/colorSurfaceContainerLowest` | `@color/md_theme_surfaceContainerLowest` |
| Grouped wells / filled cards | `?attr/colorSurfaceContainerLow` | `@color/md_theme_surfaceContainerLow` |
| Subtle fills / chips | `?attr/colorSurfaceContainer` | `@color/md_theme_surfaceContainer` |
| Card borders / dividers | `?attr/colorOutlineVariant` | `@color/md_theme_outlineVariant` |
| Primary CTA / active state | `?attr/colorPrimary` / `?attr/colorOnPrimary` | `@color/md_theme_primary` / `@color/md_theme_onPrimary` |
| Tonal / highlighted wells | `?attr/colorPrimaryContainer` / `?attr/colorOnPrimaryContainer` | `@color/md_theme_primaryContainer` / `@color/md_theme_onPrimaryContainer` |
| Secondary / request emphasis | `?attr/colorSecondary` / `?attr/colorSecondaryContainer` | `@color/md_theme_secondary` / `@color/md_theme_secondaryContainer` |
| Positive / verified status | `?attr/colorTertiary` / `?attr/colorTertiaryContainer` | `@color/md_theme_tertiary` / `@color/md_theme_tertiaryContainer` |
| Errors / destructive actions | `?attr/colorError` / `?attr/colorErrorContainer` | `@color/md_theme_error` / `@color/md_theme_errorContainer` |
| Warning / pending status | `?attr/colorWarning` / `?attr/colorWarningContainer` | `@color/md_theme_warning` / `@color/md_theme_warningContainer` |
| Info / review status | `?attr/colorInfo` / `?attr/colorInfoContainer` | `@color/md_theme_info` / `@color/md_theme_infoContainer` |
| Dark media viewer | — | `@color/media_viewer_background`, `@color/media_viewer_surface`, `@color/media_viewer_onSurface`, `@color/media_viewer_scrim` |

*Exception*: `layout_invoice_pdf.xml` is an isolated A4 print-only layout rendered onto a white `PdfDocument` canvas; keep its fixed print ink colors isolated (`@color/pdf_border_gray` in `PdfGenerator.java`).

## 3. SDK 36 Edge-to-Edge & WindowInsets (`EdgeToEdgeHelper`)

Target SDK 36 enforces edge-to-edge rendering. **Never use `android:fitsSystemWindows="true"` in any XML layout.**

### Step 1: Enable Edge-to-Edge Before `setContentView(...)`
- **Standard light screens**: `EdgeToEdgeHelper.enableLight(this);`
- **Brand gradient headers** (dark status bar background with white status icons, light bottom nav): `EdgeToEdgeHelper.enableBrandHeader(this);` (`HomeActivity`, `SignInActivity`, `SignUpActivity`)
- **Dark full-screen media viewers**: `EdgeToEdgeHelper.enableDarkMedia(this);` (`FullScreenImageActivity`, `FullscreenPhotoActivity`)

### Step 2: Apply Non-Consuming WindowInsets via `EdgeToEdgeHelper`
`EdgeToEdgeHelper` captures initial view padding/margins once, includes `WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()`, handles RTL layout direction, and returns `windowInsets` unconsumed so sibling views receive insets too:

1. **Top App Bars**:
   - **AppBarLayout Wrapping Rule**: Always wrap `MaterialToolbar` inside `<com.google.android.material.appbar.AppBarLayout android:id="@+id/app_bar_layout" android:layout_width="match_parent" android:layout_height="wrap_content" ...>` and call `EdgeToEdgeHelper.applyTopInsetPadding(binding.appBarLayout)`. Never apply `applyTopInsetPadding` directly onto a fixed-height (`?attr/actionBarSize`) toolbar.
2. **Scrollable Lists & Content** (`RecyclerView`, `NestedScrollView`, `ScrollView`):
   - Set `android:clipToPadding="false"` in XML and call `EdgeToEdgeHelper.applyBottomInsetPadding(scrollViewOrRecycler)` (skip this on `RecyclerView`s sitting directly above a `BottomNavigationView`, which handles bottom insets natively).
3. **FABs & Floating Bottom Action Bars**:
   - Call `EdgeToEdgeHelper.applyBottomInsetMargin(binding.fab)` on `FloatingActionButton` / `ExtendedFloatingActionButton`.
4. **Forms & Sticky Save Footers (IME + Navigation Bar)**:
   - Call `EdgeToEdgeHelper.applyImeAndBottomInsetPadding(target)` on scrollable form containers (`NestedScrollView` / `ScrollView`) or sticky bottom action bars (`save_footer` / `btn_save_container`) so the soft keyboard never clips primary action buttons.
5. **Full-Screen Custom `Dialog`s**:
   - Use `R.style.Theme_EasySell_MediaViewer`, set `WindowCompat.setDecorFitsSystemWindows(window, false)`, configure light/dark bar icons with `WindowInsetsControllerCompat`, and call `EdgeToEdgeHelper.applyTopInsetMargin(closeButton)` (and `applyBottomInsetPadding` on any bottom overlay bar).

## 4. Material 3 Components & Typography Rules

- **Cards**: Always use `<com.google.android.material.card.MaterialCardView>` with `style="@style/CardOutlined"`, `style="@style/CardElevated"`, or `style="@style/CardFilled"`. Zero `androidx.cardview.widget.CardView`.
- **Toolbars**: Use `<com.google.android.material.appbar.MaterialToolbar>` with `app:navigationIcon="@drawable/ic_arrow_back"` (or `@drawable/ic_close`), `app:navigationContentDescription="@string/cd_back"`, and `app:titleTextAppearance="@style/TextAppearance.EasySell.HeadlineSmall"`.
- **Buttons**: Use project M3 styles (`@style/ButtonPrimary`, `@style/ButtonSecondary`, `@style/ButtonTertiary`, `@style/ButtonDanger`, `@style/ButtonSuccess`, `@style/ButtonTonal`, `@style/ButtonIcon`) or `Widget.Material3.Button.*`. Zero `Widget.MaterialComponents.*`.
- **Text Inputs & Dropdowns**: Use `style="@style/TextInputLayout"` (`Widget.Material3.TextInputLayout.OutlinedBox`) and `style="@style/TextInputLayout.ExposedDropdownMenu"` (`Widget.Material3.TextInputLayout.OutlinedBox.ExposedDropdownMenu`) with `MaterialAutoCompleteTextView`.
- **Chips**: Use `Widget.Material3.Chip.Filter` with `@color/chip_bg_selector` / `@color/chip_text_selector` for selectable chips, and `@style/Widget.EasySell.Chip.Status` for compact non-interactive status pills.
- **Dialogs**: Use `com.google.android.material.dialog.MaterialAlertDialogBuilder` instead of `android.app.AlertDialog.Builder` or `androidx.appcompat.app.AlertDialog.Builder`.
- **Typography**: Use `TextAppearance.EasySell.*` (`DisplaySmall`, `HeadlineMedium`, `HeadlineSmall`, `TitleMedium`, `TitleSmall`, `BodyLarge`, `BodyMedium`, `LabelLarge`, `LabelMedium`, `LabelSmall`).
- **Media & Avatars**: Use `ShapeableImageView` with `@style/ShapeAppearance.EasySell.Circle` (or `Medium`/`Large`) for avatars and thumbnails.
- **Charts (`MPAndroidChart`)**: Style datasets, axes, gridlines, and legends from `@color/md_theme_primary`, `@color/md_theme_primaryContainer`, `@color/md_theme_onSurface`, `@color/md_theme_onSurfaceVariant`, and `@color/md_theme_outlineVariant`.

## 5. Accessibility & Touch Targets

- **Minimum `48dp x 48dp` Touch Target**: Every interactive button, back/close icon, info icon, overflow menu button, and delete icon must be at least `@dimen/touch_target_min` (`48dp x 48dp`, e.g. `style="@style/ButtonIcon"`).
- **Content Descriptions**: Provide `android:contentDescription` on all interactive icon controls and meaningful images; mark purely decorative icons with `android:importantForAccessibility="no"`.
- **Icons**: Use vector drawables in `res/drawable/` (e.g., `@drawable/ic_info`, `@drawable/ic_arrow_back`, `@drawable/ic_close`, `@drawable/ic_pending_actions`, `@drawable/ic_fact_check`, `@drawable/ic_history`, `@drawable/ic_account_balance`); never reference `@android:drawable/ic_menu_*` or `@android:drawable/ic_dialog_info`.

## 6. Verification Checklist & Commands

Run from `android/` before finishing any UI change:
1. Build: `.\gradlew.bat :app:assembleDevDebug`
2. Unit Tests: `.\gradlew.bat :app:testDevDebugUnitTest`
3. Lint: `.\gradlew.bat :app:lintDevDebug`

Static audit checks on `android/app/src/main/` (all must be **0** unless noted):
- `androidx.cardview.widget.CardView` in `res/layout/*.xml` == `0`
- `Widget.MaterialComponents` in `res/layout/*.xml` and `res/values/styles.xml` == `0`
- `fitsSystemWindows` in `res/layout/*.xml` and `res/values/*.xml` == `0`
- `Theme.EasySellHarshu`, `AppTheme`, `Theme.Material3.Light.NoActionBar` in `AndroidManifest.xml` and `res/layout/*.xml` == `0`
- `statusBarColor`, `navigationBarColor`, `colorPrimaryVariant`, `colorSecondaryVariant` in `res/values/*.xml` == `0`
- `Color.parseColor` in `src/main/java/com/easysell/*.java` == `0`
- Hardcoded `#RRGGBB`/`#AARRGGBB` in `res/layout/*.xml` (excluding `layout_invoice_pdf.xml`) == `0`
- `@android:drawable/ic_menu_` and `@android:drawable/ic_dialog_info` in `res/menu/*.xml` and `res/layout/*.xml` == `0`
- `EdgeToEdgeHelper.enable` present in every `*Activity.java`
