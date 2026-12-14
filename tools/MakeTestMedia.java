import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

/** Generates sample pictures for on-device testing, including a near-duplicate pair. */
public class MakeTestMedia {

    public static void main(String[] args) throws IOException {
        File out = new File(args.length > 0 ? args[0] : "D:/temp/peach_test");
        File folderA = new File(out, "Pictures/测试相册A");
        File folderB = new File(out, "Pictures/测试相册B");
        folderA.mkdirs();
        folderB.mkdirs();

        // two identical pictures at different resolutions -> duplicate group
        write(solid(1200, 900, new Color(0x2F, 0x81, 0xF7), "A1"), new File(folderA, "dup_big.jpg"));
        write(scaledCopy(solid(1200, 900, new Color(0x2F, 0x81, 0xF7), "A1"), 600, 450),
                new File(folderA, "dup_small.jpg"));

        // distinct pictures
        write(solid(800, 1200, new Color(0x3F, 0xB9, 0x50), "B1"), new File(folderA, "portrait.jpg"));
        write(solid(1600, 900, new Color(0xD2, 0x99, 0x22), "C1"), new File(folderA, "landscape.jpg"));
        write(solid(900, 900, new Color(0xA3, 0x71, 0xF7), "D1"), new File(folderB, "square.jpg"));
        write(solid(1080, 1920, new Color(0xDB, 0x6D, 0x28), "E1"), new File(folderB, "tall.jpg"));

        System.out.println("test media written to " + out.getAbsolutePath());
    }

    private static BufferedImage solid(int w, int h, Color color, String label) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(color);
        g.fillRect(0, 0, w, h);
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, Math.max(24, w / 10)));
        g.drawString(label, w / 6, h / 2);
        g.setColor(Color.BLACK);
        g.fillOval(w / 3, h / 3, w / 4, w / 4);
        g.dispose();
        return img;
    }

    private static BufferedImage scaledCopy(BufferedImage src, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return out;
    }

    private static void write(BufferedImage img, File target) throws IOException {
        if (!ImageIO.write(img, "jpg", target)) {
            throw new IOException("no JPEG writer");
        }
    }
}
