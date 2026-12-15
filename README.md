# xrime-latex

[xrime](https://github.com/X2M7/xrime) 的可选 Android 公式输入插件。计划让用户在键盘中输入 LaTeX，预览公式并将公式图片插入支持图片的应用。

**当前处于设计阶段。** 本仓库仅包含项目说明，尚无可安装的插件或 APK。你可以先在 [tex.xumin.net](https://tex.xumin.net/) 试用网页渲染。

## 计划中的输入流程

1. 在 xrime 中打开公式编辑器，输入或粘贴一段 LaTeX。
2. 点按「渲染」，由独立插件将这段公式交给 [tex.xumin.net 的渲染服务](https://github.com/X2M7/i.upmath.me) 生成 PNG 预览。
3. 确认预览后插入图片。若目标应用只接受文字，可以保留 LaTeX 源码或通过系统分享图片。

## 隐私与资源占用

- 联网能力放在可选插件中。日常输入和本地选词无需启动插件。
- 仅在用户主动确认后发送编辑器中的公式，不自动读取剪贴板、输入框上下文或用户词库。密码与隐私模式下停用在线渲染。
- 接入前计划提供独立的渲染接口，避免将公式写入网址、访问日志和共享缓存。
- 预览使用缩略图，原图通过临时授权的内容 URI 交付。图片大小、授权期限和临时文件清理将在实现时验证。

关于主键盘的反馈请前往 [xrime Issues](https://github.com/X2M7/xrime/issues)。公式输入的建议欢迎提交到[本仓库的 Issues](https://github.com/X2M7/xrime-latex/issues)。
