# Gemora Native 2.0.0-alpha09 pipeline fix report

## Scope

- Android native project only. No Web source was modified.
- Package remains `com.workflowai.gemora.native`.
- Room schema remains version 1 and the existing signing certificate is retained, so installing over alpha08 preserves local archives.

## Root causes

### Fold cards

`ChatScreen` kept a Compose-local `foldOverrides` map while `GemoraViewModel` also kept `FoldStateStore` and merged Room values. A click therefore wrote one state immediately and another asynchronously. Streaming recomposition could restore a different layer. The card also had nested click handlers on its outer frame and header.

The local map and duplicate click handlers were removed. The header now has one `detectTapGestures` binding. It reports the tap coordinate and component instance to `GemoraViewModel.toggleFold()`. `FoldStateStore` performs an atomic toggle from its latest in-memory override, so rapid taps do not depend on delayed UI feedback.

Stable node key:

`conversationId:messageId:details:parserPath:detailsIndex`

Example:

`conversation-a:message-a:details:root:0`

The log tag `GemoraFoldState` records conversationId, messageId, nodeId/nodeKey, tap coordinate, old/new expanded state, `triggerSource=user_click`, component recreation, and componentId.

### Reasoning leakage

The transport already recognized DeepSeek-compatible private fields, but explicit `<reasoning>` blocks were not included in the content-channel state machine. The model contract also needed a stronger final-output-only instruction.

Raw SSE structure handled by the actual client:

- `choices[].delta.content` or `choices[].message.content`: visible final content.
- `choices[].delta.reasoning_content`
- `choices[].delta.reasoning`
- `choices[].delta.analysis`
- `choices[].delta.thinking_content`
- `choices[].delta.thinking`: private reasoning aliases.
- `choices[].finish_reason`, `usage`, and `model`: completion metadata.

`DeepSeekClient` maps those channels into separate `DeepSeekStreamDelta.content` and `.reasoning` values. `ReasoningGate` additionally diverts `<think>`, `<analysis>`, and `<reasoning>` blocks across arbitrary chunk boundaries. Only accepted final deltas are appended to the rich parser and Room `content`; reasoning text remains absent from persisted message content. Existing history is cleaned on read without overwriting the original database row.

Debug builds record raw SSE JSON with `GemoraSseRaw` and final/AST/Compose node types with `GemoraPipeline`. Release builds intentionally do not record raw model content.

### Dialogue color

The parser supported `<font color>` but did not treat `<span style="color:...">` as an inline colored frame. It could therefore strip the span while rendering its text with the default color.

`StreamingRichTextParser` now supports:

- `<font color="#RGB">`
- `<font color="#RRGGBB">`
- `<font color="#AARRGGBB">`
- `<font style="color:#RRGGBB">`
- `<span style="color:#RRGGBB">`

Incomplete tags remain buffered across SSE chunks. Valid values become `ColoredTextNode`; invalid values preserve text and fall back to the surrounding/default color. `NativeRichContent.RichInlineText` renders these nodes into `AnnotatedString` spans.

The hidden system contract now requires actual fixed-color dialogue tags, stable per-character colors, and uncolored narration.

## Main modified files

- `app/src/main/java/com/workflowai/gemora/GemoraViewModel.kt`
- `app/src/main/java/com/workflowai/gemora/FoldStateStore.kt`
- `app/src/main/java/com/workflowai/gemora/GemoraApp.kt`
- `feature/chat/src/main/java/com/workflowai/gemora/feature/chat/ChatScreen.kt`
- `feature/chat/src/main/java/com/workflowai/gemora/feature/chat/NativeRichContent.kt`
- `core/network/src/main/java/com/workflowai/gemora/core/network/DeepSeekClient.kt`
- `core/parser/src/main/java/com/workflowai/gemora/core/parser/ReasoningGate.kt`
- `core/parser/src/main/java/com/workflowai/gemora/core/parser/StreamingRichTextParser.kt`
- corresponding parser, network, and fold-store unit tests

## Automated verification

Passed:

- `:core:parser:testDebugUnitTest`
- `:core:network:testDebugUnitTest`
- `:app:testDebugUnitTest`
- `:app:assembleRelease`
- release lint-vital tasks

Coverage includes ten rapid fold toggles, independent duplicate-title cards, stable keys during streaming, DeepSeek reasoning aliases, three explicit reasoning tags across chunks, font/span colors across every split boundary, and invalid-color fallback.

## APK verification

- Version: `2.0.0-alpha09` (`versionCode 108`)
- Signature: APK Signature Scheme v2 verified
- Signer SHA-256: `7e5f5248c73768ca2b1d4da4e4079f5c15d28c5612578404973590923a9657f7`
- APK SHA-256: `CB1E14DF1073D56D4FDF8CC42F62C4A680CE4A8961AA285843285C86889CB612`

## Remaining validation boundary

No Android hardware or emulator was connected to this workspace, so a real-device recording, screenshot, and physical touch log could not be honestly produced here. The diagnostic chain is included for a device run. Relevant log tags are `GemoraFoldState`, `GemoraSseRaw` (debug only), and `GemoraPipeline` (debug only).
