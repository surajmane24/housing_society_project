import com.hsp.common.testsupport.TestPhotos;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

/** Makes the pictures of the load test in the folder "pics", with the same code as the backend tests. Nothing personal: coloured shapes. */
public class Pics {

    public static void main(String[] args) throws IOException {
        save("budget420.jpg", TestPhotos.jpeg(detail(7071, 7071, 6000), true));
        save("budget444.jpg", TestPhotos.fullDetail(detail(5000, 5000, 4000), true));
        save("phone1.jpg", TestPhotos.phoneJpeg(detail(4000, 3000, 9000), 6));
        save("phone2.jpg", TestPhotos.jpeg(detail(4032, 3024, 9000), true));
        save("phone3.jpg", TestPhotos.jpeg(detail(3000, 2250, 6000), false));
        save("scans50.jpg", TestPhotos.tinyJpeg(0xC2, 7071, 7071, new int[] {0x22, 0x11, 0x11}, 50));
    }

    private static BufferedImage detail(int width, int height, int shapes) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setPaint(new GradientPaint(0, 0, new Color(60, 110, 190), width, height, new Color(230, 190, 120)));
        g.fillRect(0, 0, width, height);
        Random random = new Random(7);
        for (int k = 0; k < shapes; k++) {
            g.setColor(new Color(random.nextInt(0x1000000)));
            int x = random.nextInt(width);
            int y = random.nextInt(height);
            int size = 20 + random.nextInt(width / 25);
            if (k % 2 == 0) {
                g.fillOval(x, y, size, size);
            } else {
                g.drawLine(x, y, x + size * 2, y + size);
            }
        }
        g.dispose();
        return image;
    }

    private static void save(String name, byte[] bytes) throws IOException {
        Files.write(Path.of("pics", name), bytes);
        System.out.println(name + " " + bytes.length);
    }
}
