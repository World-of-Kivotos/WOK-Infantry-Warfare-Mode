# DeepSeek 协作工具

供 Codex 调用 DeepSeek 进行代码审查、报错分析与方案复核。仅返回建议，由 Codex 核实后修改与测试；工具不会应用补丁或运行模型返回的命令。需要 Node.js 18+，无需安装 npm 依赖。

## 密钥

双击 `setup-key.cmd`，在本地隐藏输入框中粘贴 API Key 并保存。密钥使用 Windows 当前用户的 DPAPI 加密，写入已被 Git 忽略的 `.local/key.dpapi`；解密需要对应 Windows 用户环境。不要复制密钥到聊天或提交到 Git。

也支持进程或 Windows 用户级 `DEEPSEEK_API_KEY`；优先级为进程环境变量、用户环境变量、本地加密文件。配置文件中不保存明文密钥。

Windows 隔离执行账户可能无法使用用户级 DPAPI。配置窗口会先验证加密能力；保存与调用须使用同一桌面用户。Codex 调用时若提示无法解密，应通过正常的执行审批使用桌面用户运行该命令，不能改存明文或尝试绕过隔离。

## 使用

以下命令均从仓库根目录执行：

```powershell
node tools/deepseek/deepseek.mjs status
node tools/deepseek/deepseek.mjs check
node tools/deepseek/deepseek.mjs smoke
node --test tools/deepseek/deepseek.test.mjs
```

`check` 通过官方 `/models` 验证凭据并列出模型；`smoke` 发送不含项目内容的短提示验证实际生成能力，会产生少量 API 用量。只有成功的真实请求才能证明接入有效。

审查时，先在项目内创建任务说明文本，然后明确指定附件：

```powershell
node tools/deepseek/deepseek.mjs ask --prompt-file tools/deepseek/review-task.example.txt --file tools/deepseek/deepseek.mjs --dry-run
node tools/deepseek/deepseek.mjs ask --prompt-file tools/deepseek/review-task.example.txt --file tools/deepseek/deepseek.mjs
```

默认模型为 `deepseek-flash`，可用 `--model` 指定 `check` 返回的其他模型；默认关闭思考模式，输出上限为 4096 token，可用 `--max-tokens` 调整。工具不自动重试；输出含模型、终止原因、用量和回答。达到输出上限时退出码为 3，回答可能不完整。

`--dry-run` 不读取密钥、不请求 API，只报告模型、输入大小及附件清单。正式请求仅发送任务文本、根目录 `AGENTS.md` 和明确指定的文件；需要子目录规则时也应显式附加对应规则文件。不会自动上传整个仓库或历史对话。资料会发送到 DeepSeek 官方 API，按其账户用量计费。

输入限制在项目内，拒绝常见凭据文件、私有目录、可识别密钥和二进制内容，总任务输入限制为 200 KB。凭据检测不是完整的秘密扫描，应只选择与任务有关且适合发送的文件。密钥不会显示在正常输出或 API 错误中。固定官方域名并禁用重定向，避免凭据随跳转发送。

此目录只提供开发协作工具，不进入任何 MOD 的 JAR，也不改变游戏内容或模块版本。

官方接口参考：[首次 API 调用](https://api-docs.deepseek.com/)、[模型列表](https://api-docs.deepseek.com/api/list-models/)。
