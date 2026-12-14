package cn.qike.dou;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.ByteBuffer;
import javax.imageio.ImageIO;

/** Learn the sample player's glyphs in RAM. Never bundle a player's name in a build. */
final class TestName {
    static String from(BufferedImage im){
        int w=im.getWidth(), h=im.getHeight();
        ByteBuffer bytes=ByteBuffer.allocate(w*h*4);
        for(int y=0;y<h/5;y++)for(int x=0;x<w;x++)
            bytes.putInt((im.getRGB(x,y)<<8)|255);
        bytes.rewind();
        NameReader blank=new NameReader("");
        if(blank.identify(bytes,w,h,w*4,4)!=-1)throw new AssertionError("unconfigured nickname");
        String mask=blank.learnBox(bytes,w,h,w*4,4,1,2012,44,245,43);
        if(mask.isEmpty())throw new AssertionError("Check the 2608x1200 reference screenshot");
        return mask;
    }
    static String video(){
        String path=System.getenv("QIKE_TEST_SCREENSHOT");
        if(path==null||path.isEmpty())return "";
        try{return from(ImageIO.read(new File(path)));}
        catch(Exception e){throw new IllegalArgumentException("Check QIKE_TEST_SCREENSHOT",e);}
    }
}
