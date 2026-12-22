import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import javax.imageio.ImageIO;

/** Original pixel-art source for the kitchen inventory icons and modeled block materials. */
final class KitchenArt {
    private static Path root;

    public static void main(String[] args) throws IOException {
        root = Path.of(args[0]).resolve("assets/nina_mc_mod/textures");
        item("tomato", "fruit", "#d64d38", "#f38d56");
        item("green_pepper", "pepper", "#387d36", "#91b84a");
        item("white_radish", "root", "#e5e7d0", "#81a44e");
        item("scallion", "scallion", "#3f8a47", "#d9e7af");
        item("garlic", "bulb", "#dfd2b4", "#aaa18e");
        item("ginger", "ginger", "#ba894b", "#e3bc75");
        item("napa_cabbage", "cabbage", "#6e9b4f", "#dcebb1");
        item("rice", "grain", "#ebdfb6", "#b49b73");
        item("soybean", "beans", "#dcb560", "#a97c38");
        item("tomato_pieces", "pieces", "#d64d38", "#f7bc73");
        item("pepper_strips", "pieces", "#3c963d", "#a7c867");
        item("pork_slices", "pieces", "#b44a4b", "#efb8a0");
        item("potato_strips", "strips", "#e8ce80", "#ab7a38");
        item("tofu", "tofu", "#e8dfbf", "#c9bb94");
        item("flour", "sack", "#eadbb8", "#b18a52");
        item("oil", "bottle", "#d9a22f", "#f2d976");
        item("salt", "shaker", "#d5e0ea", "#f7f5e9");
        item("soy_sauce", "bottle", "#633426", "#a64237");
        item("vinegar", "bottle", "#ae783b", "#e7ddad");
        item("cooking_wine", "bottle", "#e0b86f", "#bf583d");
        item("starch", "sack", "#e9e7dd", "#bdc4cb");
        item("bean_paste", "bottle", "#91432d", "#b76635");
        item("plate", "plate", "#e5eff1", "#81a9bc");
        item("spatula", "spatula", "#98a4a9", "#84593b");
        item("ladle", "ladle", "#b8c7c8", "#735138");
        item("knife", "knife", "#c8d0cc", "#674830");
        item("cookbook", "book", "#973e35", "#f0c47c");
        dish("tomato_eggs", false, "#d95035", "#ffd65a", "#6bac49");
        dish("pepper_pork", false, "#449c37", "#a55c43", "#c6b47c");
        dish("braised_pork", false, "#7e3c29", "#be7847", "#e8ac67");
        dish("garlic_cabbage", false, "#88b852", "#e8e9a4", "#D7B96C");
        dish("vinegar_potato", false, "#e4cd79", "#66a23f", "#ae8241");
        dish("egg_fried_rice", false, "#e6cd79", "#e7a449", "#55a84d");
        dish("mapo_tofu", false, "#c74b32", "#f0d09a", "#67a047");
        dish("fried_egg", false, "#f6eee1", "#f3b521", "#cba15c");
        dish("pan_salmon", false, "#e18969", "#bb664b", "#7ca442");
        dish("pan_steak", false, "#8b4b34", "#c07851", "#529446");
        dish("garlic_chicken", false, "#c79752", "#efd08c", "#95ab52");
        dish("scallion_pancake", false, "#d6a853", "#f3d78b", "#5e9b47");
        dish("steamed_egg", true, "#eccc63", "#f6e5a2", "#6b9a42");
        dish("steamed_fish", false, "#adc4bf", "#f1dfb5", "#408b54");
        dish("steamed_rice", true, "#f1e6ce", "#dfd0b0", "#c9c0a5");
        dish("steamed_buns", false, "#f2e8cf", "#cfb98e", "#e4d4aa");
        dish("radish_pork_soup", true, "#e1c997", "#f2eaca", "#bc8561");
        dish("tomato_egg_soup", true, "#d66c3c", "#e9c66c", "#63a649");
        dish("chicken_mushroom_soup", true, "#cfa96a", "#a67d5c", "#f2d6a0");
        dish("cabbage_tofu_soup", true, "#b8c087", "#f1dfb5", "#6a9c4e");
        dish("rice_porridge", true, "#f1e7d2", "#d6c9a7", "#e3dbc1");
        seed("tomato", "#d64d38", "#f38d56");
        tile("tomato_produce", "#d64d38", "#f38d56", false);
        seed("green_pepper", "#387d36", "#91b84a");
        tile("green_pepper_produce", "#387d36", "#91b84a", false);
        seed("white_radish", "#e5e7d0", "#81a44e");
        tile("white_radish_produce", "#e5e7d0", "#81a44e", false);
        seed("scallion", "#3f8a47", "#d9e7af");
        tile("scallion_produce", "#3f8a47", "#d9e7af", false);
        seed("garlic", "#dfd2b4", "#aaa18e");
        tile("garlic_produce", "#dfd2b4", "#aaa18e", false);
        seed("ginger", "#ba894b", "#e3bc75");
        tile("ginger_produce", "#ba894b", "#e3bc75", false);
        seed("napa_cabbage", "#6e9b4f", "#dcebb1");
        tile("napa_cabbage_produce", "#6e9b4f", "#dcebb1", false);
        seed("rice", "#ebdfb6", "#b49b73");
        tile("rice_produce", "#ebdfb6", "#b49b73", false);
        seed("soybean", "#dcb560", "#a97c38");
        tile("soybean_produce", "#dcb560", "#a97c38", false);
        tile("dark_iron", "#333c42", "#67727a", true);
        tile("steel", "#a7b1b7", "#e2e9e8", true);
        tile("steel_rim", "#687a83", "#c7d2d4", true);
        tile("wood", "#8d5f38", "#c99760", false);
        tile("bamboo", "#c69d58", "#e7c985", false);
        tile("bamboo_band", "#9d7434", "#cfa65e", false);
        tile("board", "#b68243", "#e1b77c", false);
        tile("board_edge", "#976334", "#bd8c57", false);
        tile("leaf", "#3e7939", "#8cb658", false);
        tile("stem", "#578c43", "#8bb65c", false);
        tile("raw_food", "#b5a251", "#e2c67c", false);
        tile("hot_food", "#cb8840", "#edc56b", false);
        tile("finished_food", "#b66f3a", "#efaf55", false);
        tile("broth", "#be8b4c", "#e6c386", false);
    }

