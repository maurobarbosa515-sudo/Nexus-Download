package com.nexus.download;

import android.annotation.SuppressLint;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.webkit.*;
import android.widget.Toast;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private WebView web;
    private String pending="";
    private boolean pageReady=false;
    @Override @SuppressLint("SetJavaScriptEnabled") public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        getWindow().setStatusBarColor(0xff09090d);getWindow().setNavigationBarColor(0xff09090d);
        web=new WebView(this);web.setBackgroundColor(0xff09090d);
        WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setBlockNetworkLoads(true);s.setJavaScriptCanOpenWindowsAutomatically(false);s.setSupportMultipleWindows(false);s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}
            @Override public void onPageFinished(WebView v,String url){pageReady=true;deliverShared();}
        });
        web.addJavascriptInterface(new Bridge(),"NexusNative");
        setContentView(web);
        if(Build.VERSION.SDK_INT>=30){web.setOnApplyWindowInsetsListener((v,insets)->{boolean shown=insets.isVisible(WindowInsets.Type.ime());if(pageReady&&web!=null)web.evaluateJavascript("window.nexusKeyboard&&window.nexusKeyboard("+shown+")",null);return v.onApplyWindowInsets(insets);});}
        accept(getIntent());web.loadUrl("file:///android_asset/index.html");
    }
    private void accept(Intent i){if(i!=null&&Intent.ACTION_SEND.equals(i.getAction())){String t=i.getStringExtra(Intent.EXTRA_TEXT);if(t!=null)pending=t.substring(0,Math.min(2048,t.length()));}}
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);accept(i);deliverShared();}
    private void deliverShared(){if(web!=null&&pageReady&&!pending.isEmpty()){String p=pending;pending="";web.evaluateJavascript("window.receiveText("+JSONObject.quote(p)+")",null);}}
    private void notifyUser(String t){Toast.makeText(this,t,Toast.LENGTH_SHORT).show();}
    private final class Bridge {
        @JavascriptInterface public String status(){return Engine.I.snapshot();}
        @JavascriptInterface public String results(){return Engine.I.results;}
        @JavascriptInterface public String files(){return Engine.I.history(MainActivity.this).toString();}
        @JavascriptInterface public boolean search(String q){runOnUiThread(()->{if(web!=null)((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(web.getWindowToken(),0);});return Engine.I.search(MainActivity.this,q);}
        @JavascriptInterface public boolean start(String url,String fmt,String q,String title,String id,boolean authorized){return Engine.I.start(MainActivity.this,url,fmt,q,title,id,authorized);}
        @JavascriptInterface public boolean cancel(){return Engine.I.cancel();}
        @JavascriptInterface public void paste(){runOnUiThread(()->{try{android.content.ClipboardManager m=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(m.hasPrimaryClip()){CharSequence v=m.getPrimaryClip().getItemAt(0).coerceToText(MainActivity.this);web.evaluateJavascript("window.receiveText("+JSONObject.quote(v.toString().substring(0,Math.min(2048,v.length())))+")",null);}else notifyUser("Área de transferência vazia.");}catch(Exception e){notifyUser("Não foi possível colar.");}});}
        @JavascriptInterface public void open(String uri,boolean share){runOnUiThread(()->{JSONObject f=Engine.I.file(MainActivity.this,uri);if(f==null)return;try{String type=Engine.mime(f.optString("format",f.optBoolean("audio")?"MP3":"MP4"));Intent i=new Intent(share?Intent.ACTION_SEND:Intent.ACTION_VIEW);if(share){i.setType(type);i.putExtra(Intent.EXTRA_STREAM,Uri.parse(uri));}else i.setDataAndType(Uri.parse(uri),type);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(share?Intent.createChooser(i,"Compartilhar"):i);}catch(Exception e){notifyUser("Arquivo indisponível ou sem aplicativo compatível.");}});}
        @JavascriptInterface public void remove(String uri){runOnUiThread(()->{if(Engine.I.file(MainActivity.this,uri)==null)return;new AlertDialog.Builder(MainActivity.this).setTitle("Excluir arquivo?").setMessage("O arquivo será removido do dispositivo.").setNegativeButton("Cancelar",null).setPositiveButton("Excluir",(d,w)->{if(!Engine.I.delete(MainActivity.this,uri))notifyUser("Não foi possível excluir.");}).show();});}
    }
    @Override public void onBackPressed(){if(web==null){super.onBackPressed();return;}web.evaluateJavascript("window.nexusBack&&window.nexusBack()",v->{if(!"true".equals(v))super.onBackPressed();});}
    @Override protected void onDestroy(){if(web!=null){web.removeJavascriptInterface("NexusNative");web.destroy();web=null;}super.onDestroy();}
}
