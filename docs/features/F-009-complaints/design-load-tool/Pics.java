import com.hsp.common.testsupport.TestPhotos;
import java.awt.*; import java.awt.image.BufferedImage; import java.nio.file.*; import java.util.Random;
public class Pics {
  static BufferedImage detail(int w,int h,int noise){ BufferedImage i=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB); Graphics2D g=i.createGraphics();
    g.setPaint(new GradientPaint(0,0,new Color(60,110,190),w,h,new Color(230,190,120))); g.fillRect(0,0,w,h); Random r=new Random(7);
    for(int k=0;k<noise;k++){ g.setColor(new Color(r.nextInt(0x1000000))); int x=r.nextInt(w),y=r.nextInt(h),s=20+r.nextInt(w/25); if(k%2==0) g.fillOval(x,y,s,s); else g.drawLine(x,y,x+s*2,y+s);} g.dispose(); return i; }
  static void save(String n,byte[] b) throws Exception { Files.write(Path.of("pics",n),b); System.out.println(n+" "+b.length); }
  public static void main(String[] a) throws Exception {
    save("budget420.jpg", TestPhotos.jpeg(detail(7071,7071,6000),true));
    save("budget444.jpg", TestPhotos.fullDetail(detail(5000,5000,4000),true));
    save("phone1.jpg", TestPhotos.phoneJpeg(detail(4000,3000,9000),6));
    save("phone2.jpg", TestPhotos.jpeg(detail(4032,3024,9000),true));
    save("phone3.jpg", TestPhotos.jpeg(detail(3000,2250,6000),false));
    save("scans50.jpg", TestPhotos.tinyJpeg(0xC2,7071,7071,new int[]{0x22,0x11,0x11},50));
  } }
