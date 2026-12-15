---
name: PrMaterial
description: A steady public works schedule-of-rates visual system for procurement and inventory.
colors:
  primary: "#46523A"
  primary-light: "#C2CCB0"
  secondary: "#5E6A50"
  secondary-light: "#CAD3BE"
  signal-rust: "#8B4A31"
  signal-rust-light: "#E5B39E"
  ink: "#282920"
  ink-dark: "#ECEBDD"
  paper: "#F3F1E8"
  paper-dark: "#191A16"
  surface-dark: "#24251F"
  surface-variant: "#E9E6DA"
  surface-variant-dark: "#303129"
  text-muted: "#57584E"
  text-muted-dark: "#C0BFB1"
  outline: "#D0CEC2"
  outline-dark: "#65665B"
  error: "#963D31"
  error-dark: "#E4A093"
  light-surface: "#FDFCF8"
  primary-container: "#E1E6D7"
  secondary-container: "#E5E8DD"
  tertiary-container: "#F1E0D7"
typography:
  headline-medium:
    fontFamily: "Roboto, sans-serif"
    fontSize: "28sp"
    fontWeight: 600
    lineHeight: "34sp"
  headline-small:
    fontFamily: "Roboto, sans-serif"
    fontSize: "24sp"
    fontWeight: 600
    lineHeight: "30sp"
  title-large:
    fontFamily: "Roboto, sans-serif"
    fontSize: "20sp"
    fontWeight: 600
    lineHeight: "26sp"
  title-medium:
    fontFamily: "Roboto, sans-serif"
    fontSize: "16sp"
    fontWeight: 500
    lineHeight: "22sp"
  body-large:
    fontFamily: "Roboto, sans-serif"
    fontSize: "16sp"
    fontWeight: 400
    lineHeight: "24sp"
  body-medium:
    fontFamily: "Roboto, sans-serif"
    fontSize: "14sp"
    fontWeight: 400
    lineHeight: "20sp"
  body-small:
    fontFamily: "Roboto, sans-serif"
    fontSize: "13sp"
    fontWeight: 400
    lineHeight: "18sp"
  label-large:
    fontFamily: "Roboto, sans-serif"
    fontSize: "14sp"
    fontWeight: 500
    lineHeight: "20sp"
  label-small:
    fontFamily: "Roboto, sans-serif"
    fontSize: "12sp"
    fontWeight: 500
    lineHeight: "16sp"
rounded:
  small: "8dp"
  medium: "12dp"
  large: "16dp"
spacing:
  content-horizontal: "20dp"
  compact: "8dp"
  standard: "12dp"
  card-horizontal: "16dp"
components:
  button-primary:
    backgroundColor: "{colors.primary}"
    textColor: "#FFFFFF"
    rounded: "{rounded.medium}"
    height: "48dp"
  field-outlined:
    backgroundColor: "{colors.paper}"
    textColor: "{colors.ink}"
    rounded: "{rounded.medium}"
  status-chip:
    rounded: "{rounded.small}"
    padding: "5dp 9dp"
  item-fact-card:
    backgroundColor: "{colors.light-surface}"
    textColor: "{colors.ink}"
    rounded: "14dp"
    padding: "14dp 16dp"
---

# Design System: PrMaterial

## Overview

**Creative North Star: "The Public Works Ledger"**

PrMaterial uses the visual restraint of a working schedule of rates: warm paper, legible ink, muted olive for ordinary actions, and rust for attention or elevated status. It is native Android Material 3, with familiar controls and a compact hierarchy that keeps operational facts easy to scan.

The meaningful content moments are the requested item facts and the shared inventory balances. Request cards keep description, quantity and unit, and required date in a stable value line, with requester and optional details nearby. Asset discovery opens shared section folders, then Lines and their machines; the request list remains the direct destination inside a selected workspace. Product name, roles, and data semantics remain PrMaterial's.

**Key Characteristics:**
- Warm paper and ink surfaces with olive action color and rust signal color.
- Native Roboto hierarchy and Material 3 controls.
- Item facts and available stock receive clear value emphasis.
- Stable spacing and rounded containers support dense operational lists.

## Colors

The palette pairs warm paper neutrals with quiet olive actions and a restrained rust signal; dark mode uses the lighter members of those roles.

### Primary
- **Schedule Olive** (`{colors.primary}`): Main light-theme action and quantity emphasis.
- **Pale Olive** (`{colors.primary-light}`): Primary action in dark mode.

### Secondary
- **Moss Green** (`{colors.secondary}`): Secondary state and supporting emphasis.
- **Soft Moss** (`{colors.secondary-light}`): Secondary role in dark mode.

### Tertiary
- **Signal Rust** (`{colors.signal-rust}`): Attention and PR-raised/under-review states.
- **Rust Tint** (`{colors.signal-rust-light}`): Tertiary role in dark mode.

