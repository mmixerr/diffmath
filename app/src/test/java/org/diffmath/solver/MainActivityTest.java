package org.diffmath.solver;

import android.content.Intent;
import android.net.Uri;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import com.google.android.gms.tasks.Tasks;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
@LooperMode(LooperMode.Mode.PAUSED)
public class MainActivityTest {
    private static String contents(View view) {
        if(view instanceof TextView)return ((TextView)view).getText().toString();
        StringBuilder text=new StringBuilder();
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)text.append(contents(group.getChildAt(i)));
        }
        return text.toString();
    }
    private void idle(){shadowOf(Looper.getMainLooper()).idle();}
    @Test public void solveAndEdit() throws Exception {
        try(var controller=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=controller.get();
            a.solve.performClick();
            MainActivity.worker.submit(()->{}).get(10,TimeUnit.SECONDS);
            idle();
            String output=contents(a.resultPanel);
            assertTrue(output,output.contains("Как получили решение"));
            assertTrue(output.contains("График"));
            controller.recreate();
            a=controller.get();
            MainActivity.worker.submit(()->{}).get(10,TimeUnit.SECONDS);
            idle();
            assertEquals(output,contents(a.resultPanel));
            a.x0.setText("0");
            assertEquals("",contents(a.resultPanel));
            a.solve.performClick();
            assertTrue(contents(a.resultPanel).contains("оба поля"));
        }
    }
    @Test public void reviewSurvivesRecreation(){
        try(var controller=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=controller.get();
            a.resumeScan(Tasks.forResult("y = 1"));
            idle();
            assertEquals("y = 1",a.equation.getText().toString());
            a.equation.setText("y' = 1");
            controller.recreate();
            a=controller.get();
            assertTrue(a.pending);
            a.solve.performClick();
            assertNull(a.calculation);
            assertEquals("y' = 1",a.equation.getText().toString());
            a.confirm.performClick();
            assertFalse(a.pending);
        }
    }
    @Test public void numericalGraphAndEmptyScan() throws Exception {
        try(var controller=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=controller.get();
            a.equation.setText("y'=sin(x*y)+1");
            a.x0.setText("0");
            a.y0.setText("1,5");
            a.solve.performClick();
            MainActivity.worker.submit(()->{}).get(10,TimeUnit.SECONDS);
            idle();
            ViewGroup panel=(ViewGroup)a.resultPanel.getChildAt(a.resultPanel.getChildCount()-1);
            View graph=panel.getChildAt(2);
            assertTrue(contents(panel),graph instanceof MainActivity.Graph);
            graph.layout(0,0,320,255);
            graph.draw(new android.graphics.Canvas(android.graphics.Bitmap.createBitmap(320,255,android.graphics.Bitmap.Config.ARGB_8888)));
            a.resumeScan(Tasks.forResult(""));
            idle();
            assertFalse(a.pending);
            assertEquals("y'=sin(x*y)+1",a.equation.getText().toString());
        }
    }
    @Test public void photoAndGallery() throws Exception {
        try(var controller=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=controller.get();
            a.photo();
            Intent capture=shadowOf(a).getNextStartedActivity();
            assertEquals(MediaStore.ACTION_IMAGE_CAPTURE,capture.getAction());
            assertEquals(CaptureProvider.PHOTO,capture.getParcelableExtra(MediaStore.EXTRA_OUTPUT));
            assertEquals(MainActivity.GRANTS,capture.getFlags()&MainActivity.GRANTS);
            a.gallery();
            Intent picker=shadowOf(a).getNextStartedActivity();
            assertEquals(Intent.ACTION_OPEN_DOCUMENT,picker.getAction());
            assertEquals("image/*",picker.getType());
            CaptureProvider provider=Robolectric.setupContentProvider(CaptureProvider.class);
            try(var file=provider.openFile(CaptureProvider.PHOTO,"w")){assertNotNull(file);}
            a.onActivityResult(MainActivity.CAMERA,MainActivity.RESULT_CANCELED,null);
            assertFalse(new java.io.File(a.getCacheDir(),"photo.jpg").exists());
            for(String suffix:new String[]{"?q=1","/extra","/../secret","#fragment"}){
                Uri wrong=Uri.parse(CaptureProvider.PHOTO+suffix);
                assertThrows(IllegalArgumentException.class,()->provider.openFile(wrong,"r"));
                assertThrows(IllegalArgumentException.class,()->provider.query(wrong,null,null,null,null));
            }
        }
    }
    @Test public void higherOrderFieldsAndTypesetting() throws Exception {
        try(var controller=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=controller.get();
            a.equation.setText("y^(4)+y=0");
            assertEquals(4,a.shownOrder);
            a.x0.setText("0");
            for(int j=0;j<4;j++)a.initial[j].setText(j==0?"1":"0");
            controller.recreate();
            a=controller.get();
            assertEquals("0",a.initial[3].getText().toString());
            a.solve.performClick();
            MainActivity.worker.submit(()->{}).get(10,TimeUnit.SECONDS);
            idle();
            String panel=contents(a.resultPanel);
            assertTrue(panel,panel.contains("Явное решение"));
            assertTrue(panel,panel.contains("Копировать LaTeX"));
            assertEquals(2,a.displays.size());
            assertTrue(a.displays.get(0).getSettings().getBlockNetworkLoads());
            assertFalse(a.displays.get(0).getSettings().getAllowFileAccess());
            a.equation.setText("d⁸y/dx⁸=0");
            assertEquals(8,a.shownOrder);
            a.solve.performClick();
            assertTrue(contents(a.resultPanel).contains("все 8"));
            a.equation.setText("y'=y^3");
            assertEquals(1,a.shownOrder);
            assertEquals(View.GONE,a.extraRows[0].getVisibility());
        }
    }
    @Test public void formulaPhotoReview() throws Exception {
        try(var controller=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=controller.get();
            android.graphics.Bitmap image=android.graphics.Bitmap.createBitmap(640,320,android.graphics.Bitmap.Config.ARGB_8888);
            a.resumeLoad(Tasks.forResult(image));
            idle();
            assertNotNull(a.preview);
            a.preview.layout(0,0,320,160);
            a.preview.draw(new android.graphics.Canvas(android.graphics.Bitmap.createBitmap(320,160,android.graphics.Bitmap.Config.ARGB_8888)));
            a.preview.onTouchEvent(android.view.MotionEvent.obtain(0,0,0,60,30,0));
            a.preview.onTouchEvent(android.view.MotionEvent.obtain(0,10,1,260,130,0));
            assertEquals(400,a.preview.crop().getWidth());
            a.turnPhoto(90);
            assertEquals(320,a.preview.bitmap.getWidth());
            assertEquals(640,a.preview.bitmap.getHeight());
            a.clearPhoto();
            a.photoState.math=true;
            a.resumeScan(Tasks.forResult("\\frac {d^{3} y}{d x^{3}}=\\frac{x^{2}}{2}"));
            idle();
            assertEquals(org.diffmath.solver.patch.OcrReview.review("\\frac {d^{3} y}{d x^{3}}=\\frac{x^{2}}{2}").canonical,a.equation.getText().toString());
            assertEquals(3,Solver.order(a.equation.getText().toString()));
            assertTrue(a.pending);
            a.solve.performClick();assertNull(a.calculation);
            a.confirm.performClick();assertEquals(3,a.shownOrder);
        }
    }
    @Test public void bothOfflineProfiles()throws Exception{
        try(var controller=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=controller.get();
            for(String profile:new String[]{"small","tiny"}){
                for(String part:new String[]{"encoder","decoder"}){
                    String name="ocr/unimernet-"+profile+"-"+part+"-int8.onnx";
                    try(java.io.InputStream stream=a.getAssets().open(name)){
                        assertTrue(stream.read()>=0);
                    }
                }
                a.photoState.math=true;
                a.photoState.usedSmall=profile.equals("small");
                a.photoState.photo=a.photoState.fragment=android.graphics.Bitmap.createBitmap(200,100,android.graphics.Bitmap.Config.ARGB_8888);
                a.resumeScan(Tasks.forResult("y^{(8)}=0"));idle();
                assertEquals(8,a.shownOrder);
                assertTrue(a.pending);
                assertEquals(View.VISIBLE,a.alternative.getVisibility());
                a.confirm.performClick();
                a.solve.performClick();
                MainActivity.worker.submit(()->{}).get(10,TimeUnit.SECONDS);idle();
                assertTrue(contents(a.resultPanel).contains("Копировать LaTeX"));
            }
        }
    }
    @Test public void ocrComparisonDoesNotOverwrite(){
        try(var controller=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=controller.get();
            a.photoState.math=true;a.photoState.usedSmall=true;
            a.photoState.photo=a.photoState.fragment=android.graphics.Bitmap.createBitmap(200,100,android.graphics.Bitmap.Config.ARGB_8888);
            a.resumeScan(Tasks.forResult("y'=x*y"));idle();
            String first=a.equation.getText().toString();
            assertEquals("y'=(x*y)",first);
            a.photoState.usedSmall=false;
            a.resumeScan(Tasks.forResult("y''=x*y"));idle();
            assertTrue(a.pending);
            assertEquals(first,a.equation.getText().toString());
            assertEquals(2,a.photoState.candidates.size());
            assertTrue(contents(a.ocrCandidates).contains("различаются"));
            a.solve.performClick();assertNull(a.calculation);
            a.chooseCandidate(a.photoState.candidates.get(1));
            assertEquals(2,a.shownOrder);
            a.confirm.performClick();
            assertFalse(a.pending);
        }
    }
    @Test public void invalidOcrMustBeEditedEvenAfterRotation(){
        try(var controller=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=controller.get();
            a.photoState.math=true;
            a.resumeScan(Tasks.forResult("\\frac{dy}{dx^2}=1"));idle();
            assertTrue(a.pending);
            assertNotNull(a.invalidOcrText);
            a.confirm.performClick();assertTrue(a.pending);
            controller.recreate();a=controller.get();
            assertTrue(a.pending);assertNotNull(a.invalidOcrText);
            a.confirm.performClick();assertTrue(a.pending);
            a.equation.setText("y'=1");a.confirm.performClick();
            assertFalse(a.pending);
        }
    }
    @Test public void reviewDerivativeAndPowerAreDistinct(){
        try(var controller=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=controller.get();a.photoState.math=true;
            a.resumeScan(Tasks.forResult("y^{(3)}=y^3"));idle();
            assertTrue(a.pending);assertEquals(3,a.shownOrder);
            assertTrue(contents(a.ocrCandidates).contains("Если это степень"));
            assertEquals(3,Solver.order(a.equation.getText().toString()));
            a.confirm.performClick();assertFalse(a.pending);
        }
    }
    @Test public void ambiguousPrimeDigitsCannotBeConfirmedWithoutEdit(){
        try(var controller=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=controller.get();a.photoState.math=true;
            String raw="y ^ { 1 1 } + y ^ { \\prime }=0";
            a.resumeScan(Tasks.forResult(raw));idle();
            assertTrue(a.pending);assertNotNull(a.invalidOcrText);
            assertEquals(raw,a.equation.getText().toString());
            a.confirm.performClick();assertTrue(a.pending);
            a.solve.performClick();assertNull(a.calculation);
            controller.recreate();a=controller.get();
            a.confirm.performClick();assertTrue(a.pending);
            a.equation.setText("y''+y'=0");a.confirm.performClick();
            assertFalse(a.pending);assertEquals(2,a.shownOrder);
        }
    }
    @Test public void parserSafety(){
        assertEquals("y''=y^2",MathInput.convert("y^{\\prime\\prime}=y^{2}"));
        assertEquals("y'=sqrt(((x)/(2)))",MathInput.convert("y'=\\sqrt{\\frac{x}{2}}"));
        assertEquals("y^(4)=0",MathInput.convert("y^{(4)}=0"));
        for(String bad:new String[]{"\\href{evil}{x}","y'=\\frac{x}","\\frac{d^2y}{dx^3}","<script>alert(1)</script>"})
            assertThrows(IllegalArgumentException.class,()->MathInput.convert(bad));
        assertFalse(MathDisplay.html(new org.json.JSONArray().put("</script><img src=x>"),false).contains("<img"));
    }
}



