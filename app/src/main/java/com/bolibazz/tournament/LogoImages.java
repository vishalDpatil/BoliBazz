package com.bolibazz.tournament;

import com.bolibazz.shared.ApiException;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import com.twelvemonkeys.imageio.metadata.Entry;
import com.twelvemonkeys.imageio.metadata.jpeg.JPEG;
import com.twelvemonkeys.imageio.metadata.jpeg.JPEGSegment;
import com.twelvemonkeys.imageio.metadata.jpeg.JPEGSegmentUtil;
import com.twelvemonkeys.imageio.metadata.tiff.TIFF;
import com.twelvemonkeys.imageio.metadata.tiff.TIFFReader;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/**
 * Turns an uploaded logo into a clean 256 x 256 image (LLD 4.5): type checked from the bytes, not the file name;
 * centre-cropped; re-encoded, which drops all metadata (camera, location).
 * shortcut: output is PNG, not WebP (Java has no built-in WebP encoder); ~20-60 KB per logo, fine for 32 teams.
 */
public final class LogoImages {

    public static final int MAX_BYTES = 5 * 1024 * 1024;
    public static final int SIZE = 256;
    /** Refuse images whose pixel size could exhaust memory when decoded (a 5 MB PNG can be 30,000 px wide). */
    static final int MAX_SIDE = 8000;

    private LogoImages() {
    }

    public static ImageRepository.Image process(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw invalid("LOGO_EMPTY", "Choose an image file.");
        }
        if (bytes.length > MAX_BYTES) {
            throw invalid("LOGO_TOO_BIG", "The image is bigger than 5 MB. Choose a smaller one.");
        }
        if (!isJpeg(bytes) && !isPng(bytes) && !isWebp(bytes)) {
            throw invalid("LOGO_WRONG_TYPE", "Use a JPEG, PNG or WebP image.");
        }
        BufferedImage source = rotate(decode(bytes), exifOrientation(bytes));
        BufferedImage out = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        int side = Math.min(source.getWidth(), source.getHeight());
        int x = (source.getWidth() - side) / 2;
        int y = (source.getHeight() - side) / 2;
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(source, 0, 0, SIZE, SIZE, x, y, x + side, y + side, null);
        g.dispose();
        try {
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            ImageIO.write(out, "png", png);
            byte[] content = png.toByteArray();
            return new ImageRepository.Image(null, "image/png", SIZE, SIZE, sha256(content), content);
        } catch (IOException e) {
            throw new IllegalStateException("PNG encoding failed", e);
        }
    }

    private static BufferedImage decode(byte[] bytes) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                throw invalid("LOGO_UNREADABLE", "That image couldn't be read. Try saving it again as JPEG or PNG.");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                int w = reader.getWidth(0);
                int h = reader.getHeight(0);
                if (w < 1 || h < 1 || w > MAX_SIDE || h > MAX_SIDE) {
                    throw invalid("LOGO_DIMENSIONS", "The image must be at most " + MAX_SIDE + " × " + MAX_SIDE + " pixels.");
                }
                ImageReadParam param = reader.getDefaultReadParam();
                int step = Math.max(1, Math.min(w, h) / (SIZE * 2)); // decode big photos at reduced size
                param.setSourceSubsampling(step, step, 0, 0);
                return reader.read(0, param);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof ApiException api) {
                throw api;
            }
            throw invalid("LOGO_UNREADABLE", "That image couldn't be read. Try saving it again as JPEG or PNG.");
        }
    }

    /**
     * Phone cameras store the picture sideways and record "rotate me" in EXIF; re-encoding drops EXIF,
     * so apply the rotation first. shortcut: mirrored orientations (2, 4, 5, 7) are left as they are; phones don't write them.
     */
    static int exifOrientation(byte[] bytes) {
        if (!isJpeg(bytes)) {
            return 1;
        }
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            List<JPEGSegment> exif = JPEGSegmentUtil.readSegments(in, JPEG.APP1, "Exif");
            if (exif.isEmpty()) {
                return 1;
            }
            InputStream data = exif.get(0).data();
            data.read(); // skip the 0 pad byte after "Exif"
            try (ImageInputStream exifStream = ImageIO.createImageInputStream(data)) {
                Entry e = new TIFFReader().read(exifStream).getEntryById(TIFF.TAG_ORIENTATION);
                return e == null ? 1 : ((Number) e.getValue()).intValue();
            }
        } catch (IOException | RuntimeException e) {
            return 1; // unreadable EXIF: keep the picture as stored
        }
    }

    static BufferedImage rotate(BufferedImage src, int orientation) {
        int quarterTurns = switch (orientation) {
            case 6 -> 1;
            case 3 -> 2;
            case 8 -> 3;
            default -> 0;
        };
        if (quarterTurns == 0) {
            return src;
        }
        int w = src.getWidth();
        int h = src.getHeight();
        boolean swap = quarterTurns % 2 == 1;
        BufferedImage out = new BufferedImage(swap ? h : w, swap ? w : h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.translate(out.getWidth() / 2.0, out.getHeight() / 2.0);
        g.rotate(Math.PI / 2 * quarterTurns);
        g.translate(-w / 2.0, -h / 2.0);
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return out;
    }

    private static boolean isJpeg(byte[] b) {
        return b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
    }

    private static boolean isPng(byte[] b) {
        return b.length > 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
    }

    private static boolean isWebp(byte[] b) {
        return b.length > 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
    }

    static String sha256(byte[] b) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ApiException invalid(String code, String message) {
        return ApiException.unprocessable(code, message);
    }
}
