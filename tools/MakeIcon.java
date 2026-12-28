import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import javax.imageio.ImageIO;
public class MakeIcon {
    public static void main(String[] args) throws Exception {
        BufferedImage src = ImageIO.read(Path.of(args[0]).toFile());
        BufferedImage dst = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = dst.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(src, 0, 0, 256, 256, null);
        g.dispose();
        ImageIO.write(dst, "png", Path.of(args[1]).toFile());
    }
}
