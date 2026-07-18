# Gemora Native 2.0.0-alpha05 修复报告

## 截图问题的根因与修复

- 思考泄漏：模型把“隐藏的第 N 步分析”和检查清单放在 content 字段。流式过滤器现识别这些标题并在进入富文本渲染前丢弃。
- 记忆区竖排：带日期/时间的长行被误判成“字段名：值”，字段名占满宽度后把值压缩为单字符列。日期、编号和竖线记录现按整行正文自然换行。
- 折叠卡片：每个 details 都使用稳定的 `messageId + nodeId` 独立状态。标题改为完整 52dp 原生点击面，不依赖小箭头命中；一个卡片展开不会关闭另一个。

## 新功能

- 矩阵主页：从已有 Prompt 产品提取的标签显示为快速筛选标签。
- 创建/编辑 Prompt 产品：可手动输入标签，也可直接点击已有标签复用，避免重复填写。
- Prompt 产品删除：矩阵列表的删除图标可删除产品及其自身关联数据。
- 对话删除：聊天页历史菜单每条会话提供删除图标。

## 数据安全和验证

- 包名：`com.workflowai.gemora.native`；versionCode：`104`；Room schema 仍为 `1`。
- 请直接覆盖安装，不要卸载旧版；非删除操作不会影响旧存档。
- 已通过 `:core:parser:testDebugUnitTest`、`:app:testDebugUnitTest`、`:core:network:testDebugUnitTest` 以及 `:app:assembleRelease`。
- APK v2 签名验证通过；证书 SHA-256：`7e5f5248c73768ca2b1d4da4e4079f5c15d28c5612578404973590923a9657f7`。
