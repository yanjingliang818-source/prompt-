# Gemora Native Design System

## Register

product

## Visual Direction

Lively role-play UI with a lavender foundation and warm cream story/status surfaces. Pink and gold are semantic accents for panel titles, progress, and fold affordances; dark brown/ink carries readable body text.

## Color Tokens

- Canvas: `#FAF9FC`; ink: `#17151D`; lavender: `#8A83DA`.
- Scene surface: `#FFFDFD`; scene ink: `#2E2930`.
- Tail surface: `#FFFBF7`; outer border: `#E0B62E`; inner border: `#F19AB8`.
- Tail title: `#D91F68`; tail body: `#5B342D`; muted tail body: `#75544C`.
- Model-authored inline colors remain bounded and are contrast-checked before display.

## Typography

Use the existing SansSerif Material typography and `sp` units. Body and panel values must use soft wrapping and no text truncation. Paragraphs retain independent vertical rhythm.

## Components

- Scene cards: white inner surface on a pale lavender frame, always visible.
- Tail details: cream surface, two-layer pink/gold border, Emoji title, dashed divider, arrow affordance.
- Status fields: title/Emoji row followed by a full-width body row with a two-glyph responsive indent.
- Group chat: light gray surface, fixed avatar slot with deterministic initial fallback, width-limited bubbles only.

## Responsive Rules

Use `fillMaxWidth` for status and narrative content. Only chat bubbles use a constrained width. Validate at 360dp, 412dp, 1080x1920, and enlarged system font scales.
