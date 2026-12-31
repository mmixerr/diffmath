package org.diffmath.solver;
import org.json.JSONArray;
import android.webkit.WebView;
import java.util.ArrayList;
import java.util.regex.*;
import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.io.File;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.text.Editable;
import android.text.TextWatcher;
import java.util.Locale;
import org.diffmath.solver.patch.OcrReview;

public class MainActivity extends Activity {
    static final int C_BG=0xfff5f7fa,C_BLUE=0xff254cb4,C_TEXT=0xff172642,C_MUTED=0xff64748b,C_CARD=0xffffffff,C_LINE=0xffdbe3ef,C_GREEN=0xff137c62;
    static final int CAMERA=1001,GALLERY=1002;
    LinearLayout root, body, resultPanel;
    ScrollView scroll;
    EditText equation, x0, y0, dy0, radius;
    static final ExecutorService worker = Executors.newSingleThreadExecutor();
    static final String OCR_HINT="Выделите одну строку на светлом фоне. Рукопись, дроби и штрихи могут распознаться неверно.";
    EditText[] initial=new EditText[8];
    TextView orderLabel;
    LinearLayout[] extraRows=new LinearLayout[2];
    ArrayList<WebView> displays=new ArrayList<>();
    static class OcrCandidate {
        final String label, raw;
        final OcrReview.Result review;
        OcrCandidate(String label,String raw,boolean math){this.label=label;this.raw=raw;review=math?OcrReview.reviewModel(raw):OcrReview.review(raw);}
    }
    static class PhotoState {
        Task<Bitmap> loading;
        Task<String> recognition;
        Bitmap photo,original,fragment;
        boolean math,usedSmall,usedBold;
        int usedPrep=PhotoInput.PREP_ORIGINAL;
        volatile String prepNote="";
        final ArrayList<OcrCandidate> candidates=new ArrayList<>();
    }
    PhotoState photoState=new PhotoState();
    LinearLayout selection;
    PhotoInput preview;
    CheckBox thicken,compact;
    Spinner prepChoice;
    LinearLayout ocrCandidates;
    String invalidOcrText;
    ImageView comparison;
    Button retry,alternative,alternativePrep;
    static final Pattern ORDER=Pattern.compile("y(['′’]+)|y\\^\\(([1-8])\\)|d\\^?([1-8])y|[″‴⁗²³⁴⁵⁶⁷⁸]");
    int shownOrder=1;
    static final int GRANTS = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    static final Uri capture = CaptureProvider.PHOTO;
    TextView ocrStatus;
    Button confirm, solve;
    boolean pending;
    Task<String> scan;
    Task<Solver.Result> calculation;
    int revision;
    int restoreY=-1;
    boolean hasOutput;
    int dp(float p){return (int)(getResources().getDisplayMetrics().density*p+.5f);}
    GradientDrawable bg(int color,int stroke,int round){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(round));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
    TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setTypeface(Typeface.DEFAULT,bold?Typeface.BOLD:Typeface.NORMAL);t.setLineSpacing(dp(2),1.01f);return t;}
    LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    LinearLayout.LayoutParams lp(int w,int h){return new LinearLayout.LayoutParams(w,h);}
    void add(LinearLayout p,View v,int h){p.addView(v,lp(-1,h));}
    void gap(LinearLayout p,int n){View v=new View(this);add(p,v,dp(n));}
    LinearLayout card(LinearLayout p){LinearLayout c=col();c.setPadding(dp(18),dp(17),dp(18),dp(17));c.setBackground(bg(C_CARD,C_LINE,19));add(p,c,-2);return c;}
    Button btn(String label,boolean primary,Runnable action){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextSize(15);b.setTextColor(primary?Color.WHITE:C_BLUE);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setBackground(bg(primary?C_BLUE:0xffeaf0ff,0,13));b.setPadding(dp(8),0,dp(8),0);b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));b.setOnClickListener(v->action.run());return b;}
    void dual(LinearLayout parent,Button a,Button b){LinearLayout r=row();LinearLayout.LayoutParams aa=new LinearLayout.LayoutParams(0,-2,1),bb=new LinearLayout.LayoutParams(0,-2,1);bb.leftMargin=dp(10);r.addView(a,aa);r.addView(b,bb);add(parent,r,-2);}
    EditText field(String hint,boolean multi){EditText e=new EditText(this);e.setTextColor(C_TEXT);e.setHintTextColor(C_MUTED);e.setTextSize(multi?21:17);e.setHint(hint);e.setPadding(dp(13),dp(10),dp(13),dp(10));e.setBackground(bg(0xfff7f9fd,C_LINE,12));e.setSingleLine(!multi);e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(multi?4096:32)});e.setInputType(multi?android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS:android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);return e;}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().setStatusBarColor(C_BG);getWindow().setNavigationBarColor(Build.VERSION.SDK_INT>=26?C_BG:C_TEXT);
        if(Build.VERSION.SDK_INT>=26)getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        root=col();root.setBackgroundColor(C_BG);
        root.setOnApplyWindowInsetsListener((v,in)->{v.setPadding(in.getSystemWindowInsetLeft(),in.getSystemWindowInsetTop(),in.getSystemWindowInsetRight(),in.getSystemWindowInsetBottom());return in;});
        LinearLayout top=row();top.setPadding(dp(22),dp(14),dp(22),dp(12));ImageView mark=new ImageView(this);mark.setImageResource(R.drawable.ic_app);mark.setBackground(bg(C_BLUE,0,12));mark.setClipToOutline(true);top.addView(mark,lp(dp(47),dp(47)));LinearLayout titles=col();titles.setPadding(dp(12),0,0,0);titles.addView(text("DiffMath",25,C_TEXT,true));titles.addView(text("Решатель дифференциальных уравнений",12,C_MUTED,false));top.addView(titles,new LinearLayout.LayoutParams(0,-2,1));add(root,top,-2);
        scroll=new ScrollView(this);scroll.setFillViewport(false);body=col();body.setPadding(dp(18),dp(8),dp(18),dp(26));scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);
        TextView offline=text("●  Решение и распознавание на устройстве",13,C_GREEN,true);
        add(body,offline,-2);gap(body,12);
        LinearLayout c=card(body);add(c,text("01  Уравнение",19,C_TEXT,true),-2);gap(c,5);
        add(c,text("Порядки 1–8. Для производной пишите y^(3), для степени — y^3. Умножение обозначайте *.",13,C_MUTED,false),-2);gap(c,12);
        dual(c,btn("Камера",false,()->photo()),btn("Из галереи",false,()->gallery()));
        gap(c,6);add(c,text(OCR_HINT,13,C_MUTED,false),-2);
        ocrStatus=text("",14,C_BLUE,true);
        ocrStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(c,ocrStatus,-2);
        comparison=new ImageView(this);
        comparison.setScaleType(ImageView.ScaleType.FIT_CENTER);
        comparison.setContentDescription("Фрагмент для сверки с распознанной формулой");
        comparison.setVisibility(View.GONE);add(c,comparison,dp(100));
        selection=col();add(c,selection,-2);selection.setVisibility(View.GONE);
        retry=btn("Снова выбрать область",false,()->showCrop(photoState.photo));
        retry.setVisibility(View.GONE);add(c,retry,-2);
        alternative=btn("Сравнить с другой моделью",false,()->{
            if(scan!=null||photoState.loading!=null||photoState.fragment==null)return;
            scanFormula(photoState.fragment,!photoState.usedSmall,photoState.usedBold,photoState.usedPrep);
        });
        alternative.setVisibility(View.GONE);add(c,alternative,-2);
        alternativePrep=btn("Сравнить другой фон",false,()->{
            if(scan!=null||photoState.loading!=null||photoState.fragment==null)return;
            scanFormula(photoState.fragment,photoState.usedSmall,photoState.usedBold,(photoState.usedPrep+1)%3);
        });
        alternativePrep.setVisibility(View.GONE);add(c,alternativePrep,-2);
        ocrCandidates=col();ocrCandidates.setVisibility(View.GONE);add(c,ocrCandidates,-2);
        gap(c,12);equation=field("y' = x*y",true);equation.setGravity(Gravity.TOP|Gravity.START);equation.setMinLines(2);equation.setMaxLines(5);equation.setContentDescription("Дифференциальное уравнение");
        add(c,equation,-2);
        gap(c,8);keyRow(c,new String[]{"y'","y''","x","y","=","^"});gap(c,5);keyRow(c,new String[]{"(",")","+","−","*","/"});gap(c,5);keyRow(c,new String[]{"sin(","cos(","exp(","ln(","sqrt(","π"});
        gap(c,5);keyRow(c,new String[]{"y^(3)","y^(4)","y^(5)","y^(6)","y^(7)","y^(8)"});
        confirm=btn("Подтвердить формулу",true,()->{
            if(scan!=null||photoState.loading!=null||selection.getVisibility()==View.VISIBLE){showEditor();return;}
            String edited=equation.getText().toString().trim();
            if(edited.isEmpty()){equation.setError("Введите уравнение");return;}
            if(invalidOcrText!=null&&edited.equals(invalidOcrText.trim())){
                equation.setError("Исправьте неоднозначную запись или выберите проверяемый вариант");
                ocrStatus.setText("Распознанная формула не прошла проверку. Сверьте её с фото и исправьте.");
                return;
            }
            try{Solver.order(edited);}catch(IllegalArgumentException invalid){
                equation.setError(invalid.getMessage());ocrStatus.setText("Формула пока не готова: "+invalid.getMessage());return;
            }
            review(false);
            clearPhoto();
            ocrStatus.setText("Формула подтверждена");
            hideKeyboard();
            scroll.post(()->scroll.smoothScrollTo(0,solve.getTop()-dp(260)));
        });
        add(c,confirm,-2);
        gap(c,13);add(c,text("Попробуйте пример",13,C_MUTED,true),-2);gap(c,7);
        example(c,"Разделение","y'=x*y");
        example(c,"Линейное","y'+2*y=4");
        example(c,"Второй порядок","y''-3*y'+2*y=0");
        example(c,"Численный режим","y'=sin(x*y)+1");
        example(c,"Третий порядок","y^(3)-y'=0");
        example(c,"Четвёртый порядок","y^(4)+y=0");
        gap(body,14);LinearLayout ic=card(body);add(ic,text("02  Начальные условия",19,C_TEXT,true),-2);gap(ic,6);
        orderLabel=text("",14,C_GREEN,true);add(ic,orderLabel,-2);gap(ic,6);
        add(ic,text("Пустые поля — общее решение, если оно доступно. Для численного решения укажите x₀ и все показанные значения в этой точке.",13,C_MUTED,false),-2);gap(ic,10);
        LinearLayout fr=row();x0=mini(fr,"x₀","0");y0=mini(fr,"y₀","1");dy0=mini(fr,"y′₀","0");add(ic,fr,-2);
        initial[0]=y0;initial[1]=dy0;
        for(int j=2;j<8;j++){
            if((j-2)%3==0){extraRows[(j-2)/3]=row();add(ic,extraRows[(j-2)/3],-2);}
            initial[j]=mini(extraRows[(j-2)/3],j==2?"y″₀":"y^("+j+")₀","0");
            if(b!=null)initial[j].setText(b.getString("jet"+j,""));
        }
        gap(ic,11);LinearLayout rr=row();rr.addView(text("Интервал графика ±",14,C_TEXT,true),new LinearLayout.LayoutParams(0,-2,2));radius=field("3",false);radius.setText("3");radius.setContentDescription("Радиус графика");rr.addView(radius,new LinearLayout.LayoutParams(0,dp(46),1));add(ic,rr,-2);gap(body,14);
        solve=btn("Решить уравнение",true,this::runSolve);add(body,solve,-2);gap(body,14);resultPanel=col();add(body,resultPanel,-2);add(resultPanel,text("Решение появится здесь после ввода формулы.",14,C_MUTED,false),-2);
        if(b!=null){equation.setText(b.getString("eq",""));x0.setText(b.getString("x0",""));y0.setText(b.getString("y0",""));dy0.setText(b.getString("d0",""));radius.setText(b.getString("radius","3"));}else equation.setText("y'=x*y");
        equation.setSelection(equation.length());
        updateOrder();
        ArrayList<EditText> fields=new ArrayList<>(java.util.Arrays.asList(initial));
        fields.add(equation);fields.add(x0);fields.add(radius);
        for(EditText field:fields){
            field.addTextChangedListener(new TextWatcher(){
                public void beforeTextChanged(CharSequence s,int start,int count,int after){}
                public void onTextChanged(CharSequence s,int start,int before,int count){}
                public void afterTextChanged(Editable s){
                    if(field==equation)updateOrder();
                    if(field==equation && !pending && scan==null)ocrStatus.setText("");
                    revision++;
                    restoreY=-1;
                    calculation=null;
                    solve.setText(pending?"Проверить формулу":"Решить уравнение");
                    if(hasOutput){clearOutput();hasOutput=false;}
                }
            });
        }
        review(b!=null && b.getBoolean("pending"));
        if(b!=null){
            invalidOcrText=b.getString("invalidOcrText");
            ocrStatus.setText(b.getString("status",""));
            if(getLastNonConfigurationInstance() instanceof PhotoState)photoState=(PhotoState)getLastNonConfigurationInstance();
            if(photoState.loading!=null)resumeLoad(photoState.loading);
            else if(photoState.recognition!=null)resumeScan(photoState.recognition);
            else if(b.getBoolean("cropping")&&photoState.photo!=null)showCrop(photoState.photo);
            else if(b.getBoolean("scanning")||b.getBoolean("cropping"))ocrStatus.setText("Распознавание прервано. Откройте фото снова.");
            else if(b.getBoolean("output")&&!pending){restoreY=b.getInt("scroll");runSolve();}
            else scroll.post(()->scroll.scrollTo(0,b.getInt("scroll")));
            if(photoState.photo!=null&&selection.getVisibility()!=View.VISIBLE&&scan==null){retry.setVisibility(View.VISIBLE);showFragment();}
            if(scan==null&&selection.getVisibility()!=View.VISIBLE)renderCandidates();





        }
    }
    void updateOrder(){
        String s=equation.getText().toString().toLowerCase(Locale.ROOT).replaceAll("\\s+","").replace("⁽","^(").replace("⁾",")");
        String digits="²³⁴⁵⁶⁷⁸";
        for(int i=0;i<digits.length();i++)s=s.replace("d"+digits.charAt(i)+"y","d^"+(i+2)+"y").replace("^("+digits.charAt(i)+")","^("+(i+2)+")");
        s=s.replace("’","'").replace("′","'").replace("″","''").replace("‴","'''").replace("⁗","''''");
        Matcher m=ORDER.matcher(s);
        int n=s.contains("dy/dx")?1:0;
        while(m.find()){
            int k=m.group(1)!=null?m.group(1).length():m.group(2)!=null?Integer.parseInt(m.group(2)):
              m.group(3)!=null?Integer.parseInt(m.group(3)):"″‴⁗".indexOf(m.group())+2;
            if(digits.contains(m.group()))continue;
            n=Math.max(n,k);
        }
        shownOrder=Math.max(1,Math.min(n,8));
        orderLabel.setText(n==0?"Порядок определится по производной":n>8?"Доступны порядки 1–8":"Порядок "+n+"  •  Условий для задачи Коши: "+n);
        for(int j=1;j<8;j++)((View)initial[j].getParent()).setVisibility(j<shownOrder?View.VISIBLE:View.GONE);
        extraRows[0].setVisibility(shownOrder>=3?View.VISIBLE:View.GONE);
        extraRows[1].setVisibility(shownOrder>=6?View.VISIBLE:View.GONE);
    }
    void clearOutput(){
        for(WebView w:displays)if(w.getParent() instanceof ViewGroup){
            ((ViewGroup)w.getParent()).removeView(w);w.destroy();
        }
        displays.clear();resultPanel.removeAllViews();
    }
    @Override protected void onDestroy(){clearOutput();super.onDestroy();}
    void typeset(LinearLayout parent,View fallback,JSONArray rows,boolean answer){
        WebView w=MathDisplay.attach(parent,fallback,rows,answer);
        if(w!=null)displays.add(w);
    }
    void copy(String value){
        ((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("DiffMath",value));
        Toast.makeText(this,"Скопировано",Toast.LENGTH_SHORT).show();
    }
    void review(boolean value){
        pending=value;
        confirm.setVisibility(value?View.VISIBLE:View.GONE);
        solve.setText(value?"Проверить формулу":"Решить уравнение");
    }
    void hideKeyboard(){
        ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(equation.getWindowToken(),0);
    }
    EditText mini(LinearLayout r,String title,String hint){LinearLayout box=col();box.setPadding(0,0,dp(8),0);add(box,text(title,13,C_MUTED,true),-2);gap(box,4);EditText e=field(hint,false);e.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789-+.,"));e.setRawInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL|android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);e.setContentDescription(title);add(box,e,dp(50));r.addView(box,new LinearLayout.LayoutParams(0,-2,1));return e;}
    void keyRow(LinearLayout p,String[] keys){LinearLayout r=row();for(String key:keys){Button b=btn(key,false,()->insert(key.trim()));b.setTextSize(14);b.setPadding(0,0,0,0);LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(0,-2,1);q.setMargins(dp(2),0,dp(2),0);r.addView(b,q);}add(p,r,-2);}
    void insert(String s){equation.requestFocus();int a=Math.max(0,equation.getSelectionStart()),b=Math.max(0,equation.getSelectionEnd());equation.getText().replace(Math.min(a,b),Math.max(a,b),s);}
    void example(LinearLayout c,String label,String eq){TextView t=text(label+"   •   "+eq,14,C_BLUE,true);t.setPadding(dp(10),dp(8),dp(10),dp(8));t.setBackground(bg(0xfff1f5ff,0,8));t.setOnClickListener(v->{review(false);clearPhoto();for(EditText field:initial)field.setText("");equation.setText(eq);if(eq.contains("sin(x*y)")){x0.setText("0");y0.setText("1");}else{x0.setText("");y0.setText("");dy0.setText("");}equation.setSelection(equation.length());});add(c,t,-2);gap(c,5);}
    Double val(EditText e){String s=e.getText().toString().trim().replace(',','.');if(s.isEmpty())return null;double n=Double.parseDouble(s);if(Double.isNaN(n)||Double.isInfinite(n))throw new NumberFormatException();return n;}
    void runSolve(){
        hideKeyboard();
        if(scan!=null||pending||photoState.loading!=null||selection.getVisibility()==View.VISIBLE){showEditor();return;}
        if(calculation!=null)return;
        clearOutput();
        try{Double X=val(x0),Y=val(y0),R=val(radius);
            if((X==null)!=(Y==null))throw new IllegalArgumentException("Для начальных условий заполните оба поля x₀ и y₀.");

            if(R!=null&&(R<.1||R>20))throw new IllegalArgumentException("Интервал графика от 0,1 до 20.");
            String input=equation.getText().toString();
            if(input.trim().isEmpty())throw new IllegalArgumentException("Введите уравнение или выберите пример.");
            solve.setText("Вычисляем…");
            Double[] values=new Double[shownOrder];
            boolean any=X!=null;
            for(int j=0;j<shownOrder;j++){values[j]=val(initial[j]);any|=values[j]!=null;}
            double[] start=any?new double[shownOrder]:null;
            if(any)for(int j=0;j<shownOrder;j++){
                if(values[j]==null||X==null)throw new IllegalArgumentException("Для порядка "+shownOrder+" задайте x₀ и все "+shownOrder+" значений или оставьте поля пустыми.");
                start[j]=values[j];
            }
            calculation=Tasks.call(worker,()->{
                int order=Solver.order(input);
                if(values.length!=order)throw new IllegalArgumentException("Уточните производную. Используйте запись y^("+order+").");
                return Solver.solveHigher(input,X,start,R==null?3:R);
            });

            calculation.addOnCompleteListener(task->{
                if(isDestroyed()||task!=calculation)return;
                calculation=null;
                solve.setText("Решить уравнение");
                if(task.isSuccessful())render(task.getResult());
                else failure(task.getException());
            });
        }catch(IllegalArgumentException e){failure(e);}
    }
    void render(Solver.Result result){
            hasOutput=true;
        LinearLayout ans=card(resultPanel);
        add(ans,text("Ответ",24,C_TEXT,true),-2);gap(ans,4);
        String kind="explicit".equals(result.solutionType)?(result.finalLatex.contains("\\approx")?"Явное решение (приближённые коэффициенты)":"Явное решение"):
            "implicit".equals(result.solutionType)?"Неявное решение":
            "numeric".equals(result.solutionType)?"Численное решение":"Форма решения не определена";
        add(ans,text(kind,16,C_GREEN,true),-2);
        add(ans,text(result.kind,14,C_MUTED,false),-2);gap(ans,12);
        TextView formula=text(result.answer,18,C_BLUE,true);formula.setTextIsSelectable(true);
        formula.setPadding(dp(12),dp(12),dp(12),dp(12));formula.setBackground(bg(0xffecf2ff,0,10));add(ans,formula,-2);
        if(!result.finalLatex.isEmpty()){
            typeset(ans,formula,new JSONArray().put(new JSONArray().put("").put(result.finalLatex)),true);
            gap(ans,8);
            dual(ans,btn("Копировать текст",false,()->copy(result.answer)),btn("Копировать LaTeX",false,()->copy(result.finalLatex)));
            TextView notes=text(result.answer,14,C_TEXT,false);notes.setTextIsSelectable(true);
            notes.setVisibility(View.GONE);gap(ans,6);
            Button more=btn("Ответ в тексте",false,()->notes.setVisibility(notes.getVisibility()==View.GONE?View.VISIBLE:View.GONE));
            add(ans,more,-2);add(ans,notes,-2);
        }else add(ans,btn("Копировать текст",false,()->copy(result.answer)),-2);
        if("implicit".equals(result.solutionType)){
            gap(ans,8);add(ans,text("Ответ задаёт связь x и y. Ограничения и дополнительные ветви смотрите в тексте решения.",14,C_MUTED,false),-2);
        }
        if("numeric".equals(result.solutionType)&&result.points!=null&&result.points.length>0){
            StringBuilder table=new StringBuilder("Значения на расчётной сетке");
            int count=Math.min(5,result.points.length);
            for(int j=0;j<count;j++){
                double[] p=result.points[j*(result.points.length-1)/Math.max(1,count-1)];
                table.append(String.format(Locale.US,"\ny(%.5g) ≈ %.6g",p[0],p[1]));
            }
            gap(ans,10);add(ans,text(table.toString(),15,C_TEXT,false),-2);
        }
        gap(resultPanel,14);LinearLayout st=card(resultPanel);
        add(st,text("Как получили решение",19,C_TEXT,true),-2);gap(st,9);
        LinearLayout plain=col();add(st,plain,-2);
        JSONArray rows=new JSONArray();
        for(int j=0;j<result.steps.size();j++){
            String step=result.steps.get(j);
            String latex=j<result.stepLatex.size()?result.stepLatex.get(j):"";
            rows.put(new JSONArray().put(step).put(latex));
            TextView detail=text((j+1)+". "+step,15,C_TEXT,false);
            detail.setTextIsSelectable(true);add(plain,detail,-2);gap(plain,10);
        }
        typeset(st,plain,rows,false);
            gap(resultPanel,14);LinearLayout gc=card(resultPanel);add(gc,text("График y(x)",19,C_TEXT,true),-2);gap(gc,8);if(result.points!=null&&result.points.length>=2){Graph plot=new Graph(this,result.points);add(gc,plot,dp(255));}gap(gc,8);add(gc,text(result.graphNote,12,C_MUTED,false),-2);
        showOutput();
    }
    void failure(Exception e){
        hasOutput=true;
        LinearLayout fail=card(resultPanel);add(fail,text("Нужно уточнить уравнение",18,0xffa83240,true),-2);gap(fail,7);String m=e instanceof NumberFormatException?"Проверьте числа в начальных условиях и радиус графика.":e instanceof IllegalArgumentException?e.getMessage():"Не удалось вычислить решение. Проверьте запись.";add(fail,text(m==null?"Формула не распознана":m,15,C_TEXT,false),-2);
        showOutput();
    }
    void showOutput(){
        int y=restoreY;
        restoreY=-1;
        scroll.post(()->{
            if(y>=0)scroll.scrollTo(0,y);
            else scroll.smoothScrollTo(0,resultPanel.getTop());
        });
    }
    void showEditor(){
        scroll.post(()->{
            Rect rect=new Rect();
            ocrStatus.getDrawingRect(rect);
            body.offsetDescendantRectToMyCoords(ocrStatus,rect);
            scroll.smoothScrollTo(0,Math.max(0,rect.top-dp(12)));
        });
    }
    void photo(){
        if(scan!=null||photoState.loading!=null){showEditor();return;}
        try{
            File file=new File(getCacheDir(),"photo.jpg");
            if(file.exists()&&!file.delete())throw new IllegalStateException();
            Intent intent=new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            intent.putExtra(MediaStore.EXTRA_OUTPUT,capture);
            intent.setClipData(ClipData.newRawUri("DiffMath",capture));
            intent.addFlags(GRANTS);
            startActivityForResult(intent,CAMERA);
        }catch(RuntimeException e){
            revokeUriPermission(capture,GRANTS);
            ocrStatus.setText("Камера недоступна. Выберите изображение из галереи.");
        }
    }
    void gallery(){
        if(scan!=null||photoState.loading!=null){showEditor();return;}
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
        try{startActivityForResult(intent,GALLERY);}
        catch(RuntimeException e){ocrStatus.setText("Выбор фото недоступен. Введите формулу вручную.");}
    }
    @Override protected void onActivityResult(int request,int code,Intent data){
        super.onActivityResult(request,code,data);
        if(request!=CAMERA&&request!=GALLERY)return;
        boolean own=request==CAMERA;
        File file=new File(getCacheDir(),"photo.jpg");
        if(own)revokeUriPermission(capture,GRANTS);
        if(code!=RESULT_OK){if(own)file.delete();return;}
        Uri source=own?capture:data==null?null:data.getData();
        if(source==null||!"content".equals(source.getScheme())){
            ocrStatus.setText("Не удалось открыть изображение.");
            return;
        }
        Context app=getApplicationContext();
        resumeLoad(Tasks.call(worker,()->{
            try{
                if(own && file.length()==0){
                    Object thumb=data==null?null:data.getParcelableExtra("data");
                    if(thumb instanceof Bitmap)return (Bitmap)thumb;
                    throw new IllegalArgumentException();
                }
                return PhotoInput.load(app,source);
            }finally{if(own)file.delete();}
        }));
    }
    void resumeLoad(Task<Bitmap> task){
        photoState.loading=task;
        ocrStatus.setText("Открываем снимок…");
        task.addOnCompleteListener(t->{
            if(isDestroyed()||isFinishing()||photoState.loading!=t)return;
            photoState.loading=null;
            if(t.isSuccessful()){
                photoState.original=t.getResult();photoState.fragment=null;photoState.candidates.clear();photoState.prepNote="";
                photoState.usedPrep=PhotoInput.PREP_ORIGINAL;showCrop(t.getResult());
            }
            else ocrStatus.setText("Не удалось открыть снимок.");
        });
    }
    void clearPhoto(){
        photoState.original=null;photoState.fragment=null;photoState.candidates.clear();photoState.prepNote="";
        if(!pending)invalidOcrText=null;
        alternative.setVisibility(View.GONE);alternativePrep.setVisibility(View.GONE);
        ocrCandidates.removeAllViews();ocrCandidates.setVisibility(View.GONE);
        comparison.setImageDrawable(null);comparison.setVisibility(View.GONE);
        selection.removeAllViews();selection.setVisibility(View.GONE);
        retry.setVisibility(View.GONE);preview=null;photoState.photo=null;
    }
    void showCrop(Bitmap bitmap){
        if(bitmap==null||scan!=null||photoState.loading!=null)return;
        selection.removeAllViews();
        alternative.setVisibility(View.GONE);alternativePrep.setVisibility(View.GONE);
        ocrCandidates.setVisibility(View.GONE);
        comparison.setVisibility(View.GONE);retry.setVisibility(View.GONE);
        if(photoState.original==null)photoState.original=bitmap;
        photoState.photo=bitmap;selection.setVisibility(View.VISIBLE);
        ocrStatus.setText("Обведите одну формулу пальцем по диагонали. Без выделения используется весь снимок.");
        preview=new PhotoInput(this,bitmap);
        add(selection,preview,dp(244));gap(selection,6);
        LinearLayout turn=row();
        for(int angle:new int[]{-5,5,90}){
            Button b=btn((angle>0?"+":"")+angle+"°",false,()->turnPhoto(angle));
            LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(0,-2,1);q.setMargins(dp(2),0,dp(2),0);turn.addView(b,q);
        }
        add(selection,turn,-2);gap(selection,6);
        dual(selection,btn("Обрезать",false,()->showCrop(preview.crop())),btn("Сбросить",false,()->showCrop(photoState.original)));
        android.app.ActivityManager am=(android.app.ActivityManager)getSystemService(ACTIVITY_SERVICE);
        android.app.ActivityManager.MemoryInfo info=new android.app.ActivityManager.MemoryInfo();
        am.getMemoryInfo(info);
        boolean low=am.isLowRamDevice()||info.totalMem<5L*1024*1024*1024||info.availMem<1200L*1024*1024;
        compact=new CheckBox(this);compact.setTextColor(C_TEXT);
        compact.setChecked(photoState.fragment==null?low:!photoState.usedSmall);
        compact.setText("Экономить память (T вместо S)");
        add(selection,compact,-2);
        thicken=new CheckBox(this);
        thicken.setChecked(photoState.fragment!=null&&photoState.usedBold);
        thicken.setText("Утолщить штрихи (может слить знаки)");thicken.setTextColor(C_TEXT);add(selection,thicken,-2);
        gap(selection,6);add(selection,text("Обработка фона — для формульных моделей S/T",13,C_MUTED,true),-2);
        prepChoice=new Spinner(this);prepChoice.setContentDescription("Вариант обработки фона");
        ArrayAdapter<String> variants=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,
            new String[]{"Исходный фон","Мягкое выравнивание","Усиленный контраст"});
        variants.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        prepChoice.setAdapter(variants);prepChoice.setSelection(photoState.usedPrep);
        add(selection,prepChoice,dp(48));
        dual(selection,btn("Формула",true,()->startScan(true)),btn("Печатный текст",false,()->startScan(false)));
        gap(selection,6);add(selection,btn("Отмена",false,()->{clearPhoto();ocrStatus.setText("");}),-2);
        showEditor();
    }
    void turnPhoto(int angle){
        if(preview==null)return;
        Bitmap image=preview.bitmap;
        int w=image.getWidth(),h=image.getHeight();
        Bitmap turned=Bitmap.createBitmap(angle==90?h:w,angle==90?w:h,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(turned);canvas.drawColor(Color.WHITE);
        canvas.translate(turned.getWidth()/2f,turned.getHeight()/2f);
        canvas.rotate(angle);
        canvas.drawBitmap(image,-w/2f,-h/2f,new Paint(Paint.FILTER_BITMAP_FLAG));
        showCrop(turned);
    }
    void showFragment(){
        if(photoState.fragment==null)return;
        if(photoState.math){
            alternative.setText(photoState.usedSmall?"Сравнить с моделью T":"Сравнить с моделью S");
            alternative.setVisibility(View.VISIBLE);
            alternativePrep.setText("Сравнить: "+PhotoInput.prepLabel((photoState.usedPrep+1)%3));
            alternativePrep.setVisibility(View.VISIBLE);
        }
        comparison.setImageBitmap(photoState.fragment);
        comparison.setVisibility(View.VISIBLE);
    }
    void scanFormula(Bitmap image,boolean small,boolean bold,int prep){
        Context app=getApplicationContext();
        alternative.setVisibility(View.GONE);alternativePrep.setVisibility(View.GONE);retry.setVisibility(View.GONE);
        photoState.usedSmall=small;photoState.usedBold=bold;photoState.usedPrep=prep;photoState.prepNote="";
        PhotoState state=photoState;
        resumeScan(Tasks.call(worker,()->PhotoInput.math(app,image,bold,small,prep,note->state.prepNote=note)));
    }
    void startScan(boolean math){
        if(preview==null||scan!=null||photoState.loading!=null)return;
        Bitmap image=preview.crop();
        photoState.math=math;photoState.fragment=image;photoState.candidates.clear();photoState.prepNote="";
        ocrCandidates.setVisibility(View.GONE);
        selection.setVisibility(View.GONE);selection.removeAllViews();preview=null;
        if(math){
            boolean bold=thicken.isChecked();
            boolean small=!compact.isChecked();
            int prep=prepChoice==null?PhotoInput.PREP_ORIGINAL:prepChoice.getSelectedItemPosition();
            scanFormula(image,small,bold,prep);
        }else{
            try{
                TextRecognizer client=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
                try{
                    resumeScan(client.process(InputImage.fromBitmap(image,0)).addOnCompleteListener(t->client.close())
                      .onSuccessTask(t->Tasks.forResult(t.getText().trim().replaceAll("\\s+"," "))));
                }catch(RuntimeException e){client.close();throw e;}
            }catch(RuntimeException e){resumeScan(Tasks.forException(e));}
        }
    }
    @Override public Object onRetainNonConfigurationInstance(){return photoState;}









    void chooseCandidate(OcrCandidate c){
        if(!c.review.valid||scan!=null)return;
        review(true);invalidOcrText=null;
        equation.setText(c.review.canonical);equation.setSelection(equation.length());
        ocrStatus.setText("Выбран вариант "+c.label+". Сверьте со снимком и подтвердите формулу.");
    }
    void renderCandidates(){
        ocrCandidates.removeAllViews();
        if(photoState.candidates.isEmpty()){ocrCandidates.setVisibility(View.GONE);return;}
        ocrCandidates.setVisibility(View.VISIBLE);
        gap(ocrCandidates,8);
        add(ocrCandidates,text("Сравнение распознаваний",16,C_TEXT,true),-2);
        int n=photoState.candidates.size();
        if(n>1){
            OcrCandidate a=photoState.candidates.get(n-2),b=photoState.candidates.get(n-1);
            OcrReview.Comparison compare=OcrReview.compareReviewed(a.review,b.review);
            add(ocrCandidates,text(compare.message,13,compare.agreement?C_GREEN:C_MUTED,false),-2);
        }
        for(OcrCandidate c:photoState.candidates){
            gap(ocrCandidates,8);
            LinearLayout panel=col();panel.setPadding(dp(10),dp(10),dp(10),dp(10));panel.setBackground(bg(0xfff8faff,C_LINE,12));
            add(panel,text(c.label,14,C_TEXT,true),-2);
            TextView raw=text("Как прочитано: "+c.raw,13,C_MUTED,false);raw.setTextIsSelectable(true);add(panel,raw,-2);
            if(c.review.valid){
                TextView candidate=text(c.review.canonical,18,C_BLUE,true);candidate.setTextIsSelectable(true);add(panel,candidate,-2);
                for(String warning:c.review.notes)add(panel,text("• "+warning,12,C_MUTED,false),-2);
                gap(panel,5);add(panel,btn("Выбрать вариант",false,()->chooseCandidate(c)),-2);
            }else add(panel,text(c.review.error,13,0xffa83240,false),-2);
            add(ocrCandidates,panel,-2);
        }
    }
    void resumeScan(Task<String> task){
        scan=task;
        photoState.recognition=task;
        int original=revision;
        ocrStatus.setText(photoState.math?"UniMERNet-"+(photoState.usedSmall?"S":"T")+" читает формулу на устройстве…":"ML Kit читает печатный текст…");
        showEditor();
        task.addOnCompleteListener(done->{
            if(isDestroyed()||isFinishing())return;
            scan=null;
            photoState.recognition=null;
            if(photoState.photo!=null){retry.setVisibility(View.VISIBLE);showFragment();}
            if(!done.isSuccessful())ocrStatus.setText("Не удалось распознать. Попробуйте другую модель, выделите строку точнее или выберите печатный текст.");
            else if(done.getResult().isEmpty())ocrStatus.setText("Текст не найден. Снимите одну строку при хорошем освещении.");
            else if(done.getResult().length()>4096)ocrStatus.setText("Слишком много текста. Выберите фото одной строки.");
            else{
                String raw=done.getResult();
                String label=photoState.math?(photoState.usedSmall?"S":"T")+" · "+PhotoInput.prepLabel(photoState.usedPrep)+(photoState.usedBold?" · утолщение":""):"ML Kit · печатный текст";
                OcrCandidate candidate=new OcrCandidate(label,raw,photoState.math);
                boolean first=photoState.candidates.isEmpty();
                boolean editedWhileWorking=revision!=original;
                if(photoState.candidates.size()>=3)photoState.candidates.remove(0);
                photoState.candidates.add(candidate);
                // The first pass proposes an editable string. Further passes never overwrite
                // it, and an edit made while the worker was running is also left intact.
                review(true);
                if(first&&!editedWhileWorking){
                    invalidOcrText=candidate.review.valid?null:raw;
                    equation.setText(candidate.review.valid?candidate.review.canonical:raw);
                    equation.setSelection(equation.length());
                }
                renderCandidates();
                String msg=!first||editedWhileWorking?"Сравните варианты, выберите нужный или исправьте текущую формулу. Ввод не заменён.":
                    candidate.review.valid?"Сверьте штрихи, дроби и степени. Подтвердите выбранную формулу.":
                    "Неоднозначная запись: "+candidate.review.error+" Исправьте вручную или выберите другой результат.";
                if(!photoState.prepNote.isEmpty())msg+=" "+photoState.prepNote;
                ocrStatus.setText(msg);
            }
            showEditor();
        });
    }
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);
        b.putString("eq",equation.getText().toString());
        b.putString("x0",x0.getText().toString());
        b.putString("y0",y0.getText().toString());
        b.putString("d0",dy0.getText().toString());
        for(int j=2;j<8;j++)b.putString("jet"+j,initial[j].getText().toString());
        b.putBoolean("cropping",selection.getVisibility()==View.VISIBLE||photoState.loading!=null);
        b.putString("radius",radius.getText().toString());
        b.putBoolean("pending",pending);
        b.putString("invalidOcrText",invalidOcrText);
        b.putBoolean("scanning",scan!=null);
        b.putBoolean("output",hasOutput||calculation!=null);
        b.putString("status",ocrStatus.getText().toString());
        b.putInt("scroll",scroll.getScrollY());
    }
    final class Graph extends View{
        final Path path=new Path(); final double[][] points; final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Graph(Context c,double[][] p){super(c);points=p;setBackground(bg(0xfff8faff,C_LINE,10));setContentDescription("Численный график решения y от x");}
        @Override public void onDraw(Canvas canvas){super.onDraw(canvas);float l=dp(58),t=dp(22),r=getWidth()-dp(28),b=getHeight()-dp(33);
            if(points.length<2){paint.setColor(C_MUTED);paint.setTextSize(dp(14));canvas.drawText("Нет устойчивого численного отрезка",dp(8),dp(40),paint);return;}
            double xmin=points[0][0],xmax=points[points.length-1][0],ymin=points[0][1],ymax=ymin;
            for(double[] p:points){ymin=Math.min(ymin,p[1]);ymax=Math.max(ymax,p[1]);}
            if(xmax==xmin)xmax++;if(ymax==ymin){ymax+=1;ymin-=1;}double margin=(ymax-ymin)*.05;ymin-=margin;ymax+=margin;
            paint.setTextSize(dp(10));paint.setStrokeWidth(dp(1));
            for(int j=0;j<=4;j++){float yy=t+(b-t)*j/4;paint.setColor(C_LINE);canvas.drawLine(l,yy,r,yy,paint);paint.setColor(C_MUTED);String label=axis(ymax-(ymax-ymin)*j/4);canvas.drawText(label,dp(4),yy+dp(3),paint);
                float xx=l+(r-l)*j/4;paint.setColor(C_LINE);canvas.drawLine(xx,t,xx,b,paint);paint.setColor(C_MUTED);if(j%2==0||r-l>dp(220)){
                    String value=axis(xmin+(xmax-xmin)*j/4);
                    canvas.drawText(value,xx-paint.measureText(value)/2,b+dp(15),paint);
                }}
            paint.setStrokeWidth(dp(1.4f));paint.setColor(0xffa6b1c6);if(xmin<=0&&xmax>=0){float xx=l+(float)((0-xmin)/(xmax-xmin))*(r-l);canvas.drawLine(xx,t,xx,b,paint);}if(ymin<=0&&ymax>=0){float yy=b-(float)((0-ymin)/(ymax-ymin))*(b-t);canvas.drawLine(l,yy,r,yy,paint);}
            path.rewind();float prev=0;boolean first=true;for(double[] p:points){float xx=l+(float)((p[0]-xmin)/(xmax-xmin))*(r-l),yy=b-(float)((p[1]-ymin)/(ymax-ymin))*(b-t);if(first||Math.abs(yy-prev)>(b-t)*0.55)path.moveTo(xx,yy);else path.lineTo(xx,yy);prev=yy;first=false;}
            canvas.save();canvas.clipRect(l,t,r,b);paint.setStyle(Paint.Style.STROKE);paint.setColor(C_BLUE);paint.setStrokeWidth(dp(2.5f));paint.setStrokeJoin(Paint.Join.ROUND);canvas.drawPath(path,paint);paint.setStyle(Paint.Style.FILL);canvas.restore();paint.setColor(C_TEXT);canvas.drawText("y",dp(12),dp(14),paint);canvas.drawText("x",r-dp(5),b+dp(27),paint);
        }
        String axis(double v){if(Math.abs(v)<1e-10)return "0";return String.format(Locale.US,Math.abs(v)>9999||Math.abs(v)<.001?"%.1e":"%.2f",v);}
    }
}


