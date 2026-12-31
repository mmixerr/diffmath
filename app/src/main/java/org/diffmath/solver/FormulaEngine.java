package org.diffmath.solver;

import ai.onnxruntime.*;
import java.util.*;
import java.io.*;
import java.nio.*;

/** UniMERNet-T int8. Same pixel and decoding path for Android and desktop tests. */
public final class FormulaEngine {
    public interface Source {
        ByteBuffer model(String part) throws IOException;
        default int threads(){return 2;}
        InputStream vocabulary() throws IOException;
    }
    private static final int W=672,H=192;

    static FloatBuffer prepare(int[] pixels,int w,int h,boolean thicken) throws IOException {
        int[] hist=new int[256];
        byte[] grey=new byte[pixels.length];
        for(int i=0;i<pixels.length;i++){
            int p=pixels[i], g=(77*((p>>16)&255)+150*((p>>8)&255)+29*(p&255))>>8;
            g=255-((255-g)*(p>>>24)/255);
            grey[i]=(byte)g;hist[g]++;
        }
        int lo=0,hi=255,n=0;
        while(lo<254 && (n+=hist[lo])<pixels.length*.012)lo++;
        n=0;
        while(hi>lo && (n+=hist[hi])<pixels.length*.25)hi--;
        if(hi-lo<14)throw new IOException("Недостаточно контраста");
        int left=w,right=0,top=h,bottom=0;
        for(int i=0;i<grey.length;i++){
            int v=Math.max(0,Math.min(255,((grey[i]&255)-lo)*310/(hi-lo)));
            grey[i]=(byte)v;
            if(v<125){
                int x=i%w,y=i/w;
                left=Math.min(left,x);right=Math.max(right,x);
                top=Math.min(top,y);bottom=Math.max(bottom,y);
            }
        }
        if(right<=left||bottom<=top)throw new IOException("Нет штрихов");
        int pad=Math.max(2,(bottom-top)/12);
        int width=right-left+1+pad*2,height=bottom-top+1+pad*2;
        float scale=Math.min(W/(float)width,H/(float)height);
        int dw=Math.max(1,(int)(width*scale)),dh=Math.max(1,(int)(height*scale));
        float[] input=new float[W*H];
        Arrays.fill(input,-.7931f/.1738f);
        for(int y=0;y<dh;y++)for(int x=0;x<dw;x++){
            float u=(x+.5f)*width/dw-.5f+left-pad,v=(y+.5f)*height/dh-.5f+top-pad;
            int a=(int)Math.floor(u),b=(int)Math.floor(v);
            float color=255;
            if(a>=0&&a<w-1&&b>=0&&b<h-1){
                int k=b*w+a;
                float dx=u-a,dy=v-b;
                color=((grey[k]&255)*(1-dx)+(grey[k+1]&255)*dx)*(1-dy)
                     +((grey[k+w]&255)*(1-dx)+(grey[k+w+1]&255)*dx)*dy;
            }
            input[(y+(H-dh)/2)*W+x+(W-dw)/2]=(color/255f-.7931f)/.1738f;
        }
        if(thicken){
            float[] original=input.clone();
            for(int y=1;y<dh-1;y++)for(int x=1;x<dw-1;x++){
                int k=(y+(H-dh)/2)*W+x+(W-dw)/2;
                input[k]=Math.min(original[k],Math.min(Math.min(original[k-1],original[k+1]),Math.min(original[k-W],original[k+W])));
            }
        }
        return FloatBuffer.wrap(input);
    }

    public static String read(Source source,int[] pixels,int width,int height) throws IOException,OrtException {
        return read(source,pixels,width,height,false);
    }
    public static String read(Source source,int[] pixels,int width,int height,boolean thicken) throws IOException,OrtException {
        FloatBuffer image=prepare(pixels,width,height,thicken);
        OrtEnvironment env=OrtEnvironment.getEnvironment();
        try(OrtSession.SessionOptions options=new OrtSession.SessionOptions()){
            options.setIntraOpNumThreads(source.threads());
            options.setInterOpNumThreads(1);
            options.setCPUArenaAllocator(false);
            options.setMemoryPatternOptimization(false);
            FloatBuffer memory;
            try(OrtSession encoder=env.createSession(source.model("encoder"),options);
                OnnxTensor in=OnnxTensor.createTensor(env,image,new long[]{1,1,H,W});
                OrtSession.Result result=encoder.run(Collections.singletonMap("pixels",in))){
                memory=((OnnxTensor)result.get(0)).getFloatBuffer();
            }
            int dimension=memory.remaining()/126;
            int unit=dimension/32;
            try(OrtSession decoder=env.createSession(source.model("decoder"),options);
                OnnxTensor features=OnnxTensor.createTensor(env,memory,new long[]{1,126,dimension});
                OnnxTensor k=OnnxTensor.createTensor(env,FloatBuffer.allocate(0),new long[]{8,1,16,0,unit});
                OnnxTensor v=OnnxTensor.createTensor(env,FloatBuffer.allocate(0),new long[]{8,1,16,0,2*unit})){
                Map<String,OnnxTensor> args=new HashMap<>();
                args.put("memory",features);
                args.put("past_keys",k);
                args.put("past_values",v);
                OrtSession.Result cache=null;
                int token=0;
                List<Integer> ids=new ArrayList<>();
                try{
                    for(int i=0;i<128;i++){
                        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                        try(OnnxTensor current=OnnxTensor.createTensor(env,new long[][]{{token}})){
                            args.put("token",current);
                            OrtSession.Result next=decoder.run(args);
                            if(cache!=null)cache.close();
                            cache=next;
                            token=(int)((long[])next.get(0).getValue())[0];
                            if(token==2)return decode(source,ids);
                            ids.add(token);
                            args.put("past_keys",(OnnxTensor)next.get(1));
                            args.put("past_values",(OnnxTensor)next.get(2));
                        }
                    }
                    throw new IOException("Слишком длинная формула");
                }finally{if(cache!=null)cache.close();}
            }
        }
    }
    private static String decode(Source source,List<Integer> ids) throws IOException {
        Map<Integer,byte[]> vocab=new HashMap<>();
        Set<Integer> wanted=new HashSet<>(ids);
        try(DataInputStream data=new DataInputStream(new BufferedInputStream(source.vocabulary()))){
            for(int i=0;!wanted.isEmpty();i++){
                int length=data.readUnsignedShort();
                if(wanted.remove(i)){
                    byte[] word=new byte[length];data.readFully(word);vocab.put(i,word);
                }else if(data.skipBytes(length)!=length)throw new EOFException();
            }
        }
        ByteArrayOutputStream text=new ByteArrayOutputStream();
        for(int id:ids)text.write(vocab.get(id));
        return text.toString("UTF-8").trim();
    }
}


