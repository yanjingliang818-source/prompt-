# Gemora Native v2.0.0-alpha03 构建报告

- 构建时间：2026-07-13
- 正式包名：`com.workflowai.gemora.native`
- 版本：`2.0.0-alpha03`（versionCode 102）
- Android：minSdk 24 / targetSdk 36
- 架构：Kotlin + Jetpack Compose + Room + OkHttp，无 WebView
- APK：`release/Gemora-Native-v2.0.0-alpha03.apk`
- SHA-256：`07560AA9E80014150AE49EA5713767103939105934477B7C48BC6AFFCE909894`

## 已通过

- 10 个 Gradle 模块工程识别与依赖解析
- Debug 与签名 Release Kotlin/Compose 全量编译
- Release APK 构建
- APK Signature Scheme v2 签名验证
- Manifest、包名、启动 Activity、权限、SDK 与资源验证
- 原生 RenderNode 颜色格式测试
- 流式 font/details/code block/危险标签/缺失闭合解析测试
- Room 消息分支路径与循环容错测试
- DeepSeek V4 SSE 正文、思考、`usage:null`、空 `choices`、多行事件、结束事件与鉴权请求测试
- 温度、Top P、存在惩罚、频率惩罚和最大回复长度请求参数测试
- 状态栏、刘海/挖孔与横屏安全区的原生布局编译检查
- 用户、AI 与结构化短消息气泡内容自适应；操作区最小 44dp 触控目标
- 流式解析节点缓存、按帧 UI 更新和用户上滑后暂停自动跟随
- 150–220ms 原生页面转场与减少动态效果降级路径
- ReasoningGate SSE 正文/思考严格分流及旧历史兼容清洗
- `<think>`、`<analysis>`、内部标签判断与独立 `-->` 跨分片过滤
- SceneCard、金粉双层 TailDetailsCard、紧凑字段排版和稳定 Emoji 映射
- 稳定 `conversationId + messageId + parserPath + detailsIndex` 折叠 Key
- 微信群聊标题、时间、头像、昵称和左右气泡结构解析
- 用户消息 50,000 字无损编辑并从原消息位置建立新分支
- 共 28 项 JVM 单元测试：model 1 / parser 19 / data 2 / network 6，0 失败

## 数据安全

- 原生包名与 Web APK 分离，安装本 APK不会覆盖 Web 应用或其旧存档。
- 本版本沿用 alpha01/alpha02 的正式包名、签名证书和 Room v1 数据库结构；直接覆盖安装会保留既有矩阵、会话、消息、记忆、折叠状态与设置。
- 原生数据库文件名和正式包名保持稳定，后续升级使用 Room Migration，不启用破坏性迁移。
- API Key 使用 Android Keystore + AES/GCM，本机数据库和导出内容不保存明文密钥。

## 验证边界

已安装 Android Emulator 36.6.11、API 35 x86_64 镜像并创建 `Gemora_API35`。当前 Windows 会话没有管理员权限，无法注册 AEHD Hypervisor 驱动；软件模拟运行无法在可接受时间内启动 ADB。因此本轮完成了静态 APK、自动化单元测试、Release lint vital、签名和构建链路验证，但无法伪造或提交真机验收截图。
