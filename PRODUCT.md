# Product

## Register

product

## Users

Mobile users who use Gemora for immersive role-play, story continuation, and AI character conversations while reading on narrow phone screens.

## Product Purpose

Gemora turns model responses into a safe, native Android conversation surface. The product must keep visible story, dialogue, scene metadata, status panels, and reasoning state distinct while streaming, without exposing transport markup or private model thinking.

## Brand Personality

Lively, ornate, and strongly character-driven. Decorative color, Emoji, and panel framing may add role-play energy, but readable story flow and trustworthy state remain primary.

## Anti-references

Avoid raw HTML/SSE in the UI, exposed chain-of-thought, WebView-like rendering, duplicate scene metadata, narrow fixed columns, single-character vertical wrapping, lost group-chat messages, and decorative UI that hides the final content.

## Design Principles

- Show safe visible content as soon as its protocol meaning is known.
- Let story and dialogue occupy the available reading width.
- Use color and framing to reinforce character context without sacrificing contrast.
- Keep fold state and parsing identity structural and stable across streaming.
- Treat malformed model markup as recoverable input, never as UI code.

## Accessibility & Inclusion

Target WCAG AA contrast for application-owned UI and model-authored colors where they can be safely normalized. Respect Android system font scaling, soft-wrap long content, preserve readable touch targets, and provide reduced-motion behavior for fold transitions.
