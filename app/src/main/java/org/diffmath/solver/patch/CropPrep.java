package org.diffmath.solver.patch;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Offline crop preprocessing, independent of Android and OCR vendor.
 * Output dimensions match input. No thresholding, erasing, morphology or inferred rotation.
 * Keep the original crop; these are optional recognition variants only.
 */
public final class CropPrep {
    private CropPrep(){}
    public static final int MAX_SIDE=4096, MAX_PIXELS=8_000_000;
    public static final class Result {
        public final int width,height;
        /** 8-bit grayscale; unsigned values via & 255. */
        public final byte[] gray, soft;
        public final byte[] inkBoost;
        public final int backgroundMin,backgroundMax;
        public final double darkFraction,borderDarkFraction;
        public final List<String> warnings;
        private Result(int w,int h,byte[] gray,byte[] soft,byte[] stronger,
                       int lo,int hi,double dark,double border,List<String> warnings){
            width=w;height=h;this.gray=gray;this.soft=soft;inkBoost=stronger;
            backgroundMin=lo;backgroundMax=hi;darkFraction=dark;borderDarkFraction=border;
            this.warnings=Collections.unmodifiableList(new ArrayList<String>(warnings));
        }
    }

    /** Source pixels are Android-compatible ARGB, row-major. Caller retains ownership. */
    public static Result prepare(int[] argb,int width,int height,boolean extraInkVariant){
        if(argb==null||width<=0||height<=0||width>MAX_SIDE||height>MAX_SIDE||
           (long)width*height>MAX_PIXELS||argb.length!=(long)width*height)
            throw new IllegalArgumentException("Обрежьте снимок: допустимо до 4096 пикселей по стороне и до 8 млн пикселей.");
        int n=width*height;
        byte[] gray=new byte[n],soft=new byte[n],strong=extraInkVariant?new byte[n]:null;
        int[] hist=new int[256];
        for(int i=0;i<n;i++){
            int p=argb[i],a=p>>>24,r=(p>>>16)&255,g=(p>>>8)&255,b=p&255;
            int y=(77*r+150*g+29*b+128)>>8;
            // Composite transparencies on white paper; transparent black must not become ink.
            y=(a*y+(255-a)*255+127)/255;
            gray[i]=(byte)y;hist[y]++;
        }
        int p01=percentile(hist,n,.01),p99=percentile(hist,n,.99);
        int target=Math.max(24,Math.min(96,Math.min(width,height)/8));
        int nx=Math.max(1,(width+target-1)/target),ny=Math.max(1,(height+target-1)/target);
        double sx=(double)width/nx,sy=(double)height/ny;
        int[] backgrounds=new int[nx*ny];int lo=255,hi=0;
        // Exact per-tile histogram. High percentile estimates light paper, not the dark glyphs.
        for(int ty=0;ty<ny;ty++)for(int tx=0;tx<nx;tx++){
            int x0=tx*width/nx,x1=(tx+1)*width/nx,y0=ty*height/ny,y1=(ty+1)*height/ny;
            int[] h=new int[256];int count=0;
            for(int y=y0;y<y1;y++)for(int x=x0;x<x1;x++){h[gray[y*width+x]&255]++;count++;}
            int q=percentile(h,count,.86);
            backgrounds[ty*nx+tx]=q;lo=Math.min(lo,q);hi=Math.max(hi,q);
        }
        List<String> warnings=new ArrayList<String>();
        if(Math.min(width,height)<64)warnings.add("Небольшой фрагмент: лучше сделать крупный исходный снимок, не увеличивая его искусственно.");
        if(p99-p01<28)warnings.add("Низкий глобальный контраст. Сравните оригинал и усиленный вариант, проверьте тонкие штрихи.");
        if(p99<100||lo<35)warnings.add("Часть фона очень тёмная. Осветлите лист; усиление фона может быть ненадёжным.");
        if(hi-lo>45)warnings.add("Обнаружена неодинаковая освещённость. Предлагается вариант с выравниванием фона; исходник сохранён.");
        boolean usable=p99>=65&&hi>=65;
        int dark=0,borderDark=0,borderN=0;
        int edge=Math.max(1,Math.min(width,height)/100);
        for(int y=0;y<height;y++)for(int x=0;x<width;x++){
            int idx=y*width+x,g=gray[idx]&255;
            // Smooth bilinear interpolation; no visible seams between tiles.
            double bx=Math.max(0,Math.min(nx-1,(x+.5)/sx-.5));
            double by=Math.max(0,Math.min(ny-1,(y+.5)/sy-.5));
            int u=(int)bx,v=(int)by,U=Math.min(u+1,nx-1),V=Math.min(v+1,ny-1);
            double f=bx-u,h=by-v;
            double bg=(1-h)*((1-f)*backgrounds[v*nx+u]+f*backgrounds[v*nx+U])
                       +h*((1-f)*backgrounds[V*nx+u]+f*backgrounds[V*nx+U]);
            // Monotonic subtraction: no pixels are removed or geometrically joined.
            // Retain a little local background texture; hard thresholds can erase tiny primes.
            int z=usable?clamp((int)Math.round(247-(bg-g)*1.12)):g;
            soft[idx]=(byte)z;
            if(strong!=null){int v2=usable?clamp((int)Math.round(247-(bg-g)*1.52)):g;strong[idx]=(byte)v2;}
            if(z<185)dark++;
            boolean border=x<edge||x>=width-edge||y<edge||y>=height-edge;
            if(border){borderN++;if(z<195)borderDark++;}
        }
        double frac=(double)dark/n,border=(double)borderDark/Math.max(1,borderN);
        if(frac<.001)warnings.add("Почти нет тёмных знаков: запись может быть пустой или слишком бледной.");
        if(frac>.6)warnings.add("Очень много тёмных пикселей: возможно, выбран тёмный фон либо слишком плотный фрагмент.");
        if(border>.015)warnings.add("Тёмные штрихи рядом с краем рамки: убедитесь, что не обрезаны степени, штрихи и дробная черта.");
        return new Result(width,height,gray,soft,strong,lo,hi,frac,border,warnings);
    }
    private static int clamp(int x){return x<0?0:x>255?255:x;}
    private static int percentile(int[] h,int n,double frac){
        int target=Math.max(1,(int)Math.ceil(n*frac)),count=0;
        for(int i=0;i<h.length;i++){count+=h[i];if(count>=target)return i;}return 255;
    }

    /** Convert a variant to ARGB for Bitmap.createBitmap; no shared buffers. */
    public static int[] toArgb(byte[] grayscale){
        if(grayscale==null)throw new IllegalArgumentException("Нет изображения");
        int[] p=new int[grayscale.length];
        for(int i=0;i<p.length;i++){int v=grayscale[i]&255;p[i]=0xff000000|(v<<16)|(v<<8)|v;}
        return p;
    }
}

