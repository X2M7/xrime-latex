# xrime-latex 桌面版

在 Rime 中文模式下，先结束当前拼音输入，再输入 `/latex` 并按空格。也可以按 Ctrl + Alt + L（macOS 用 Control + Option + L）。默认需要先运行编辑器，Linux 上的 Fcitx 5 用户可选装[按需启动](#linux-按需启动)，关闭窗口后也能用这两个入口重新打开。

编辑器根据所在屏幕的可用区域调整大小。拖动窗口边缘可以手动缩放，拖动中间的分隔条可以调整输入和预览区域的比例。同一屏幕上会保留本次手动调整，切换屏幕或更改分辨率后自动适配。KDE Wayland 下还会读取 KWin 的 XWayland 缩放设置。预览图随窗口宽度缩放，复制图片仍使用原图。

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

## Linux 按需启动

这项可选配置适用于 Fcitx 5、GNU coreutils 和使用 systemd 用户服务的图形会话。它只在收到请求时启动 Java。关闭窗口会退出编辑器并丢弃草稿，下一次打开可能需要几秒钟。

先完成上面的安装与 Rime 部署，保存草稿并退出编辑器。确认 `systemctl --user is-active graphical-session.target` 显示 `active`，且 `/usr/bin/java -version` 为 17 或更高。以下命令在桌面版 ZIP 解压目录运行，使用 Fcitx 5 默认用户目录。如已有同名文件，请先备份。自定义路径时，同时调整两个模板中的 Java 路径、Rime 路径和下方的 `rime` 变量。

```sh
rime="$HOME/.local/share/fcitx5/rime"
units="$HOME/.config/systemd/user"
mkdir -p "$units"
cp linux/xrime-latex.path linux/xrime-latex.service "$units/"
touch "$rime/.xrime-latex-ready"
systemctl --user daemon-reload
systemctl --user enable --now xrime-latex.path
```

只需启用 `.path`。现在可用 `/latex` 加空格启动编辑器。最小化后再次输入会唤起原窗口。启用后请使用 Rime 或应用菜单打开，避免直接运行 JAR 产生额外实例。

如需应用菜单入口，在同一终端继续执行以下命令。菜单和 Rime 使用相同的空文件标记。

```sh
apps="$HOME/.local/share/applications"
mkdir -p "$apps"
{
  cat linux/xrime-latex.desktop.in
  printf 'Path=%s\n' "$rime"
} > "$apps/xrime-latex.desktop"
```

若窗口没有出现，可用 `systemctl --user status xrime-latex.path xrime-latex.service` 检查状态，用 `journalctl --user -u xrime-latex.service -n 20` 查看启动日志。编辑器关闭后 `.service` 显示 `inactive` 属正常情况，`.path` 应保持 `active`。如果标记丢失，请在编辑器已退出时重新执行上面的 `touch` 命令。

要恢复手动启动，先保存草稿并退出编辑器，执行 `systemctl --user disable --now xrime-latex.path`，再移除上述两个用户单元文件、可选的菜单入口和 Rime 目录中的 `.xrime-latex-ready`、`.xrime-latex-open`，最后执行 `systemctl --user daemon-reload`。如需彻底卸载，再按下文移除插件。

## 隐私与限制

- 编辑和复制源码均在本地进行。每次点击「联网预览」会通过 HTTPS GET 把整篇草稿发给 tex.xumin.net，图片过大时自动降低排版倍率重试一次。网址中的压缩编码可还原，服务端和 CDN 可能留存记录。请勿输入敏感内容。修改草稿不会撤回已发请求。
- 每篇最多 4096 个 UTF-16 单元，压缩后最多 6000 字节。使用与 Android 版相同的正文排版和 JPEG 校验。
- Lua 仅重命名用户目录下的空标记文件，编辑器检测到后尝试置前。启用按需启动后，systemd 也会监听这项请求。无需启动 shell，无需读取剪贴板或记录按键。请勿同步 `.xrime-latex-*` 临时文件。异常退出后可重启编辑器恢复入口。
- 如果快捷键无响应，检查窗口是否已启动或已配置按需启动、两个文件是否装在同一用户目录树下、方案是否部署成功、Lua 环境是否允许 os.rename。部分 Windows 环境的 Lua 文件操作可能不支持非 ASCII 路径。系统也可能限制窗口抢占焦点，请从任务栏切换。
- 卸载时退出编辑器，撤销两条配置并重新部署，再移除 JAR、对应 Lua 文件和遗留的 `.xrime-latex-*` 标记。

## 从仓库构建

在仓库根目录用 Python 3.9+ 和 JDK 17+ 运行 `python3 desktop/build.py`，Windows 可用 `py desktop/build.py`。脚本从 Android 项目复用三个纯 Java 类，运行无界面测试，若 PATH 中有 lua 还会运行入口测试。产物在 `desktop/build/`。无需 Android SDK。
