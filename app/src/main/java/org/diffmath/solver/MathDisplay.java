package org.diffmath.solver;

import android.content.Context;
import android.net.Uri;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;

final class MathDisplay {
    static final String BASE="https://diffmath.invalid/";
    static String html(JSONArray rows,boolean answer){
        String data=rows.toString().replace("<","\\u003c").replace(">","\\u003e").replace("&","\\u0026");
        return "<!doctype html><html lang='ru'><head><meta charset='utf-8'>"+
          "<meta name='viewport' content='width=device-width,initial-scale=1'>"+
          "<meta http-equiv='Content-Security-Policy' content=\"default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; font-src 'self'; base-uri 'none'; form-action 'none'\">"+
          "<link rel='stylesheet' href='katex.min.css'><link rel='stylesheet' href='display.css'></head>"+
          "<body class='"+(answer?"answer":"steps")+"'><main id='sheet'></main>"+
          "<script id='payload' type='application/json'>"+data+"</script>"+
          "<script src='katex.min.js'></script><script src='display.js'></script></body></html>";
    }
    static WebView attach(LinearLayout parent,View fallback,JSONArray rows,boolean answer){
        Context c=parent.getContext();
        WebView web;
        try{web=new WebView(c);}catch(RuntimeException|LinkageError unavailable){return null;}
        web.setVisibility(View.INVISIBLE);
        parent.addView(web,new LinearLayout.LayoutParams(-1,1));
        WebSettings s=web.getSettings();
        s.setBlockNetworkLoads(true);
        s.setAllowContentAccess(false);s.setAllowFileAccess(false);
        s.setDomStorageEnabled(false);s.setJavaScriptEnabled(true);
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView w,String url){return true;}
            @Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){return true;}
            @Override public WebResourceResponse shouldInterceptRequest(WebView w,WebResourceRequest request){
                Uri uri=request.getUrl();String path=uri.getPath();
                if(path!=null&&uri.toString().equals(BASE+path.substring(Math.min(1,path.length())))&&
                   path.matches("/((katex\\.min|display)\\.(js|css)|fonts/KaTeX_[a-zA-Z0-9_-]+\\.woff2)")){
                    String mime=path.endsWith(".js")?"application/javascript":path.endsWith(".css")?"text/css":"font/woff2";
                    try{return new WebResourceResponse(mime,path.endsWith(".woff2")?null:"UTF-8",c.getAssets().open("katex"+path));}
                    catch(IOException ignored){}
                }
                return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
            }
            @Override public boolean onRenderProcessGone(WebView view,RenderProcessGoneDetail detail){
                fallback.setVisibility(View.VISIBLE);parent.removeView(view);view.destroy();return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient(){
            @Override public void onReceivedTitle(WebView w,String title){
                if(!"ready".equals(title))return;
                w.evaluateJavascript("Math.ceil(document.getElementById('sheet').getBoundingClientRect().height*devicePixelRatio)",value->{
                    if(w.getParent()==null)return;
                    try{
                        int height=Integer.parseInt(value);
                        if(height>0&&height<50000){
                            w.getLayoutParams().height=height+6;w.requestLayout();
                            w.setVisibility(View.VISIBLE);
                            fallback.setVisibility(View.GONE);
                        }
                    }catch(NumberFormatException ignored){}
                });
            }
        });
        web.loadDataWithBaseURL(BASE,html(rows,answer),"text/html","UTF-8",null);
        return web;
    }
}
