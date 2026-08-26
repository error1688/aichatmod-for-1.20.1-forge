# DS 助手 (DS Assistant)

一个 Minecraft 1.20.1 (Forge) 客户端模组：监听游戏聊天，调用 OpenAI 兼容接口
（默认 DeepSeek）为其他玩家的消息生成 AI 回复。

> 本仓库为重构版本（v2.0.0）：包名迁移至 `io.github.error1688.dsassistant`，
> 按职责分层重组代码，修复了旧版的若干 Bug。**不兼容旧版配置文件**（见下方"配置"）。

## 功能

- **两种回复模式**
  - 自动回复：命中黑/白名单的玩家发言时自动请求 AI 并以你的身份回复
  - 可点击回复：在聊天消息后追加 `[AI回复]` 按钮，点击才生成回复
- **人格预设**：专业 MC 玩家 / 孙吧黄牌 / 猫娘 / 自定义提示词
- **玩家名单**：白名单（仅这些玩家触发）或黑名单（忽略这些玩家）
- **快捷键**（可在按键设置中修改）：`H` 开关模组，`J` 打开配置界面
- **客户端命令**：
  - `/dsassistant reply <player> <message>` —— 手动为某条消息请求 AI 回复
  - `/dsassistant usage` —— 查看请求次数与 token 消耗
- **配置界面**（J 键或模组菜单进入）：模式、人格、模型、名单、maxTokens / temperature 等
- **用量统计**：请求次数和 token 消耗实时显示

## 构建

要求 JDK 17+（Gradle 工具链会自动下载合适的 JDK）：

```bash
./gradlew build
```

产物位于 `build/libs/`。开发环境可用 `./gradlew runClient` 启动测试客户端。

## 配置

| 文件 | 内容 |
| --- | --- |
| `config/dsassistant-client.toml` | 模组开关、模式、人格、名单等 |
| `config/dsassistant_credentials.json` | `apiKey` 与 `apiUrl`（默认 DeepSeek 接口地址） |

**API Key 请勿泄露给他人**；该文件不会被上传，但请避免截图/分享。

## 代码结构

```
io.github.error1688.dsassistant
├── DsAssistantMod          主入口（注册配置）
├── ai                      AI 调用层
│   ├── AiChatService       HTTP 客户端、请求组装、重试、响应解析
│   ├── AiResult            成功/失败结果值对象
│   ├── ChatMessage         对话历史消息（record）
│   ├── ConversationHistory 有界线程安全历史
│   └── Personality         人格预设与内置提示词
├── chat                    聊天交互层
│   ├── AiReplySender       统一的回复投递出口（发公屏 or 报错提示）
│   ├── ChatListener        聊天事件处理 + 名单过滤
│   └── ReplyMode           自动回复 / 可点击回复
├── command                 /dsassistant 命令
├── config                  TOML 配置 + 凭证存储
├── ui                      配置界面 + 快捷键
└── usage                   用量统计
```

## 重构要点（相对 v1.x）

1. **修复死回调**：旧版 `AIHandler.requestAIResponse` 的 callback 从未被调用，
   `ChatListener`/命令里传入的回复逻辑全是死代码；现在回调保证在主线程执行且必然被调用。
2. **统一投递路径**："发送到公屏还是显示错误" 只在 `AiReplySender` 一处决定；
   删除了散落三处的重复逻辑和全局 `sendingAIResponse` 标志位
   （自己发言的回显改由本地玩家名过滤，无竞态）。
3. **线程安全**：用量统计改用 `AtomicLong`；对话历史改为结构化 record +
   同步的有界队列，替代脆弱的 `"role:content"` 字符串拼接。
4. **HTTP 升级**：`HttpURLConnection` → `java.net.http.HttpClient`（守护线程池、超时、失败重试）。
5. **凭证合并存储**：两个几乎相同的 txt 存储类合并为一个 JSON 存储。
6. **配置界面重写**：保存时直接读取控件状态，不再解析按钮文字；
   新增 maxTokens / temperature 输入框；滚动范围按实际内容计算。
7. **杂项清理**：包名规范化、移除打进 jar 的无用图片资源、日志统一。

## 截图

<img width="1708" height="960" alt="2026-02-20_16 41 40" src="https://github.com/user-attachments/assets/b451e4bb-1af8-4df6-be51-8c6b513342d0" />
<img width="1708" height="960" alt="2026-02-20_16 41 45" src="https://github.com/user-attachments/assets/183832b0-fa7b-41b7-8f69-19b2cf613707" />

## 许可

All Rights Reserved。原作者 error168。
