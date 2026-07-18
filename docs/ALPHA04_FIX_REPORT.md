# Gemora Native 2.0.0-alpha04 修复报告

## 本次修复

1. Prompt 执行说明过滤：识别跨流式分片的“需要详细环境描写 / 触发标签 / 顶部栏必须输出在正文之前”等规划内容，避免其进入聊天正文。
2. 折叠卡片：继续以 `messageId + nodeId` 为唯一状态键；每张尾部状态卡独立保存展开状态，不共享或互相覆盖。
3. 记忆区布局：时间戳、编号、竖线等长记录不再误判为键值字段；改按整行自然换行，避免内容挤成竖排。
4. 新建设置和新建 Prompt 产品默认模型更新为 `deepseek-v4-pro`；此前使用旧默认 `deepseek-chat` 的本地默认值会无损升级为 V4 Pro。

## 数据兼容

- 包名：`com.workflowai.gemora.native`
- versionCode：`103`
- Room 数据库版本保持 `1`，没有 destructive migration。
- 签名证书保持不变。请直接覆盖安装，切勿先卸载旧版，既有矩阵、会话、消息、记忆、折叠状态和设置会保留。

## 验证

- `:core:parser:testDebugUnitTest`：通过，含截图同类 Prompt 规划泄漏回归测试。
- `:app:testDebugUnitTest`：通过。
- `:core:network:testDebugUnitTest`：通过。
- `:app:assembleRelease`：通过。
- APK v2 签名验证通过；证书 SHA-256：`7e5f5248c73768ca2b1d4da4e4079f5c15d28c5612578404973590923a9657f7`。
