import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.File;
import java.util.List;

// Original 16px sprites. Run java art/Icons.java from project root to rebuild.
class Icons {
    static final String palette=".kmdtawgosbr";
    static final int[] rgb={0,0x091621,0x204053,0x12666c,0x31bbac,0x78efcd,0xfff6cf,0xffc453,0xc56b32,0x738d9e,0xbce1e9,0xef6260};
    static final String cube="""
.......aa.......
.....aawwaa.....
...aawwaaawaa...
.aawwaattaaawaa.
awwaattaaattatwa
taattaawwaattatd
ttaawwaatttaatdd
tttaattaaaatdddd
tttttaaaatddddmd
tttttttadddddmmd
.ttatttadddmmmd.
..atwataddmmmd..
....attadmmd....
......tadm......
.......ad.......
................
""".replace(" ","t");
    static final String pin="""
.....kkkkkk.....
....kgwwwwgk....
...kgwwgggggk...
..kgwggooooggk..
..kwggokkkoggk..
..kwggokkkoggk..
..kgggokkkoggk..
..kggggoooggok..
...kgggggggok...
....kgggggok....
.....kgggok.....
......kgok......
....tt.kk.tt....
..taaa....aaat..
..dtttaaaattdd..
....dddddddd....
""".replace(' ', 't');
    static final String box="""
......kkkk......
.....kgwwgk.....
....kggoogok....
....ko....ok....
..kkkkkkkkkkkk..
.kgwwwwwwwwggok.
.kgggggggggggok.
.kogggkkkkggook.
.kkkkkawwakkkkk.
.koggoattaggoook
.koggoaaaagoook.
.kogggkkkkggook.
.kogggggggggook.
.kooooooooooook.
..kkkkkkkkkkkk..
................
""";
    static final String check="""
................
......tttt......
....ttaaaatt....
...taattttaat...
..tatttttttwat..
..tattttttwwat..
.tattttttwwttat.
.tatwwttwwtttat.
.tattwwwwttttat.
.tatttwwtttttat.
..tattttttttat..
..tattttttttat..
...taattttaat...
....ttaaaatt....
......tttt......
................
""".replace(' ','a');
    static final String stairs="""
...........gg...
.........ggwwg..
...........gg...
...........gg...
..........aaaaa.
..........atttd.
..........atttd.
......aaaaatttd.
......atttttttd.
......atttttttd.
..aaaaatttttttd.
..atttttttttttd.
..atttttttttttd.
..ddddddddddddd.
................
................
""";
    public static void main(String[] args) throws Exception {
        var icons=List.of(cube,pin,box,check,stairs);
        var sheet=new BufferedImage(80,16,BufferedImage.TYPE_INT_ARGB);
        for(int i=0;i<icons.size();i++) {
            var lines=icons.get(i).lines().toList();
            for(int y=0;y<16;y++) for(int x=0;x<16;x++){
                int index=palette.indexOf(lines.get(y).charAt(x));
                if(index!=0) sheet.setRGB(16*i+x,y,0xff000000|rgb[index]);
            }
        }
        ImageIO.write(sheet,"png",new File("src/main/resources/assets/yapirehberi/textures/gui/tools.png"));
        var logo=new BufferedImage(64,64,BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<64;y++) for(int x=0;x<64;x++) {
            int pixel=sheet.getRGB(x/4,y/4);
            logo.setRGB(x,y,pixel==0?0xff102432:pixel);
        }
        ImageIO.write(logo,"png",new File("src/main/resources/assets/yapirehberi/icon.png"));
    }
}
