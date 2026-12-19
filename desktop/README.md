# xrime-latex 桌面版

在 Rime 中按 Ctrl + Alt + L 打开已运行的编辑器，输入中文和 LaTeX，点「联网预览」，再复制图片或源码。macOS 用 Control + Option + L。首次使用建议先试独立编辑器，再接入输入法。

## 安装

使用带图形界面的 Java 17 或更高版本（如 Temurin JDK），以及支持 librime-lua 和星号模块加载的 Rime 前端。Linux 请安装带桌面组件的 Java 和中文字体，确认发行版的 librime 已启用 Lua。仅用独立编辑器无需 Lua。

1. 从输入法菜单打开实际的用户资料夹。以下是常见位置，使用自定义路径时以实际目录为准。

   | 前端 | 用户目录 |
   | --- | --- |
   | Windows 小狼毫 | `%APPDATA%\Rime` |
   | macOS 鼠须管 | `~/Library/Rime` |
   | Linux Fcitx 5 | `~/.local/share/fcitx5/rime` |
   | Linux IBus | `~/.config/ibus/rime` |

2. 解压 `xrime-latex-desktop.zip`。把 `xrime-latex.jar` 放到用户目录根部，把 `xrime_latex.lua` 放到其 `lua` 子目录。保留其他文件。请勿放到 build 子目录。
3. 在 JAR 所在目录打开终端，执行 `java -jar xrime-latex.jar`。可先试输入 `动能 $E_k=\frac{1}{2}mv^2$`，点击「联网预览」。窗口可最小化，关闭窗口会退出并丢弃草稿。
4. 查找当前方案 ID，例如 `luna_pinyin`。备份对应的 `luna_pinyin.custom.yaml`，将下面两项合并到已有的 `patch:` 下。没有该文件时，复制 `schema.example.yaml` 并改为对应文件名。若已有相同的处理器插入位置，请在原处理器列表前加入该 Lua 处理器，避免重复键。

   ```yaml
   patch:
     "engine/processors/@before 0": "lua_processor@*xrime_latex"
     "recognizer/patterns/xrime_latex": "^/(l(a(t(e(x)?)?)?)?)?$"
   ```

5. 重新部署 Rime，切换到该方案。在没有未选文字时按快捷键，或在中文模式输入 `/latex` 再按空格。斜杠入口需要方案包含 recognizer，可能改变单独输入斜杠的行为。若与原有符号或命令冲突，删去第二条规则并重新部署，仅用快捷键。部分系统占用 Ctrl + Alt + L，可用斜杠入口。
6. 在编辑器中用系统输入法输入中文，写公式时手动切换英文。行内用 `$…$`，行间用 `\[…\]`，空行分段。修改后需再次预览。复制后切回目标应用按 Ctrl + V 或 Command + V。接收应用需支持粘贴图片，Linux 请保持编辑器运行至粘贴完成。

## 隐私与限制

- 编辑和复制源码均在本地进行。每次点击「联网预览」会通过 HTTPS GET 把整篇草稿发给 tex.xumin.net，图片过大时自动降低排版倍率重试一次。网址中的压缩编码可还原，服务端和 CDN 可能留存记录。请勿输入敏感内容。修改草稿不会撤回已发请求。
- 每篇最多 4096 个 UTF-16 单元，压缩后最多 6000 字节。使用与 Android 版相同的正文排版和 JPEG 校验。预览缩放不影响复制分辨率。
- Lua 仅重命名用户目录下的空标记文件，编辑器检测到后尝试置前。无需启动 shell，无需读取剪贴板或记录按键。请勿同步 `.xrime-latex-*` 临时文件。异常退出后可重启编辑器恢复入口。
- 如果快捷键无响应，检查窗口是否已启动、两个文件是否装在同一用户目录树下、方案是否部署成功、Lua 环境是否允许 os.rename。部分 Windows 环境的 Lua 文件操作可能不支持非 ASCII 路径。系统也可能限制窗口抢占焦点，请从任务栏切换。
- 卸载时退出编辑器，撤销两条配置并重新部署，再移除 JAR、对应 Lua 文件和遗留的 `.xrime-latex-*` 标记。

## 从仓库构建

在仓库根目录用 Python 3.9+ 和 JDK 17+ 运行 `python3 desktop/build.py`，Windows 可用 `py desktop/build.py`。脚本从 Android 项目复用三个纯 Java 类，运行无界面测试，若 PATH 中有 lua 还会运行入口测试。产物在 `desktop/build/`。无需 Android SDK。
