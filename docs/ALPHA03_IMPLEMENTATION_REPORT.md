# Gemora Native alpha03 实施报告

## 1. 根因

- 所有 `<details>` 曾共用一套深色主题，导致顶部场景信息与回复尾部状态卡职责混淆。
- DeepSeek 的 reasoning 字段虽与 content 分开接收，但 UI 仍提供“查看思考过程”，且 content 内缺少跨 SSE 分片的 `<think>/<analysis>` 泄漏过滤。
- 折叠节点缺少包含会话与解析路径的结构 Key，流式重建和重复标题可能造成状态对应错误。
- 微信语义标签只会降级成普通容器/气泡，没有完整的消息内群聊背景、时间、头像和对齐规则。
- 用户消息操作暴露的是技术概念“从这里分支”，没有可编辑的中文输入流程。

## 2. 真实调用链

`DeepSeekClient.parseDelta` → `GemoraViewModel.generateAssistant` → `ReasoningGate` → `StreamingRichTextParser` → `ChatScreen.AssistantMessage` → `NativeRichContent` → `AiMessageRenderer`。

所有实现均位于 `native-android/`，未修改 Web 源码，未使用 WebView。

## 3. Reasoning 与正文分流

- `core/network/.../DeepSeekClient.kt`：把 `reasoning_content`、`reasoning`、`analysis`、`thinking_content`、`thinking` 统一映射为 reasoning channel，`content` 始终是独立 final channel。
- `core/parser/.../ReasoningGate.kt`：逐分片状态机过滤 `<think>`、`<analysis>` 和明确内部标签段，只输出 `finalContentDelta`。
- `app/.../GemoraViewModel.kt`：只有 `finalContentDelta` 写入 `assistant.content` 和富文本解析器；新消息不再持久化具体思考文本，仅向 UI 暴露“是否发生过思考”的状态。
- 旧消息读取、历史预览、矩阵预览和再次发送到模型前都会调用 `ReasoningGate.cleanFinalContent()`。

## 4. 顶部与尾部组件

- `feature/chat/.../NativeRichContent.kt`
  - `AiMessageRenderer`：按节点顺序渲染整条消息，并将顶层场景信息提升到回复开头。
  - `SceneCard`：首个 SCENE/当前情况节点固定为不可折叠暖白卡，不显示标题和箭头。
  - `TailDetailsCard`：其余 details 固定使用金色外框、粉色内框、玫红标题、虚线分隔和紧凑正文。
  - `StatusFieldRenderer`：负责 14.5sp / 21sp 字段排版、列表和 Emoji 标签归一化。
  - `WechatChatRenderer`：消息内部灰色群聊背景、标题、时间、头像、昵称、左右白色/绿色气泡。
- `core/design/.../GemoraTheme.kt`：`GemoraDynamicUiTokens` 是上述场景卡与尾部状态卡的唯一视觉参数源。

## 5. Emoji 映射

映射位于 `feature/chat/.../NativeRichContent.kt` 的 `fieldEmoji()` 与 `panelEmoji()`。同义标签先归一化，模型自带的错误前缀 Emoji 会被移除，再应用稳定映射；未知字段使用 `🏷️`。

## 6. FoldStateStore 与 Key

- 唯一内存状态源：`app/.../FoldStateStore.kt`。
- 持久状态源：现有 Room `fold_states`，数据库版本保持 v1。
- Details Key：`conversationId + messageId + parserPath + detailsIndex`，示例：`conversation:message:details:root/container[0]:1`。
- `TailDetailsCard` 不创建内部 remember 状态，只读取 `foldStates[node.id]`；标题整行只有一个点击处理器。
- `GemoraViewModel.updateFold()` 仅接收 `user_click`，Debug 日志记录 nodeKey、oldState、newState、triggerSource。

## 7. “可编辑”

- `feature/chat/.../ChatScreen.kt`：`MessageActionSheet` 对用户消息显示“可编辑”，AI 消息不显示；`MessageEditDialog` 使用中文 IME 兼容字段，支持换行、Emoji 与 50,000 字原文。
- `app/.../GemoraViewModel.kt`：`editUserMessage()` 以原消息的 parentId 创建同级新分支，保留原消息和旧回复，再从编辑内容生成新回复。取消不会写库；API 失败时编辑后的用户消息已保存在分支中。

## 8. 微信兼容

解析器支持：`wechat-chat/wechat`、`chat-header`、`chat-time`、`chat-message`、`avatar`，并继续兼容原有 `chat-bubble`、彩色 font、details、Markdown 和安全图片占位。

## 9. 验证

- Kotlin/Compose Debug 与签名 Release 编译通过。
- Release lint vital 通过。
- APK Signature Scheme v2 验证通过；签名证书与 alpha01/alpha02 相同。
- Room 数据库仍为 version 1，无 schema 迁移或破坏性迁移。
- 28 项 JVM 测试全部通过，0 failures。
- 模拟器资源已就绪，但当前非管理员 Windows 会话无法注册 AEHD Hypervisor，未能启动 ADB 设备，因此没有伪造真机截图。管理员安装驱动后可继续截图验收。

## 10. 本轮主要修改文件

- `app/build.gradle.kts`
- `app/src/main/java/com/workflowai/gemora/GemoraApp.kt`
- `app/src/main/java/com/workflowai/gemora/GemoraViewModel.kt`
- `app/src/main/java/com/workflowai/gemora/FoldStateStore.kt`
- `core/design/src/main/java/com/workflowai/gemora/core/design/GemoraTheme.kt`
- `core/network/src/main/java/com/workflowai/gemora/core/network/DeepSeekClient.kt`
- `core/parser/src/main/java/com/workflowai/gemora/core/parser/ReasoningGate.kt`
- `core/parser/src/main/java/com/workflowai/gemora/core/parser/StreamingRichTextParser.kt`
- `feature/chat/src/main/java/com/workflowai/gemora/feature/chat/ChatScreen.kt`
- `feature/chat/src/main/java/com/workflowai/gemora/feature/chat/NativeRichContent.kt`
- `feature/settings/src/main/java/com/workflowai/gemora/feature/settings/SettingsScreen.kt`
- 对应 parser/network 单元测试文件。
