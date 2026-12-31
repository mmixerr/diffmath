package org.diffmath.solver.patch;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import java.util.Arrays;
import java.util.Random;

public final class CropPrepTest {
    static int checks=0;
    static void ck(boolean ok,String msg){checks++;if(!ok)throw new AssertionError(msg);}
    static int pix(int g){g=Math.max(0,Math.min(255,g));return 0xff000000|(g<<16)|(g<<8)|g;}
    static int gray(byte[] a,int i){return a[i]&255;}
    static double sd(byte[] data,int[] samples){double s=0,s2=0;for(int idx:samples){double v=gray(data,idx);s+=v;s2+=v*v;}double m=s/samples.length;return Math.sqrt(Math.max(0,s2/samples.length-m*m));}
    static void checkSynthetic() throws Exception {
        int w=640,h=220;int[] a=new int[w*h];
        boolean[] ink=new boolean[a.length];
        // Nonuniform illumination plus weak thin pen strokes and small prime marks.
        int[][] strokes={{100,78,101,145},{100,112,126,150},{145,78,145,145},{160,62,162,69},{168,62,170,69},
            {210,103,238,104},{210,113,238,114},{292,84,301,91},{301,91,311,84},{290,130,320,131},{335,78,335,145},
            {376,62,376,68},{383,62,383,68},{393,62,393,68},{420,88,438,88},{438,88,438,113},{420,113,438,113}};
        for(int[] s:strokes){int steps=Math.max(Math.abs(s[2]-s[0]),Math.abs(s[3]-s[1]));for(int j=0;j<=steps;j++){int x=(int)Math.round(s[0]+(s[2]-s[0])*(double)j/Math.max(1,steps)),y=(int)Math.round(s[1]+(s[3]-s[1])*(double)j/Math.max(1,steps));ink[y*w+x]=true;}}
        Random rand=new Random(539);
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int b=(int)(125+100.0*x/w+10*Math.sin(y*.025));
            int noise=rand.nextInt(7)-3;
            a[y*w+x]=pix(b+noise-(ink[y*w+x]?62:0));
        }
        int[] original=a.clone();CropPrep.Result r=CropPrep.prepare(a,w,h,true);
        ck(Arrays.equals(original,a),"Input pixels unchanged");
        ck(r.gray.length==a.length&&r.soft.length==a.length&&r.inkBoost.length==a.length,"Dimensions unchanged");
        ck(r.backgroundMax-r.backgroundMin>=65,"Lighting variation detected");
        ck(!r.warnings.isEmpty(),"Warning present");
        int[] samples=new int[w];for(int x=0;x<w;x++)samples[x]=20*w+x;
        double before=sd(r.gray,samples),after=sd(r.soft,samples);
        ck(after<before*.45,"Paper variation should fall; before="+before+" after="+after);
        double c0=0,c1=0,c2=0;int strokeN=0;
        for(int i=1;i<ink.length-1;i++)if(ink[i]&&!ink[i+2]&&i+2<ink.length&&i%w<w-3){
            c0+=gray(r.gray,i+2)-gray(r.gray,i);
            c1+=gray(r.soft,i+2)-gray(r.soft,i);
            c2+=gray(r.inkBoost,i+2)-gray(r.inkBoost,i);
            strokeN++;
        }
        c0/=strokeN;c1/=strokeN;c2/=strokeN;
        ck(c1>=c0,"Soft contrast should preserve faint line "+c0+" -> "+c1);
        ck(c2>=c1,"Boosted variant strengthens ink "+c1+" -> "+c2);
        // All five separately drawn prime strokes still present at known coordinates.
        for(int[] p:new int[][]{{160,62},{168,62},{376,62},{383,62},{393,62}}){
            int idx=p[1]*w+p[0];
            ck(gray(r.soft,idx+4)-gray(r.soft,idx)>45,"Prime preserved at "+p[0]+","+p[1]);
        }
        if(System.getProperty("preview")!=null){
            BufferedImage img=new BufferedImage(w,h*3+12,BufferedImage.TYPE_INT_RGB);
            img.setRGB(0,0,w,h,CropPrep.toArgb(r.gray),0,w);
            img.setRGB(0,h+6,w,h,CropPrep.toArgb(r.soft),0,w);
            img.setRGB(0,2*h+12,w,h,CropPrep.toArgb(r.inkBoost),0,w);
            ImageIO.write(img,"png",new File(System.getProperty("preview")));
        }
        System.out.printf(java.util.Locale.US,"Synthetic paper background SD: %.1f -> %.1f; faint stroke contrast: %.1f -> %.1f (boost %.1f)%n",before,after,c0,c1,c2);
    }
    static void edgeCases(){
        int[] a=new int[10*10]; Arrays.fill(a,0x00000000);
        CropPrep.Result r=CropPrep.prepare(a,10,10,false);
        ck(gray(r.gray,0)==255,"Transparent black composites on white");
        ck(r.inkBoost==null,"Extra variant is optional");
        ck(r.warnings.size()>=2,"Tiny and blank warning");
        int[] raw=CropPrep.toArgb(r.gray);ck(raw[0]==0xffffffff,"ARGB white");
        int[] f=new int[96*96]; Arrays.fill(f,pix(245));
        for(int y=0;y<96;y++)f[y*96]=pix(40);
        CropPrep.Result e=CropPrep.prepare(f,96,96,true);
        ck(e.borderDarkFraction>.015,"Edge mark detected");
        ck(e.warnings.toString().contains("краем рамки"),"Crop edge warning");
        int[] dark=new int[100];Arrays.fill(dark,pix(8));
        CropPrep.Result d=CropPrep.prepare(dark,10,10,true);ck(gray(d.soft,0)==8,"Low-background fallback");
        ck(d.warnings.toString().contains("тёмная"),"Dark paper warning");
        for(int[] bad:new int[][]{{0,1},{5,5},{4097,1},{4000,4000},{-1,2}}){
            try{CropPrep.prepare(new int[1],bad[0],bad[1],false);throw new AssertionError("Should reject "+Arrays.toString(bad));}catch(IllegalArgumentException ex){checks++;}
        }
        ck(CropPrep.prepare(f,96,96,true).soft.length==9216,"Repeated call");
        ck(Arrays.equals(CropPrep.prepare(f,96,96,true).soft,e.soft),"Deterministic");
    }
    public static void main(String[] args)throws Exception{checkSynthetic();edgeCases();System.out.println("CROP PREP: "+checks+" checks passed");}
}

