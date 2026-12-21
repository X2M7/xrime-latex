package com.x2m7.xrime.latex;

import java.awt.*;
import java.awt.datatransfer.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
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
    private final JTextArea source = new JTextArea();
    private final Preview preview = new Preview();
    private final JScrollPane result = new JScrollPane(preview,
            ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    private AdaptiveWindow layout;
    private final JTextArea status = note("本地编辑 • 公式请用 $…$ 或 \\[…\\] 包围");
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
        // On the EDT, cancel can synchronously call done().
        var previous = pending;
        pending = null;
        if (previous != null) previous.cancel(true);
        image = null;
        preview.refresh();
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
                    preview.refresh();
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

    private static JTextArea note(String text) {
        JTextArea area = new JTextArea(text);
        area.setLineWrap(true);
        area.setOpaque(false);
        area.setFocusable(false);
        area.setEditable(false);
        area.setBorder(BorderFactory.createEmptyBorder(2, 3, 2, 3));
        area.setForeground(UIManager.getColor("Label.foreground"));
        return area;
    }

    static Dimension previewSize(BufferedImage image, int availableWidth) {
        int width = Math.min(image.getWidth(), Math.max(1, availableWidth));
        int height = Math.max(1, (int)Math.round((double)image.getHeight() * width / image.getWidth()));
        return new Dimension(width, height);
    }

    // Render directly from the original image so resizing never changes the clipboard data.
    private final class Preview extends JPanel {
        private static final int MARGIN = 12;

        Preview() {
            setBackground(Color.WHITE);
            addComponentListener(new ComponentAdapter() {
                public void componentResized(ComponentEvent e) { refresh(); }
            });
        }

        private Dimension scaledSize() {
            // Reserve the same space with or without the scrollbar. Otherwise a
            // nearly fitting image can make the scrollbar oscillate on resize.
            JScrollBar bar = result.getVerticalScrollBar();
            int reserved = bar.isVisible() ? 0 : bar.getPreferredSize().width;
            return previewSize(image, getWidth() - 2 * MARGIN - reserved);
        }

        void refresh() {
            int height = image == null ? 1 : scaledSize().height + 2 * MARGIN;
            if (getPreferredSize().height != height) setPreferredSize(new Dimension(1, height));
            revalidate();
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (image == null) return;
            Dimension size = scaledSize();
            Graphics2D view = (Graphics2D)g.create();
            try {
                view.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                view.drawImage(image, (getWidth() - size.width) / 2, Math.max(0, (getHeight() - size.height) / 2),
                        size.width, size.height, null);
            } finally {
                view.dispose();
            }
        }
    }

    private void show() {
        frame.setExtendedState(frame.getExtendedState() & ~JFrame.ICONIFIED);
        layout.fit(true);
        frame.setVisible(true);
        frame.toFront();
        source.requestFocusInWindow();
    }

    private void start(Path dir) {
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        source.setLineWrap(true);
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
        bottom.add(note("联网预览将整篇草稿发送至 tex.xumin.net，网址可能被记录。请勿输入敏感内容。"));
        bottom.add(status, BorderLayout.SOUTH);
        frame.add(bottom, BorderLayout.SOUTH);
        JScrollPane editor = new JScrollPane(source);
        result.getVerticalScrollBar().setUnitIncrement(24);
        editor.setMinimumSize(new Dimension(1, 54));
        result.setMinimumSize(new Dimension(1, 50));
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, editor, result);
        split.setResizeWeight(.48);
        split.setContinuousLayout(true);
        frame.add(split);
        layout = new AdaptiveWindow(frame, source, split, bottom);
        show();
        split.setDividerLocation(.48);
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
        AdaptiveWindow.init();
        ImageIO.setUseCache(false);
        Path dir = Path.of(Desktop.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getParent();
        SwingUtilities.invokeLater(() -> new Desktop().start(dir));
    }
}
