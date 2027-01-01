import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

// Original 16px workshop sprite atlas; no external artwork or textures.
class WorkshopArt {
    static final int[] palette={0x13232c,0x3a655f,0x75dcb7,0xc8f6d9,0xf1cc85,0x748eaa,0xe4817a};
    static Graphics2D g;
    static int ox;
    static void r(int c,int x,int y,int w,int h){g.setColor(new Color(palette[c]));g.fillRect(ox+x,y,w,h);}
    static void line(int c,int x,int y,int x2,int y2){g.setColor(new Color(palette[c]));g.drawLine(ox+x,y,ox+x2,y2);}
    static void outline(int c,int x,int y,int w,int h){r(c,x,y,w,1);r(c,x,y+h-1,w,1);r(c,x,y,1,h);r(c,x+w-1,y,1,h);}
    static void star(int c){r(c,7,2,2,12);r(c,4,5,8,6);r(c,2,6,12,3);r(c,5,10,2,3);r(c,9,10,2,3);}
    public static void main(String[] a)throws Exception{
        BufferedImage sheet=new BufferedImage(16*14,16,BufferedImage.TYPE_INT_ARGB);
        g=sheet.createGraphics();
        for(int i=0;i<14;i++){
            ox=i*16;
            switch(i){
                case 0 -> {r(1,2,6,12,8);r(2,4,4,8,10);line(3,1,6,7,1);line(3,8,1,14,6);r(0,6,9,4,5);}
                case 1 -> {outline(5,2,3,12,11);r(2,3,4,10,3);r(1,3,8,10,5);r(4,6,7,4,3);}
                case 2 -> {r(1,2,4,12,10);r(2,2,2,6,3);r(3,3,6,10,1);outline(2,2,5,12,9);r(4,6,9,4,2);}
                case 3 -> {r(5,6,1,4,14);r(5,1,6,14,4);r(5,3,3,10,10);r(0,5,5,6,6);outline(3,6,6,4,4);}
                case 4 -> {outline(2,2,2,12,12);r(1,3,3,10,10);r(3,5,3,6,4);r(2,5,9,6,4);r(0,9,3,2,3);}
                case 5 -> {star(4);r(3,7,3,2,3);r(4,5,12,1,1);r(4,10,12,1,1);}
                case 6 -> {outline(3,2,2,9,9);r(2,3,3,7,1);line(2,10,10,14,14);line(2,11,10,14,13);}
                case 7 -> {r(6,3,5,10,9);r(0,5,7,2,5);r(0,9,7,2,5);r(6,2,3,12,2);r(4,6,1,4,2);}
                case 8 -> {outline(5,2,2,11,12);line(4,4,11,12,3);line(4,5,12,13,4);r(3,11,2,2,2);r(4,3,12,3,2);}
                case 9 -> {outline(5,1,2,9,11);r(0,4,5,10,10);outline(2,4,5,10,10);r(3,6,7,6,1);}
                case 10 -> {r(2,6,2,4,8);r(2,4,7,8,3);r(2,6,10,4,2);r(2,7,12,2,1);r(5,2,13,12,2);}
                case 11 -> {r(5,7,1,2,2);r(5,7,13,2,2);r(5,1,7,2,2);r(5,13,7,2,2);outline(2,3,3,10,10);r(3,7,7,2,2);}
                case 12 -> {outline(5,2,2,12,12);r(1,3,3,10,3);r(2,4,8,8,2);r(3,4,11,5,1);}
                case 13 -> {r(2,7,2,2,12);r(2,2,7,12,2);r(3,7,4,2,3);}
            }
        }
        g.dispose();
        File dir=new File("src/main/resources/assets/yapirehberi/textures/gui");dir.mkdirs();
        ImageIO.write(sheet,"png",new File(dir,"workshop.png"));
        BufferedImage tile=new BufferedImage(32,32,BufferedImage.TYPE_INT_ARGB);
        Graphics2D t=tile.createGraphics();t.setColor(new Color(0x15242e));t.fillRect(0,0,32,32);
        t.setColor(new Color(0x1b3039));t.drawLine(0,0,31,0);t.drawLine(0,0,0,31);
        t.setColor(new Color(0x294a49));t.fillRect(0,0,2,2);t.dispose();
        ImageIO.write(tile,"png",new File(dir,"workshop-grid.png"));
    }
}
