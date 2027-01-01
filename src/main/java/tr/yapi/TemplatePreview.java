package tr.yapi;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.Base64TextureProvider2d;
import net.minecraft.resources.Identifier;
import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;

/** Data-driven high-resolution isometric previews, cached as a single texture per plan. */
final class TemplatePreview {
    private static final int W=768,H=528;
    private record Voxel(int x,int y,int z,int rgb){}
    private final byte[] png;
    private final Identifier id;
    private final int width,height,count;
    private boolean registered;
    private TemplatePreview(byte[] png,Identifier id,int width,int height,int count){
        this.png=png;this.id=id;this.width=width;this.height=height;this.count=count;
    }
    static TemplatePreview make(Plan.Book book,String json){
        try{
            String hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json.getBytes(StandardCharsets.UTF_8)));
            String path="textures/preview/"+hash+".png";
            try(var in=TemplatePreview.class.getResourceAsStream("/assets/yapirehberi/"+path)){
                if(in!=null){var image=ImageIO.read(in);if(image!=null)return new TemplatePreview(null,Identifier.parse("yapirehberi:"+path),image.getWidth(),image.getHeight(),book.counts().size()+11);}
            }
        }catch(Exception ignored){}
        return make(book);
    }
    static TemplatePreview make(Plan.Book book){
        int height=book.layers().stream().mapToInt(l->l.step().y()).max().orElse(0)+1;
        int stride=Math.max(1,(Math.max(height,Math.max(book.width(),book.depth()))+71)/72);
        var voxels=new HashMap<Integer,Voxel>();
        var colors=new HashMap<Item,Integer>();
        for(var layer:book.layers()){
            int y=layer.step().y()/stride;
            for(var cell:layer.cells()){
                int x=cell.x()/stride,z=cell.z()/stride;
                int key=(y*128+z)*128+x;
                int rgb=colors.computeIfAbsent(cell.item(),TemplatePreview::color);
                voxels.put(key,new Voxel(x,y,z,rgb));
            }
        }
        int bx=(book.width()+stride-1)/stride,bz=(book.depth()+stride-1)/stride,by=(height+stride-1)/stride;
        double scale=Math.min((W-48.0)/(bx+bz),(H-54.0)/((bx+bz)*.48+by));
        double ox=(W-(bx-bz)*scale)/2,oy=H-27-(bx+bz)*scale*.48;
        BufferedImage img=new BufferedImage(W,H,BufferedImage.TYPE_INT_ARGB);
        Graphics2D g=img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setPaint(new GradientPaint(0,0,new Color(0x263443),0,H,new Color(0x151d27)));
        g.fillRect(0,0,W,H);
        g.setColor(new Color(0x303f4b));
        for(int xx=0;xx<W;xx+=32)g.drawLine(xx,0,xx,H);
        for(int yy=0;yy<H;yy+=32)g.drawLine(0,yy,W,yy);
        g.setColor(new Color(0x45574d));
        g.fillPolygon(new int[]{px(ox,scale,0,0),px(ox,scale,bx,0),px(ox,scale,bx,bz),px(ox,scale,0,bz)},
            new int[]{py(oy,scale,0,0,0),py(oy,scale,bx,0,0),py(oy,scale,bx,0,bz),py(oy,scale,0,0,bz)},4);
        var order=new ArrayList<>(voxels.values());
        order.sort(Comparator.comparingInt((Voxel v)->v.x()+v.y()+v.z()).thenComparingInt(Voxel::y).thenComparingInt(Voxel::x));
        for(var v:order){
            int x=v.x(),y=v.y(),z=v.z();
            if(!voxels.containsKey((y*128+z)*128+x+1))
                face(g,shade(v.rgb(),.70),ox,oy,scale,new int[][]{{x+1,y,z},{x+1,y,z+1},{x+1,y+1,z+1},{x+1,y+1,z}});
            if(!voxels.containsKey((y*128+z+1)*128+x))
                face(g,shade(v.rgb(),.84),ox,oy,scale,new int[][]{{x,y,z+1},{x+1,y,z+1},{x+1,y+1,z+1},{x,y+1,z+1}});
            if(!voxels.containsKey(((y+1)*128+z)*128+x))
                face(g,shade(v.rgb(),1.13),ox,oy,scale,new int[][]{{x,y+1,z},{x+1,y+1,z},{x+1,y+1,z+1},{x,y+1,z+1}});
        }
        g.dispose();
        try{
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            ImageIO.write(img,"png",out);
            return new TemplatePreview(out.toByteArray(),Identifier.parse("yapirehberi:dynamic/preview_"+UUID.randomUUID().toString().replace("-","")),W,H,voxels.size()+12);
        }catch(IOException e){throw new IllegalStateException("Preview encoding",e);}
    }
    private static int px(double ox,double scale,int x,int z){return (int)Math.round(ox+(x-z)*scale);}
    private static int py(double oy,double scale,int x,int y,int z){return (int)Math.round(oy+((x+z)*.48-y)*scale);}
    private static void face(Graphics2D g,int rgb,double ox,double oy,double scale,int[][] pts){
        int[] xs=new int[4],ys=new int[4];
        for(int i=0;i<4;i++){xs[i]=px(ox,scale,pts[i][0],pts[i][2]);ys[i]=py(oy,scale,pts[i][0],pts[i][1],pts[i][2]);}
        g.setColor(new Color(rgb));g.fillPolygon(xs,ys,4);
    }
    private static int shade(int c,double f){
        return Math.min(255,(int)((c>>16&255)*f))<<16|Math.min(255,(int)((c>>8&255)*f))<<8|Math.min(255,(int)((c&255)*f));
    }
    private static int color(Item item){
        String n=BuiltInRegistries.ITEM.getKey(item).toString();
        if(n.contains("water")||n.contains("blue")||n.contains("cyan"))return 0x558eae;
        if(n.contains("glass"))return 0x88b9c7;
        if(n.contains("leaves")||n.contains("grass")||n.contains("moss")||n.contains("green"))return 0x608952;
        if(n.contains("spruce")||n.contains("dark_oak"))return 0x77583e;
        if(n.contains("birch")||n.contains("sand"))return 0xdac6a0;
        if(n.contains("oak")||n.contains("wood")||n.contains("plank")||n.contains("log"))return 0xad8a54;
        if(n.contains("white")||n.contains("quartz")||n.contains("snow")||n.contains("calcite"))return 0xdcdeda;
        if(n.contains("brick")||n.contains("red")||n.contains("terracotta"))return 0xa65e4e;
        if(n.contains("deepslate")||n.contains("black")||n.contains("basalt"))return 0x505c62;
        if(n.contains("gold")||n.contains("yellow"))return 0xd9ae5c;
        if(n.contains("purple")||n.contains("amethyst"))return 0xa58abf;
        if(n.contains("stone")||n.contains("andesite"))return 0x9aa5a7;
        int h=n.hashCode();return (112+(h&63))<<16|(120+(h>>8&63))<<8|(125+(h>>16&63));
    }
    void draw(GuiGraphicsExtractor g,int x,int y,int w,int h){
        if(w<=0||h<=0)return;
        if(png!=null&&!registered){
            Minecraft.getInstance().getTextureManager().registerProvider(id,new Base64TextureProvider2d(Base64.getEncoder().encodeToString(png)));
            registered=true;
        }
        double scale=Math.min(w/(double)width,h/(double)height);
        int rw=Math.max(1,(int)(width*scale)),rh=Math.max(1,(int)(height*scale));
        int ox=x+(w-rw)/2,oy=y+(h-rh)/2;
        WorkshopUi.smoothBlit(g,id,ox,oy,ox+rw,oy+rh,0f,1f,0f,1f);
    }
    void release(){
        if(registered){Minecraft.getInstance().getTextureManager().release(id);registered=false;}
    }
    int size(){return count;}
}
