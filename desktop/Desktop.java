package com.x2m7.xrime.latex;

import java.awt.*;
import java.awt.datatransfer.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.URL;
import java.nio.file.Path;
import java.util.Base64;
import java.util.concurrent.*;
import javax.imageio.ImageIO;
import javax.net.ssl.HttpsURLConnection;
import javax.swing.*;
import javax.swing.event.*;

public final class Desktop {
    private final JFrame frame = new JFrame("xrime-latex");
    private final JTextArea source = new JTextArea(8, 48);
    private final JLabel preview = new JLabel("", SwingConstants.CENTER);
    private final JLabel status = new JLabel("本地编辑 • 公式请用 $…$ 或 \\[…\\] 包围");
    private final JButton copy = new JButton("复制图片");
    private final JButton render = new JButton("联网预览");
    private BufferedImage image;
    private SwingWorker<BufferedImage, Void> pending;

    static String address(String text, boolean reduced) throws IOException {
        byte[] data = RenderRequest.compressedArticle(text, RenderFormat.JPEG, reduced);
        return RenderFormat.JPEG.endpoint + Base64.getUrlEncoder().withoutPadding().encodeToString(data);
    }

    static BufferedImage fetch(String address) throws IOException {
        HttpsURLConnection conn = (HttpsURLConnection) new URL(address).openConnection();
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(10000);
        conn.setInstanceFollowRedirects(false);
        conn.setUseCaches(false);
        conn.setRequestProperty("Accept", RenderFormat.JPEG.mime);
        try {
            byte[] data = RenderResponse.read(conn, RenderFormat.JPEG, () -> {
                if (Thread.currentThread().isInterrupted()) throw new CancellationException();
            });
            BufferedImage result = ImageIO.read(new ByteArrayInputStream(data));
            if (result == null) throw new IOException("Invalid JPEG");
            return result;
        } finally {
            conn.disconnect();
        }
    }

    private void invalidatePreview() {
        if (pending != null) pending.cancel(true);
        pending = null;
        image = null;
        preview.setIcon(null);
        copy.setEnabled(false);
        render.setEnabled(true);
        status.setText("本地编辑 • 公式请用 $…$ 或 \\[…\\] 包围");
    }

    private void request() {
        invalidatePreview();
        String text = source.getText();
        final String url;
        try {
            url = address(text, false);
        } catch (IOException | IllegalArgumentException ex) {
            status.setText("请检查正文是否为空、过长（最多 4096 个 UTF-16 单元）或含控制字符");
            return;
        }
        render.setEnabled(false);
        status.setText("正在联网排版…");
        pending = new SwingWorker<>() {
            protected BufferedImage doInBackground() throws IOException {
                try {
                    return fetch(url);
                } catch (RenderResponse.ImageTooLarge ex) {
                    if (isCancelled()) throw new CancellationException();
                    return fetch(address(text, true));
                }
            }
            protected void done() {
                if (pending != this) return;
                pending = null;
                render.setEnabled(true);
                try {
                    image = get();
                    int width = Math.max(320, frame.getWidth() - 70);
                    Image view = image.getWidth() > width ?
                            image.getScaledInstance(width, -1, Image.SCALE_SMOOTH) : image;
                    preview.setIcon(new ImageIcon(view));
                    copy.setEnabled(true);
                    status.setText("已排版 • 复制图片可获取原始分辨率");
                } catch (ExecutionException | InterruptedException ex) {
                    status.setText("排版失败，请检查网络、公式和篇幅");
                }
            }
        };
        pending.execute();
    }

    private record Picture(BufferedImage value) implements Transferable {
        public DataFlavor[] getTransferDataFlavors() { return new DataFlavor[]{DataFlavor.imageFlavor}; }
        public boolean isDataFlavorSupported(DataFlavor f) { return DataFlavor.imageFlavor.equals(f); }
        public Object getTransferData(DataFlavor f) throws UnsupportedFlavorException {
            if (!isDataFlavorSupported(f)) throw new UnsupportedFlavorException(f);
            return value;
        }
    }

    private void put(Transferable value) {
        try {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(value, null);
            status.setText("已复制 • 切回目标应用粘贴");
        } catch (IllegalStateException ex) {
            status.setText("剪贴板忙，请重试");
        }
    }

    private void show() {
        frame.setExtendedState(JFrame.NORMAL);
        frame.setVisible(true);
        frame.toFront();
        source.requestFocusInWindow();
    }

    private void start(Path dir) {
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        source.setLineWrap(true);
        source.setFont(new Font(Font.DIALOG, Font.PLAIN, 18));
        source.setMargin(new Insets(10, 10, 10, 10));
        source.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { invalidatePreview(); }
            public void removeUpdate(DocumentEvent e) { invalidatePreview(); }
            public void changedUpdate(DocumentEvent e) { invalidatePreview(); }
        });
        JButton raw = new JButton("复制源码");
        raw.addActionListener(e -> put(new StringSelection(source.getText())));
        copy.setEnabled(false);
        copy.addActionListener(e -> put(new Picture(image)));
        render.addActionListener(e -> request());
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT));
        actions.add(render);
        actions.add(copy);
        actions.add(raw);
        JPanel bottom = new JPanel(new BorderLayout());
        bottom.add(actions, BorderLayout.NORTH);
        bottom.add(new JLabel("联网预览将整篇草稿发送至 tex.xumin.net，网址可能被记录。请勿输入敏感内容。"));
        bottom.add(status, BorderLayout.SOUTH);
        bottom.setBorder(BorderFactory.createEmptyBorder(4, 10, 10, 10));
        frame.add(bottom, BorderLayout.SOUTH);
        frame.add(new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JScrollPane(source), new JScrollPane(preview)));
        frame.setSize(720, 580);
        frame.setLocationRelativeTo(null);
        show();
        try {
            Launcher launcher = new Launcher(dir);
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try { launcher.close(); } catch (IOException ignored) {}
            }));
            Timer timer = new Timer(300, e -> {
                try {
                    if (launcher.poll()) show();
                } catch (IOException ex) {
                    ((Timer)e.getSource()).stop();
                    frame.setTitle("xrime-latex • Rime 入口不可用");
                }
            });
            timer.start();
        } catch (IOException ex) {
            frame.setTitle("xrime-latex • 独立模式（已有实例或目录不可写）");
        }
    }

    public static void main(String[] args) throws Exception {
        ImageIO.setUseCache(false);
        Path dir = Path.of(Desktop.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getParent();
        SwingUtilities.invokeLater(() -> new Desktop().start(dir));
    }
}
