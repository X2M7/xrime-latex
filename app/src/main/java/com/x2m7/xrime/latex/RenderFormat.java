package com.x2m7.xrime.latex;

enum RenderFormat {
    PNG("image/png", "pngb", 2, 4_000_000),
    JPEG("image/jpeg", "jpgb", 4, 8_000_000);

    final String mime;
    final String endpoint;
    final int maxBytes;
    final int maxPixels;

    RenderFormat(String mime, String path, int mebibytes, int maxPixels) {
        this.mime = mime;
        this.endpoint = "https://tex.xumin.net/" + path + "/";
        this.maxBytes = mebibytes * 1024 * 1024;
        this.maxPixels = maxPixels;
    }

    static RenderFormat forMime(String mime) {
        for (RenderFormat format : values()) {
            if (format.mime.equals(mime)) return format;
        }
        return null;
    }
}
