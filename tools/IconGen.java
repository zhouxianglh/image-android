import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * Generates Android launcher icons from the b-peach brand assets.
 *  - legacy ic_launcher.png / ic_launcher_round.png  (dark circle + white gorilla)
 *  - adaptive ic_launcher_foreground.png (white gorilla inside the 66/108 safe zone)
 *  - adaptive ic_launcher_monochrome.png (same artwork, for themed icons)
 */
public class IconGen {

    private static final String SRC = "D:/Download/b-peach";
    private static final String OUT = "D:/zhouxianglh/Documents/workBuddy/2026-12-11-22-05-35/PeachGallery/app/src/main/res";

    // adaptive icon canvas is 108dp; artwork must live inside the central 66dp
    private static final double SAFE_RATIO = 0.60;

    public static void main(String[] args) throws Exception {
        BufferedImage avatar = ImageIO.read(new File(SRC, "avatar-1024.png"));
        BufferedImage markWhite = ImageIO.read(new File(SRC, "mark-white-1024.png"));

        // density buckets: [dirName, legacySizePx, adaptiveCanvasPx]
        String[][] buckets = {
                {"mipmap-mdpi", "48", "108"},
                {"mipmap-hdpi", "72", "162"},
                {"mipmap-xhdpi", "96", "216"},
                {"mipmap-xxhdpi", "144", "324"},
                {"mipmap-xxxhdpi", "192", "432"},
        };

        for (String[] b : buckets) {
            File dir = new File(OUT, b[0]);
            if (!dir.exists() && !dir.mkdirs()) {
                throw new IllegalStateException("cannot create " + dir);
            }
            int legacy = Integer.parseInt(b[1]);
            int adaptive = Integer.parseInt(b[2]);

            write(scaled(avatar, legacy, legacy), new File(dir, "ic_launcher.png"));
            write(scaled(avatar, legacy, legacy), new File(dir, "ic_launcher_round.png"));

            int art = (int) Math.round(adaptive * SAFE_RATIO);
            write(centeredOnTransparent(markWhite, adaptive, art), new File(dir, "ic_launcher_foreground.png"));
            write(centeredOnTransparent(markWhite, adaptive, art), new File(dir, "ic_launcher_monochrome.png"));
        }
        System.out.println("icons written to " + OUT);
    }

    private static BufferedImage scaled(BufferedImage src, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return out;
    }

    /** Draws src scaled to artSize, centered on a transparent canvasSize square. */
    private static BufferedImage centeredOnTransparent(BufferedImage src, int canvasSize, int artSize) {
        BufferedImage out = new BufferedImage(canvasSize, canvasSize, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int offset = (canvasSize - artSize) / 2;
        g.drawImage(src, offset, offset, artSize, artSize, null);
        g.dispose();
        return out;
    }

    private static void write(BufferedImage img, File target) throws Exception {
        if (!ImageIO.write(img, "png", target)) {
            throw new IllegalStateException("no PNG writer for " + target);
        }
    }
}