    private static Color rgb(String hex) { return Color.decode(hex); }
    private static Color mix(Color a, Color b, float t) {
        return new Color(Math.round(a.getRed() * (1-t) + b.getRed() * t),
            Math.round(a.getGreen() * (1-t) + b.getGreen() * t),
            Math.round(a.getBlue() * (1-t) + b.getBlue() * t));
    }
    private static Color dark(Color c) { return mix(c, new Color(38, 28, 25), .45F); }
    private static Color light(Color c) { return mix(c, new Color(255, 249, 221), .36F); }
    private static BufferedImage canvas() { return new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB); }
    private static Graphics2D brush(BufferedImage i) {
        var g = i.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        return g;
    }
    private static void rect(Graphics2D g, Color c, int x, int y, int w, int h) {
        g.setColor(c); g.fillRect(x, y, w, h);
    }
    private static void oval(Graphics2D g, Color c, int x, int y, int w, int h) {
        g.setColor(c); g.fillOval(x, y, w, h);
    }
    private static void poly(Graphics2D g, Color c, int... points) {
        var p = new Polygon();
        for (int i = 0; i < points.length; i += 2) p.addPoint(points[i], points[i+1]);
        g.setColor(c); g.fillPolygon(p);
    }
    private static void blob(Graphics2D g, Color c, int x, int y, int w, int h) {
        oval(g, dark(c), x, y, w, h);
        oval(g, c, x+1, y+1, Math.max(1,w-2), Math.max(1,h-2));
        oval(g, light(c), x+2, y+2, Math.max(1,w/3), Math.max(1,h/4));
    }
    private static void output(BufferedImage image, String name) throws IOException {
        Path path = root.resolve(name + ".png");
        Files.createDirectories(path.getParent());
        ImageIO.write(image, "PNG", path.toFile());
    }

    private static void item(String key, String shape, String main, String secondary) throws IOException {
        var i = canvas(); var g = brush(i); var c = rgb(main); var a = rgb(secondary);
        Color leaf = rgb("#438544"), pale = rgb("#e7efba");
        switch (shape) {
            case "fruit" -> {
                blob(g,c,4,12,18,16); blob(g,c,14,8,15,15);
                poly(g,leaf,10,12,13,7,15,11,22,10,17,15,13,13);
                poly(g,leaf,20,9,22,5,24,10,28,10,24,13);
                rect(g,a,8,16,4,2);
            }
            case "pepper" -> {
                poly(g,dark(c),9,8,19,5,25,8,28,14,25,22,18,28,10,26,5,19,6,12);
                poly(g,c,10,10,19,7,24,10,26,15,23,22,17,26,11,24,7,18,8,12);
                poly(g,a,10,13,13,10,15,13,12,21,10,20);
                poly(g,leaf,14,8,17,3,20,4,20,9);
            }
            case "root" -> {
                poly(g,dark(c),7,11,20,8,25,13,23,19,16,25,8,29,5,27,8,20);
                poly(g,c,9,13,20,10,23,13,21,19,15,24,7,27,10,19);
                poly(g,Color.WHITE,11,14,15,12,14,18,10,22);
                poly(g,leaf,19,11,16,4,19,3,23,7,25,3,28,5,25,13);
            }
            case "scallion" -> {
                for(int k=0;k<3;k++){
                    int x=4+k*5;
                    poly(g,dark(c),x,27,x+2,12,x+6,3,x+9,4,x+5,18,x+5,29);
                    poly(g,c,x+2,20,x+4,10,x+8,5,x+6,16,x+4,24);
                    poly(g,a,x+1,27,x+2,20,x+5,20,x+4,28);
                }
            }
            case "bulb" -> {
                blob(g,c,5,13,22,15); blob(g,a,9,11,9,17); blob(g,c,16,12,9,15);
                poly(g,light(c),12,13,14,4,18,4,19,13);
                rect(g,dark(a),13,27,8,1);
            }
            case "ginger" -> {
                blob(g,c,5,15,18,11); blob(g,c,12,7,11,16); blob(g,c,19,11,10,12);
                blob(g,a,5,10,11,10); rect(g,light(a),11,19,8,2);
            }
            case "cabbage" -> {
                blob(g,dark(c),3,5,26,24); blob(g,c,5,7,21,21); blob(g,a,10,10,15,16);
                poly(g,light(a),15,28,13,14,9,8,14,10,17,17,20,9,22,11,18,21,18,28);
                poly(g,c,4,14,9,17,12,25,9,25,4,22);
            }
            case "grain", "beans" -> {
                var r = new Random(key.hashCode());
                for(int k=0;k<22;k++){
                    int x=5+r.nextInt(20),y=8+r.nextInt(18);
                    if (shape.equals("grain")) { poly(g,dark(c),x,y,x+5,y-2,x+6,y,x+1,y+2); rect(g,c,x+1,y,4,1); }
                    else blob(g,k%4==0?a:c,x,y,5,4);
                }
            }
            case "pieces", "strips" -> {
                var r = new Random(key.hashCode());
                for(int k=0;k<9;k++){
                    int x=4+r.nextInt(19),y=6+r.nextInt(20);
                    int w=shape.equals("strips")?8:6, h=shape.equals("strips")?3:6;
                    poly(g,dark(c),x,y,x+w-1,y-2,x+w+1,y+h-2,x+1,y+h);
                    poly(g,k%3==0?a:c,x+1,y,x+w-1,y-1,x+w,y+h-2,x+2,y+h-1);
                    rect(g,light(a),x+2,y,3,1);
                }
            }
            case "tofu" -> {
                poly(g,dark(a),4,12,15,6,28,12,28,23,16,29,4,23);
                poly(g,c,5,12,15,7,27,12,16,18);
                poly(g,a,5,13,16,18,16,28,5,22);
                poly(g,light(c),17,18,27,13,27,22,17,28);
                rect(g,light(c),13,9,8,2);
            }
            case "sack" -> {
                poly(g,dark(a),8,7,24,7,25,12,28,25,24,29,7,29,4,25,7,12);
                poly(g,c,9,9,23,9,24,14,26,25,23,27,8,27,6,24,8,14);
                rect(g,a,9,10,14,3); rect(g,light(c),10,15,12,7); rect(g,dark(a),12,18,8,2);
            }
            case "bottle" -> {
                rect(g,dark(a),13,3,7,5); rect(g,a,13,4,7,3);
                poly(g,dark(c),13,7,20,7,20,11,24,14,24,28,8,28,8,14,13,11);
                poly(g,c,14,8,19,8,19,12,22,15,22,26,10,26,10,15,14,12);
                rect(g,light(c),11,15,2,9); rect(g,a,10,17,12,6); rect(g,light(a),12,18,8,1);
            }
            case "shaker" -> {
                rect(g,dark(c),10,7,12,3); rect(g,c,11,5,10,3);
                for(int k=0;k<3;k++) rect(g,dark(c),12+k*3,5,1,1);
                poly(g,dark(c),10,9,22,9,24,27,8,27);
                poly(g,a,12,10,20,10,22,25,10,25);
                rect(g,c,11,18,10,5); rect(g,light(c),12,12,2,5);
            }
            case "plate" -> plate(g,false);
            case "spatula", "ladle", "knife" -> {
                poly(g,dark(a),5,28,3,25,16,12,19,15,8,28);
                poly(g,a,6,26,5,25,16,14,17,15);
                if(shape.equals("ladle")){
                    blob(g,c,16,3,13,13); oval(g,dark(c),19,6,8,8); oval(g,light(c),20,6,5,3);
                }else if(shape.equals("knife")){
                    poly(g,dark(c),14,12,23,3,29,4,28,11,19,19);
                    poly(g,c,15,12,23,5,27,5,26,10,19,17);
                    poly(g,light(c),19,16,26,9,27,8,26,12,20,18);
                }else{
                    poly(g,dark(c),14,12,20,3,29,10,21,18);
                    poly(g,c,16,12,21,5,27,10,21,16);
                    for(int k=0;k<3;k++) poly(g,dark(c),18+k*2,12-k*2,21+k*2,7-k*2,22+k*2,8-k*2,19+k*2,13-k*2);
                }
            }
            case "book" -> {
                poly(g,dark(c),4,8,15,3,28,7,28,26,16,30,4,25);
                poly(g,c,5,9,15,5,15,27,5,23); poly(g,a,16,5,27,8,27,24,16,28);
                rect(g,light(a),18,11,7,2); rect(g,dark(a),18,15,6,1); rect(g,dark(a),18,18,7,1);
                rect(g,light(c),7,12,6,2);
            }
            default -> blob(g,c,6,6,20,20);
        }
        g.dispose();
        output(i,"item/kitchen_"+key);
    }

    private static void plate(Graphics2D g, boolean bowl) {
        Color edge = rgb("#647a84"), porcelain = rgb("#d4e4e7"), highlight = rgb("#f0f4ee");
        if (bowl) {
            poly(g,edge,3,13,29,13,26,23,21,28,11,28,6,23);
            poly(g,porcelain,5,15,27,15,24,23,20,26,12,26,8,23);
            rect(g,rgb("#87a8b0"),10,24,12,2);
            oval(g,edge,3,7,26,15); oval(g,highlight,4,8,24,13); oval(g,rgb("#a2b8b8"),6,10,20,9);
        } else {
            oval(g,edge,2,8,28,20); oval(g,porcelain,2,7,28,20);
            oval(g,highlight,3,7,26,18); oval(g,rgb("#abc6ca"),6,10,20,12);
            oval(g,rgb("#e6f0ed"),7,11,18,10);
        }
    }
    private static void dish(String key, boolean bowl, String base, String accent, String garnish) throws IOException {
        var image=canvas(); var g=brush(image); var c=rgb(base);var a=rgb(accent);var b=rgb(garnish);
        plate(g,bowl);
        var r = new Random(key.hashCode());
        if (key.equals("fried_egg")) {
            poly(g,dark(c),6,13,11,9,18,10,24,13,25,18,19,22,11,22,6,19);
            poly(g,c,7,13,12,10,19,11,24,14,24,18,19,21,12,21,7,18);
            blob(g,a,13,12,9,8);
        } else if (key.equals("pan_steak")) {
            poly(g,dark(c),7,13,13,10,23,12,26,17,22,21,11,22,6,18);
            poly(g,c,8,13,14,11,23,13,24,17,21,20,11,21,7,17);
            for(int n=0;n<3;n++) poly(g,dark(c),10+n*4,13,13+n*4,13,11+n*4,19,9+n*4,19);
            rect(g,b,22,19,3,2);
        } else if(key.equals("pan_salmon") || key.equals("steamed_fish")){
            poly(g,dark(c),6,16,10,11,19,10,25,14,27,11,27,21,24,18,18,22,10,21);
            poly(g,c,7,16,11,12,19,11,24,15,24,17,18,21,11,20);
            for(int n=0;n<3;n++) poly(g,a,12+n*4,13,14+n*4,12,13+n*4,20,11+n*4,19);
            rect(g,dark(c),9,15,1,1);rect(g,b,20,18,4,1);
        } else if(key.equals("steamed_buns")){
            blob(g,c,6,10,12,12);blob(g,c,16,10,11,12);rect(g,a,11,13,2,5);rect(g,a,21,13,2,5);
        } else if(key.equals("scallion_pancake")){
            blob(g,c,6,10,20,13);oval(g,a,8,11,15,10);
            for(int n=0;n<7;n++) rect(g,b,10+r.nextInt(12),13+r.nextInt(6),2,1);
        } else if(key.equals("steamed_rice")) {
            blob(g,c,7,7,18,12); oval(g,light(c),9,7,14,8);
            for(int n=0;n<14;n++) rect(g,a,9+r.nextInt(14),10+r.nextInt(7),2,1);
        } else if(key.contains("soup") || key.equals("rice_porridge") || key.equals("steamed_egg")){
            oval(g,dark(c),6,10,20,10);oval(g,c,7,10,18,9);
            for(int n=0;n<13;n++){int x=8+r.nextInt(16),y=11+r.nextInt(7);rect(g,n%4==0?b:a,x,y,2+(n%3),1+(n%2));}
            rect(g,light(c),10,11,6,1);
        } else if(key.equals("braised_pork") || key.equals("mapo_tofu")) {
            for(int n=0;n<10;n++){int x=7+r.nextInt(17),y=11+r.nextInt(8);rect(g,dark(c),x,y,5,4);rect(g,n%3==0?a:c,x,y,4,3);rect(g,light(a),x+1,y,2,1);}
            rect(g,b,19,15,3,1);
        } else {
            for(int n=0;n<18;n++){
                int x=7+r.nextInt(18),y=11+r.nextInt(9);
                Color color = n%5==0?b:n%2==0?c:a;
                int w = key.equals("vinegar_potato")?6:4+(n%3);
                poly(g,dark(color),x,y,x+w,y-1,x+w,y+2,x+1,y+3);
                rect(g,color,x+1,y,w-1,2);
            }
            rect(g,light(a),11,11,3,1);
        }
        g.dispose();output(image,"item/kitchen_"+key);
    }

    private static void seed(String key, String base, String accent) throws IOException {
        var image=canvas();var g=brush(image);var c=rgb(base);var a=rgb(accent);
        poly(g,rgb("#785f3d"),7,4,25,4,26,27,6,27);
        poly(g,rgb("#d7c296"),8,5,24,5,24,25,8,25);
        rect(g,rgb("#a28a59"),8,6,16,3);
        rect(g,rgb("#f0dfb2"),10,11,12,12);
        blob(g,c,11,12,10,8);rect(g,a,13,14,4,2);
        rect(g,rgb("#826a43"),10,23,11,1);
        g.dispose();output(image,"item/kitchen_"+key+"_seeds");
    }

    private static void tile(String key,String main,String secondary,boolean metal) throws IOException {
        var i=new BufferedImage(16,16,BufferedImage.TYPE_INT_RGB);var c=rgb(main);var a=rgb(secondary);
        var r=new Random(key.hashCode());
        for(int y=0;y<16;y++) for(int x=0;x<16;x++){
            float t=metal?((float)Math.sin(x*.65+y*.12)+1)*.17F:
                ((float)Math.sin(y*1.2+x*.12)+1)*.10F;
            t=Math.min(.55F,t+r.nextFloat()*.13F);
            i.setRGB(x,y,mix(c,a,t).getRGB());
        }
        output(i,"block/kitchen/"+key);
    }
}
