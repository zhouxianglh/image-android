import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;

public class IconInfo {
    public static void main(String[] args) throws Exception {
        String dir = "D:/Download/b-peach";
        String[] names = {"avatar-1024.png", "mark-white-1024.png", "mark-dark-1024.png", "apple-touch-icon-180.png"};
        for (String n : names) {
            File f = new File(dir, n);
            BufferedImage img = ImageIO.read(f);
            if (img == null) { System.out.println(n + " -> unreadable"); continue; }
            System.out.println(n + " size=" + img.getWidth() + "x" + img.getHeight()
                    + " type=" + img.getType() + " hasAlpha=" + img.getColorModel().hasAlpha());
            int[] pts = {0, 1, 10, 100};
            for (int p : pts) {
                int x = Math.min(p, img.getWidth() - 1);
                int y = Math.min(p, img.getHeight() - 1);
                int argb = img.getRGB(x, y);
                System.out.printf("   (%d,%d) a=%d r=%d g=%d b=%d%n", x, y,
                        (argb >> 24) & 0xFF, (argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF);
            }
            int cx = img.getWidth() / 2, cy = img.getHeight() / 2;
            int c = img.getRGB(cx, cy);
            System.out.printf("   center a=%d r=%d g=%d b=%d%n",
                    (c >> 24) & 0xFF, (c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF);
        }
    }
}
