# Gemora Native 2.0.0-alpha06 修复报告

## 修复内容

1. 输出完整性：系统请求增加“保留所有提示词定义模块”的约束，默认最大回复长度升级至 16384 token；原有 8192 默认值自动无损升级。
2. 折叠点击：移除会覆盖最后一张信息卡的悬浮回到底部按钮；所有 details 标题维持完整原生点击面，多卡片状态独立。
3. 正文间距：连续换行最多保留一个空行，避免正文与信息卡之间出现过长留白。
4. 删除确认：删除 Prompt 产品前弹出确认对话框，说明关联内容会删除。
5. 用户消息操作：复制与可编辑操作紧贴对应用户气泡并右对齐。
6. 前置内容过滤：新增真实数据需求、基础系统标签判断、前置规则、输出前检查等标记；这些内容在流式解析阶段不进入正文。

## 验证

- `:core:parser:testDebugUnitTest`、`:app:testDebugUnitTest`、`:core:network:testDebugUnitTest` 通过。
- `:app:assembleRelease` 通过。
- 包名 `com.workflowai.gemora.native`，versionCode `105`，Room schema 保持 `1`。
- APK v2 签名通过，继续直接覆盖安装即可保留存档。
