// SPDX-License-Identifier: Apache-2.0
import javax.imageio.ImageIO;
/** Verify static assets without loading Minecraft or allocating GPU resources. */
public final class ToastSpriteTest {
    public static void main(String[] args) throws Exception {
        String prefix = "/assets/musictoastenhanced/textures/gui/sprites/toast/";
        String[][] glyphs = {
            {"previous","##.....#","##....##","##...###","##.#####","##.#####","##...###","##....##","##.....#"},
            {"play",".#......",".###....",".#####..",".######.",".######.",".#####..",".###....",".#......"},
            {"pause",".##..##.",".##..##.",".##..##.",".##..##.",".##..##.",".##..##.",".##..##.",".##..##."}
        };
        for (String[] glyph : glyphs) for (boolean active : new boolean[]{true,false}) {
            verifyGlyph(prefix, glyph[0], glyph, active, false);
            if (glyph[0].equals("previous")) verifyGlyph(prefix, "next", glyph, active, true);
        }
        for (boolean small : new boolean[]{true,false}) for (boolean left : new boolean[]{true,false}) {
            int w = small ? 12 : 10, h = small ? 16 : 10, radius = small ? 4 : 3;
            var image = load(prefix, "fold_" + (small ? "small" : "large") + "_" + (left ? "left" : "right"), w,h);
            for (int y=0;y<h;y++) for (int x=0;x<w;x++) {
                int dy=y-h/2, px=w/2+(left?-1:1)*(radius/2-Math.abs(dy));
                int expected=Math.abs(dy)<=radius && (x==px||x==px+1) ? 0xFFE5E9E5 : 0;
                if(image.getRGB(x,y)!=expected) throw new AssertionError("Arrow pixel mismatch");
            }
        }
        System.out.println("All 12 static toast sprites preserve the original pixel silhouettes and colors");
    }
    private static java.awt.image.BufferedImage load(String prefix,String name,int w,int h) throws Exception {
        try(var in=ToastSpriteTest.class.getResourceAsStream(prefix+name+".png")) {
            if(in==null) throw new AssertionError("Missing sprite "+name);
            var image=ImageIO.read(in);
            if(image==null||image.getWidth()!=w||image.getHeight()!=h) throw new AssertionError("Bad sprite "+name);
            return image;
        }
    }
    private static void verifyGlyph(String prefix,String name,String[] glyph,boolean active,boolean mirror) throws Exception {
        var image=load(prefix,name+(active?"":"_disabled"),8,8);
        for(int y=0;y<8;y++) for(int x=0;x<8;x++) {
            int expected=glyph[y+1].charAt(mirror?7-x:x)=='#' ?
                (active?(y==0?0xFFF5F7EF:y==7?0xFFA6B0A7:0xFFE5E9E5):0xFF797F79):0;
            if(image.getRGB(x,y)!=expected) throw new AssertionError("Glyph pixel mismatch "+name);
        }
    }
}
