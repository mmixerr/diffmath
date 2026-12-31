package org.diffmath.solver;

import android.content.*;
import android.content.res.AssetFileDescriptor;
import android.graphics.*;
import android.net.Uri;
import android.view.*;
import androidx.exifinterface.media.ExifInterface;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.io.*;
import java.util.function.Consumer;
import org.diffmath.solver.patch.CropPrep;

final class PhotoInput extends View {
    final Bitmap bitmap;
    final RectF area=new RectF(),selection=new RectF();
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    float x0,y0;
    PhotoInput(Context c,Bitmap bitmap){
        super(c);this.bitmap=bitmap;
        setContentDescription("Выделите прямоугольник вокруг одной формулы. Касание сбрасывает выделение.");
    }
    @Override protected void onDraw(Canvas canvas){
        float s=Math.min(getWidth()/(float)bitmap.getWidth(),getHeight()/(float)bitmap.getHeight());
        float dx=(getWidth()-s*bitmap.getWidth())/2,dy=(getHeight()-s*bitmap.getHeight())/2;
        area.set(dx,dy,getWidth()-dx,getHeight()-dy);
        paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);
        canvas.drawBitmap(bitmap,null,area,paint);
        if(!selection.isEmpty()){
            canvas.save();canvas.clipRect(selection,Region.Op.DIFFERENCE);canvas.drawColor(0x88071835);canvas.restore();
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(5);paint.setColor(0xff00c8a4);
            canvas.drawRect(selection,paint);
        }
    }
    @Override public boolean onTouchEvent(MotionEvent event){
        float x=Math.min(area.right,Math.max(area.left,event.getX()));
        float y=Math.min(area.bottom,Math.max(area.top,event.getY()));
        if(event.getActionMasked()==MotionEvent.ACTION_DOWN){
            x0=x;y0=y;getParent().requestDisallowInterceptTouchEvent(true);
        }
        selection.set(Math.min(x,x0),Math.min(y,y0),Math.max(x,x0),Math.max(y,y0));
        if(event.getActionMasked()==MotionEvent.ACTION_UP){
            if(selection.width()<10||selection.height()<10)selection.setEmpty();
            performClick();
        }
        invalidate();return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
    Bitmap crop(){
        if(selection.isEmpty()||area.isEmpty())return bitmap;
        float scale=bitmap.getWidth()/area.width();
        int x=Math.max(0,Math.min(bitmap.getWidth()-1,(int)((selection.left-area.left)*scale)));
        int y=Math.max(0,Math.min(bitmap.getHeight()-1,(int)((selection.top-area.top)*scale)));
        return Bitmap.createBitmap(bitmap,x,y,Math.max(1,Math.min(bitmap.getWidth()-x,(int)(selection.width()*scale))),
            Math.max(1,Math.min(bitmap.getHeight()-y,(int)(selection.height()*scale))));
    }
    static Bitmap load(Context c,Uri uri)throws IOException{
        ContentResolver resolver=c.getContentResolver();
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inJustDecodeBounds=true;
        try(InputStream in=resolver.openInputStream(uri)){BitmapFactory.decodeStream(in,null,options);}
        if(options.outWidth<1||options.outHeight<1)throw new IOException();
        options.inSampleSize=1;
        while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>2200)options.inSampleSize*=2;
        options.inJustDecodeBounds=false;
        Bitmap image;
        try(InputStream in=resolver.openInputStream(uri)){image=BitmapFactory.decodeStream(in,null,options);}
        if(image==null)throw new IOException();
        Matrix rotation=new Matrix();
        try(InputStream in=resolver.openInputStream(uri)){
            ExifInterface exif=new ExifInterface(in);
            if(exif.isFlipped())rotation.postScale(-1,1);
            rotation.postRotate(exif.getRotationDegrees());
        }catch(IOException ignored){}
        return rotation.isIdentity()?image:Bitmap.createBitmap(image,0,0,image.getWidth(),image.getHeight(),rotation,true);
    }
    private static final java.util.Map<String,ByteBuffer> mapped=new java.util.HashMap<>();
    static final int PREP_ORIGINAL=0, PREP_SOFT=1, PREP_BOOST=2;
    static String prepLabel(int mode){
        return mode==PREP_SOFT?"мягкий фон":mode==PREP_BOOST?"усиленный контраст":"исходный фон";
    }
    static String math(Context context,Bitmap target,boolean thicken,boolean small)throws Exception{
        return math(context,target,thicken,small,PREP_ORIGINAL,ignored->{});
    }
    static String math(Context context,Bitmap target,boolean thicken,boolean small,int mode,Consumer<String> notes)throws Exception{
        int w=target.getWidth(),h=target.getHeight();
        int[] pixels=new int[w*h];
        target.getPixels(pixels,0,w,0,0,w,h);
        if(mode!=PREP_ORIGINAL){
            try{
                CropPrep.Result prep=CropPrep.prepare(pixels,w,h,mode==PREP_BOOST);
                byte[] gray=mode==PREP_BOOST?prep.inkBoost:prep.soft;
                // Reuse the ARGB buffer: no extra bitmap or persistent image.
                for(int i=0;i<pixels.length;i++){int v=gray[i]&255;pixels[i]=0xff000000|(v<<16)|(v<<8)|v;}
                notes.accept(String.join(" ",prep.warnings));
            }catch(IllegalArgumentException tooLarge){
                notes.accept("Не удалось подготовить выбранный фон: "+tooLarge.getMessage()+" Использован исходный фрагмент.");
            }
        }
        FormulaEngine.Source source=new FormulaEngine.Source(){
            public int threads(){return Math.max(1,Math.min(small?4:2,Runtime.getRuntime().availableProcessors()));}
            public ByteBuffer model(String name)throws IOException{
                name=(small?"small-":"tiny-")+name;
                if(mapped.containsKey(name))return mapped.get(name).duplicate();
                try(AssetFileDescriptor asset=context.getAssets().openFd("ocr/unimernet-"+name+"-int8.onnx");
                    FileInputStream stream=new FileInputStream(asset.getFileDescriptor())){
                    ByteBuffer view=stream.getChannel().map(FileChannel.MapMode.READ_ONLY,asset.getStartOffset(),asset.getLength());
                    mapped.put(name,view);
                    return view.duplicate();
                }
            }
            public InputStream vocabulary()throws IOException{return context.getAssets().open("ocr/vocab.bin");}
        };
        try{return FormulaEngine.read(source,pixels,w,h,thicken);}
        catch(LinkageError|OutOfMemoryError unavailable){throw new IOException("Не удалось запустить модель",unavailable);}
    }
}