### Neutral
- **Warm Paper** (`{colors.paper}`) and **Clean Paper** (`{colors.light-surface}`): Light app background and cards.
- **Ledger Ink** (`{colors.ink}`): Main light-theme text; **Night Ink** (`{colors.paper-dark}`) is dark background.
- **Dark Surface** (`{colors.surface-dark}`): Dark theme card surface.
- **Paper Variant** (`{colors.surface-variant}`): Light grouped surface; the dark variant is `{colors.surface-variant-dark}`.
- **Muted Ink** (`{colors.text-muted}`) and its light-on-dark counterpart (`{colors.text-muted-dark}`): supporting labels and metadata.
- **Soft Outline** (`{colors.outline}`) and **Dark Outline** (`{colors.outline-dark}`): field and divider outlines.
- **Error Red** (`{colors.error}`) and **Dark Error** (`{colors.error-dark}`): validation and destructive error state.

### Named Rules
**The Ledger Roles Rule.** Use Material color roles for actions, supporting state, and errors; keep status chips on a low-opacity role-colored fill with matching text.

## Typography

**Display Font:** Roboto (Android sans-serif fallback)
**Body Font:** Roboto (Android sans-serif fallback)
**Label/Mono Font:** Roboto; no distinct mono face is configured.

**Character:** A compact, neutral platform hierarchy keeps labels and item facts precise without introducing a separate display voice. No tabular numeral feature is configured.

### Hierarchy
- **Headline medium** (600, 28sp, 34sp): Main screen headings.
- **Headline small** (600, 24sp, 30sp): Secondary screen and editor headings.
- **Title large** (600, 20sp, 26sp): Prominent counts and section headings.
- **Title medium** (500, 16sp, 22sp): Cards, item descriptions, and subsections.
- **Body large** (400, 16sp, 24sp): Base reading text.
- **Body medium** (400, 14sp, 20sp) and **Body small** (400, 13sp, 18sp): Supporting content and metadata.
- **Labels** (500, 14sp/20sp and 12sp/16sp): Navigation, field labels, and compact metadata.

## Layout

Screens use native Compose layouts and Material scaffolds. Assets pages use 20dp horizontal content insets, vertically scrolling lists, and 8–10dp item gaps; cards commonly use 16dp internal padding. Forms preserve keyboard usability with IME-aware layout. At the signed-in home, Create, Join, and Assets are bottom navigation destinations. Assets opens shared section folders, then Lines, then machines. After selecting a workspace, the request list is its direct working destination.

## Elevation & Depth

Depth comes from Material 3 cards and tonal surface roles. Source code does not define a custom shadow vocabulary or motion tokens; retain platform Material behavior instead of adding a new shadow or animation rule.

## Shapes

The theme defines small, medium, and large corners at 8dp, 12dp, and 16dp. Reused cards commonly use 12–14dp corners; outline fields use 12dp. Controls and cards are softly rounded, with no decorative geometry system.

## Components

### Buttons
- **Character:** Familiar, full-width Material actions make the next step clear in forms.
- **Primary:** Olive filled button; common create/save actions use 48dp height and some authentication actions use 52dp.
- **Secondary:** Outlined buttons mark alternatives; text buttons handle inline and destructive actions.

### Chips
- **Status:** Compact 8dp rounded chip with 9dp horizontal and 5dp vertical padding; role-colored text sits on a matching fill at 12% opacity.

### Cards / Containers
- **Corner style:** Usually 12–14dp in operational lists.
- **Background:** Theme surface, with primary container reserved for grouped operational context.
- **Internal padding:** Commonly 16dp; request cards use 16dp horizontal and 14dp vertical.
- **Request facts:** Description leads; quantity and unit share an emphasized line with required date alongside. Requester and optional details follow.
- **Inventory:** Give PU Belts, Bearing, and Spares equal section tabs; keep available/taken quantity, requester, and source request with each stock item.

### Inputs / Fields
- **Style:** Material outlined text field, usually full-width and 12dp rounded.
- **Focus and validation:** Material interaction treatment; errors use the theme error role.

### Navigation
- **Home:** Material bottom bar with Create, Join, and Assets destinations.
- **Assets:** Shared section folders lead to Lines and their machines; add machines only inside a selected Line.
- **Workspace:** The owner dashboard opens Inventory and Requests folders. Requests leads to member folders and each member's request history; member dashboards keep New request and My requests visible.

### Signature Component: Request Item Fact Line
Keep quantity and unit together as one emphasized value; align the required date on that same row. This preserves the decision facts in one stable scan line.

## Do's and Don'ts

### Do:
- **Do** use Material color roles for surfaces, actions, metadata, and status.
- **Do** keep quantity and unit together, with required date on the same item fact line.
- **Do** retain requester and source-request attribution with inventory balances.
- **Do** preserve scaffold insets and keyboard-aware form space.

### Don't:
- **Don't** introduce a decorative display face; the shipped hierarchy uses Android's default Roboto family.
- **Don't** claim tabular numerals are configured; the type source defines no such feature.
