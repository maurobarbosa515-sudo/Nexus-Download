package com.nexus.download;
import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import org.json.*;

public class MainActivity extends Activity {
    private final int BG=0xff10121c, PANEL=0xff1b1e30, TXT=0xfff6f4ff, MUTED=0xffb4b7ca, ACC=0xffa799ff;
    private LinearLayout root, content, nav; private EditText link; private TextView activityStatus; private ProgressBar bar;
    private boolean audio=true, audioFilter=true, allowed=false; private String draft="", quality="1080"; private int screen=0; private String lastHistory="";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable(){public void run(){ refresh(); handler.postDelayed(this,500); }};
    @Override public void onCreate(Bundle b){super.onCreate(b); if(b!=null){draft=b.getString("draft","");screen=b.getInt("screen",0);audio=b.getBoolean("audio",true);quality=b.getString("quality","1080");allowed=b.getBoolean("allowed",false);} acceptShare(getIntent()); render(); }
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);acceptShare(i);render();}
    private void acceptShare(Intent i){if(Intent.ACTION_SEND.equals(i.getAction())){String s=i.getStringExtra(Intent.EXTRA_TEXT);if(s!=null){draft=s.trim();screen=0;}}}
    @Override protected void onSaveInstanceState(Bundle b){saveDraft(); b.putString("draft",draft);b.putInt("screen",screen);b.putBoolean("audio",audio);b.putBoolean("allowed",allowed);b.putString("quality",quality);super.onSaveInstanceState(b);}
    @Override protected void onStart(){super.onStart();handler.post(tick);}
    @Override protected void onStop(){handler.removeCallbacks(tick);super.onStop();}
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable bg(int c,int r){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(r));return d;}
    private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private void gap(LinearLayout l,int n){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(n)));}
    private TextView action(String s,boolean active,Runnable fn){TextView t=text(s,14,active?BG:TXT,true);t.setGravity(Gravity.CENTER);t.setPadding(dp(12),dp(13),dp(12),dp(13));t.setMinimumHeight(dp(48));t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x337777ff),bg(active?ACC:PANEL,16),null));t.setOnClickListener(v->fn.run());return t;}
    private void weight(LinearLayout r,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(3),0,dp(3),0);r.addView(v,p);}
    private LinearLayout card(){LinearLayout c=column();c.setPadding(dp(18),dp(18),dp(18),dp(18));c.setBackground(bg(PANEL,24));return c;}
    private void saveDraft(){if(link!=null)draft=link.getText().toString();}
    private void go(int s){saveDraft();if(link!=null)((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(link.getWindowToken(),0);screen=s;render();}
    private void render(){link=null;activityStatus=null;bar=null;root=column();root.setBackgroundColor(BG);root.setPadding(dp(16),dp(14),dp(16),dp(8));setContentView(root);
        LinearLayout header=row();ImageView logo=new ImageView(this);logo.setImageResource(com.nexus.download.R.drawable.logo);header.addView(logo,new LinearLayout.LayoutParams(dp(46),dp(46)));LinearLayout name=column();name.setPadding(dp(12),0,0,0);name.addView(text("NEXUS",21,TXT,true));name.addView(text("D O W N L O A D   /   1.0.5",10,MUTED,false));header.addView(name);root.addView(header);gap(root,16);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);content=column();content.setPadding(dp(3),0,dp(3),dp(12));scroll.addView(content);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        if(screen==0)home();else if(screen==1)jobs();else files();
        nav=row();String[] labels={"Início","Atividade","Arquivos"};for(int i=0;i<3;i++){final int j=i;weight(nav,action(labels[i],screen==i,()->go(j)));}root.addView(nav);content.setAlpha(0.7f);content.animate().alpha(1).setDuration(180).start();refresh();}
    private void heading(String a,String b){content.addView(text(a,29,TXT,true));gap(content,6);content.addView(text(b,14,MUTED,false));gap(content,20);}
    private void home(){heading("Sua mídia,\nseu dispositivo.","Baixe conteúdos autorizados em áudio ou vídeo.");LinearLayout c=card();c.addView(text("Link do YouTube",15,TXT,true));gap(c,8);link=new EditText(this);link.setSingleLine(true);link.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);link.setTextColor(TXT);link.setHintTextColor(MUTED);link.setTextSize(14);link.setHint("https://youtu.be/...");link.setText(draft);link.setPadding(dp(14),dp(12),dp(14),dp(12));link.setBackground(bg(BG,14));c.addView(link,new LinearLayout.LayoutParams(-1,dp(54)));gap(c,10);
        c.addView(action("Colar link",false,()->{android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(cm.hasPrimaryClip())link.setText(cm.getPrimaryClip().getItemAt(0).coerceToText(this));}));gap(c,15);c.addView(text("Formato",15,TXT,true));gap(c,8);LinearLayout fmt=row();weight(fmt,action("MP3 · Áudio",audio,()->{saveDraft();audio=true;render();}));weight(fmt,action("MP4 · Vídeo",!audio,()->{saveDraft();audio=false;render();}));c.addView(fmt);gap(c,10);
        if(!audio){c.addView(text("Resolução máxima",13,MUTED,false));LinearLayout q=row();for(String s:new String[]{"480","720","1080"})weight(q,action(s+"p",quality.equals(s),()->{saveDraft();quality=s;render();}));c.addView(q);}else c.addView(text("MP3 · 192 kbps (conversão)",13,MUTED,false));gap(c,12);CheckBox check=new CheckBox(this);check.setText("Tenho autorização para baixar este conteúdo.");check.setTextColor(MUTED);check.setChecked(allowed);check.setOnCheckedChangeListener((v,b)->allowed=b);c.addView(check);gap(c,8);
        c.addView(action("Baixar agora",true,()->{saveDraft();draft=draft.trim();if(!allowed){toast("Confirme a autorização para baixar.");return;}if(!Engine.valid(draft)){toast("Insira um link HTTPS válido do YouTube.");return;}if(!Engine.I.start(this,draft,audio,quality)){toast("Já existe um download ativo.");return;}go(1);}));content.addView(c);gap(content,18);content.addView(text("Sem anúncios. Sem conta. Arquivos na pasta Downloads/Nexus.",13,MUTED,false));}
    private void jobs(){heading("Atividade","Acompanhe o andamento do seu download.");LinearLayout c=card();c.addView(text("Download "+Engine.I.format,18,TXT,true));gap(c,16);bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(100);bar.setProgressTintList(ColorStateList.valueOf(ACC));c.addView(bar,new LinearLayout.LayoutParams(-1,dp(12)));gap(c,12);activityStatus=text(Engine.I.status,14,MUTED,false);c.addView(activityStatus);gap(c,10);c.addView(text("Mantenha o aplicativo aberto durante o download.",13,MUTED,false));content.addView(c);gap(content,14);content.addView(action("Novo download",true,()->go(0)));}
    private void files(){heading("Meus arquivos","Tudo o que você baixou, organizado.");LinearLayout filters=row();weight(filters,action("Áudios",audioFilter,()->{audioFilter=true;render();}));weight(filters,action("Vídeos",!audioFilter,()->{audioFilter=false;render();}));content.addView(filters);gap(content,16);JSONArray a=Engine.I.history(this);lastHistory=a.toString();int n=0;for(int i=a.length()-1;i>=0;i--){JSONObject f=a.optJSONObject(i);if(f==null||f.optBoolean("audio")!=audioFilter)continue;n++;LinearLayout c=card();c.addView(text(audioFilter?"MP3 · Áudio":"MP4 · Vídeo",12,ACC,true));gap(c,5);c.addView(text(f.optString("name"),16,TXT,true));gap(c,12);c.addView(action("Abrir arquivo",false,()->{try{Intent in=new Intent(Intent.ACTION_VIEW);in.setDataAndType(Uri.parse(f.optString("uri")),audioFilter?"audio/mpeg":"video/mp4");in.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(in);}catch(Exception e){toast("Arquivo indisponível ou sem app compatível.");}}));content.addView(c);gap(content,10);}if(n==0){LinearLayout c=card();c.addView(text("Nada por aqui ainda",18,TXT,true));gap(c,8);c.addView(text("Seus downloads concluídos aparecem nesta aba.",14,MUTED,false));content.addView(c);}}
    private void refresh(){if(activityStatus!=null)activityStatus.setText(Engine.I.status);if(bar!=null)bar.setProgress(Engine.I.progress);if(screen==2&&!lastHistory.equals(Engine.I.history(this).toString()))render();}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    @Override public void onBackPressed(){if(screen!=0)go(0);else super.onBackPressed();}
}
