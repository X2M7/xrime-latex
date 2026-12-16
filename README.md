# xrime-latex

[xrime](https://github.com/X2M7/xrime) 的可选 Android 公式插件。输入 `/latex` 即可在候选栏预览 LaTeX，点按预览图可向支持图片的应用插入 PNG。

## 开始使用

1. 先安装 [xrime 1.0.8](https://github.com/X2M7/xrime/releases/tag/v1.0.8) 或支持该插件的更新版本，再安装同一签名的 [xrime-latex 1.0.0 通用 APK](https://github.com/X2M7/xrime-latex/releases/download/v1.0.0/xrime-latex-1.0.0.apk)。插件没有单独的桌面图标，可在 xrime 的初始向导或设置中启用。「LaTeX 公式插件」提供[插件下载入口](https://github.com/X2M7/xrime-latex/releases)。如果还没有发行包，可按下方步骤自行构建两个调试包。
2. 在普通文本框的开头或空格后输入 `/latex`，也可输入 `/` 后点候选栏的快捷入口。选择「公式联网」或「正文排版」。
3. 点候选栏中的预览图即可插入图片。接收应用决定是直接发送还是先在消息框预览。如果应用不接受图片，可选择「分享」打开系统分享面板，或点「源码」插入文字。

## 公式与正文

- 选择**「公式联网」**后，直接输入 `E=mc^2` 或 `\frac{a}{b}`，无需加定界符。每次停顿约 0.4 秒，插件就会联网更新预览。
- 选择**「正文排版」**后，输入文字或点「粘贴」插入纯文本。用「换行」编辑段落。点「联网预览」才会发送当前正文，修改后需再次点按。长图可以上下滚动查看。

粘贴下面的中文正文即可试用分段、行内公式和行间公式。

```tex
质量为 $m$、速度为 $v$ 的物体具有动能。

在经典力学中，动能可以写成
\[
  E_k = \frac{1}{2}mv^2 .
\]
```

单次换行按 LaTeX 规则处理，分段请留一个空行。正文按 18 cm 宽的 `minipage` 排版，输出一张按可见内容裁边的白底 PNG。仅输入正文片段，无需导言区或 `document` 环境。插件不生成多页 PDF。

公式上限为 512 个 UTF-16 代码单元，正文上限为 4096 个。单张图片最多 2 MiB、400 万像素。如果压缩后的网址过长或图片超限，请分段预览。

公式模式沿用 xrime 的全拼 26 键。点 `$$` 或长按它可分别插入 `$$`、`{}` 并将光标放在中间。点 `_` 输入下标，长按输入 `^`。点 `\` 输入反斜杠，长按输入小数点。点 `→` 可跳过右括号，左右滑动空格可移动光标。

图片只读链接在约 5 分钟后或输入法进程结束时失效。接收方可保留已取得的副本。

## 联网与隐私

**请勿输入机密或私人内容。** 公式和编辑中的片段会实时发送到 [tex.xumin.net](https://tex.xumin.net/) 编译。正文仅在你点「联网预览」时发送。中止预览无法撤回服务端已收到的请求。

- 点「粘贴」时，xrime 仅读取剪贴板首项的纯文本，跳过标记为敏感的内容。独立插件不会主动读取剪贴板，也不读取聊天记录或用户词库。密码框和隐私模式下无法启用插件。
- [渲染服务](https://github.com/X2M7/i.upmath.me) 目前通过 HTTPS GET 接收输入内容。网址中的内容经过可逆压缩编码，服务端及 CDN 可能在访问日志和共享缓存中保留内容。插件禁用本地 HTTP 缓存及自动重定向，不在本地保存输入历史。
- 插件向 xrime 返回内存管道中的 PNG。插件不提供公开图片链接，也没有存储权限。

## 本地构建与验证

需要 JDK 17、Android SDK Platform 37.0 和 Build Tools 36.0.0。应用支持 Android 5.0 及以上版本。

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

请与同一调试密钥构建的 xrime 一起测试。正式版与调试版的签名通常不同，建议在单独的模拟器中调试，以免影响日常输入法及本地词库。

## 主程序接口

主程序声明 `com.x2m7.xrime.latex.permission.RENDER` 权限。插件检查调用者是否为同签名的 `com.x2m7.xrime`。xrime 在后台线程通过 `openTypedAssetFileDescriptor` 请求 `content://com.x2m7.xrime.latex.renderer/v1/render`，指定 MIME 类型 `image/png`、包含输入字符串 `formula` 的 `Bundle` 和 `CancellationSignal`。正文排版需要在 `Bundle` 中设置布尔值 `article=true`，默认按公式处理。在新输入到达或编辑器关闭时可取消请求。渲染失败时不会返回错误页或旧图片。

反馈请前往 [xrime-latex Issues](https://github.com/X2M7/xrime-latex/issues)。
