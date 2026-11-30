package com.nexus.download;

import android.content.*;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.ffmpeg.FFmpeg;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;
import kotlin.Unit;

final class Engine {
    static final Engine I = new Engine();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    volatile boolean busy=false, cancelRequested=false;
    volatile String phase="idle", status="Nenhum download em andamento", title="", quality="", format="", cover="", results="[]", query="";
    volatile int progress=-1;
    volatile long eta=-1;
    private volatile String processId="";
    private boolean initialized=false, updated=false;
    private static final Set<String> AUDIO = new HashSet<>(Arrays.asList("70","128","160","192","320"));
    private static final Set<String> VIDEO = new HashSet<>(Arrays.asList("144","240","360","480","720","1080"));
    static boolean valid(String url) {
        try {
            URI u=new URI(url); String h=u.getHost();
            return "https".equalsIgnoreCase(u.getScheme()) && h!=null && u.getUserInfo()==null && (u.getPort()==-1||u.getPort()==443) && (h.equalsIgnoreCase("youtu.be")||h.equalsIgnoreCase("youtube.com")||h.toLowerCase(Locale.ROOT).endsWith(".youtube.com"));
        } catch(Exception e){return false;}
    }
    private void init(Context c) throws Exception {
        if(!initialized){YoutubeDL.getInstance().init(c);FFmpeg.getInstance().init(c);initialized=true;}
        if(!updated){updated=true;try{YoutubeDL.getInstance().updateYoutubeDL(c,YoutubeDL.UpdateChannel._STABLE);}catch(Exception e){android.util.Log.w("Nexus","Motor atualizado indisponível; usando versão instalada",e);}}
    }
    private YoutubeDLRequest request(String input){
        YoutubeDLRequest r=new YoutubeDLRequest(input);
        r.addOption("--socket-timeout","20");r.addOption("--retries","2");r.addOption("--fragment-retries","2");
        r.addOption("--no-warnings");r.addOption("--ignore-config");return r;
    }
    private void checkCancel() throws InterruptedException {if(cancelRequested)throw new InterruptedException("cancelled");}
    private String run(YoutubeDLRequest r) throws Exception {
        checkCancel();processId=UUID.randomUUID().toString();
        try{return YoutubeDL.getInstance().execute(r,processId,(p,e,line)->{return Unit.INSTANCE;}).getOut();}
        finally{processId="";}
    }
    synchronized boolean search(Context c,String input){
        if(busy||input==null||input.trim().isEmpty()||input.length()>2048)return false;
        String q=input.trim();
        if(q.contains("://")&&!valid(q))return false;
        Context ctx=c.getApplicationContext();
        busy=true;cancelRequested=false;phase="search";query=q;results="[]";status="Buscando…";progress=-1;
        worker.execute(()->{
            try{
                init(ctx);checkCancel();
                YoutubeDLRequest r=request(valid(q)?q:"ytsearch5:"+q);
                r.addOption("--skip-download");r.addOption("--dump-single-json");r.addOption("--no-playlist");
                if(!valid(q))r.addOption("--flat-playlist");
                JSONObject root=new JSONObject(run(r));JSONArray entries=root.optJSONArray("entries");
                if(entries==null){entries=new JSONArray();entries.put(root);}
                JSONArray out=new JSONArray();
                for(int i=0;i<Math.min(5,entries.length());i++){
                    checkCancel();JSONObject v=entries.optJSONObject(i);if(v==null)continue;
                    String id=v.optString("id");if(!id.matches("[A-Za-z0-9_-]{11}"))continue;
                    JSONObject item=new JSONObject();item.put("id",id);item.put("url","https://www.youtube.com/watch?v="+id);
                    item.put("title",v.optString("title","Vídeo"));item.put("duration",Math.max(0,v.optInt("duration",0)));item.put("channel",v.optString("channel",v.optString("uploader","")));
                    item.put("cover",thumbnail(id));out.put(item);results=out.toString();
                }
                status=out.length()>0?"Resultados encontrados":"Nenhum resultado encontrado";phase="results";
            }catch(Exception e){android.util.Log.w("Nexus","Busca falhou",e);phase=cancelRequested?"idle":"search_error";status=cancelRequested?"Busca cancelada":"Não foi possível pesquisar. Confira sua conexão ou tente outro conteúdo.";}
            finally{processId="";busy=false;}
        });return true;
    }
    synchronized boolean start(Context c,String url,String fmt,String q,String name,String id,boolean authorized){
        if(busy||!authorized||!valid(url)||fmt==null||q==null)return false;
        boolean audio=fmt.equals("MP3")||fmt.equals("M4A");
        if(!(fmt.equals("MP3")&&AUDIO.contains(q)||fmt.equals("M4A")&&q.equals("128")||fmt.equals("MP4")&&VIDEO.contains(q)))return false;
        Context ctx=c.getApplicationContext();busy=true;cancelRequested=false;phase="download";progress=-1;eta=-1;format=fmt;quality=q;title=name==null||name.isEmpty()?"Download":name;cover="";status="Preparando…";
        final String safeId=id!=null&&id.matches("[A-Za-z0-9_-]{11}")?id:"";
        worker.execute(()->{
            File dir=new File(ctx.getCacheDir(),"download-"+UUID.randomUUID());
            try{
                if(!dir.mkdirs())throw new IOException("Cache indisponível");
                init(ctx);checkCancel();
                if(!safeId.isEmpty())cover=thumbnail(safeId);
                status="Conectando…";YoutubeDLRequest req=request(url);
                req.addOption("--no-playlist");req.addOption("--no-mtime");req.addOption("--restrict-filenames");req.addOption("--newline");
                req.addOption("-o",new File(dir,"%(title).120s-%(id)s.%(ext)s").getAbsolutePath());
                if(audio){req.addOption("-x");req.addOption("--audio-format",fmt.toLowerCase(Locale.ROOT));req.addOption("--audio-quality",q+"K");}
                else{String h="[height<="+q+"]";req.addOption("-f","bv*[ext=mp4]"+h+"+ba[ext=m4a]/b[ext=mp4]"+h+"/b"+h);req.addOption("--merge-output-format","mp4");req.addOption("--recode-video","mp4");}
                checkCancel();processId=UUID.randomUUID().toString();
                YoutubeDL.getInstance().execute(req,processId,(p,e,line)->{
                    if(p>=0&&Float.isFinite(p)){progress=Math.max(0,Math.min(99,p.intValue()));eta=e;}
                    if(line!=null&&(line.contains("[ExtractAudio]")||line.contains("[Merger]")||line.contains("[VideoConvertor]"))){status="Convertendo arquivo…";progress=-1;eta=-1;}
                    else if(p>=0){status="Baixando…";}
                    return Unit.INSTANCE;
                });
                processId="";checkCancel();
                File[] found=dir.listFiles((d,n)->n.toLowerCase(Locale.ROOT).endsWith("."+fmt.toLowerCase(Locale.ROOT)));
                if(found==null||found.length!=1||found[0].length()==0)throw new IOException("Arquivo final ausente");
                File f=found[0];phase="saving";status="Salvando…";progress=-1;
                long duration=0;
                try(MediaMetadataRetriever mm=new MediaMetadataRetriever()){
                    mm.setDataSource(f.getAbsolutePath());String d=mm.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);if(d!=null)duration=Long.parseLong(d)/1000;
                    if(cover.isEmpty()){byte[] art=mm.getEmbeddedPicture();Bitmap b=art==null?(!audio?mm.getFrameAtTime(0):null):BitmapFactory.decodeByteArray(art,0,art.length);if(b!=null)cover=encode(b);}
                }catch(Exception ignored){}
                boolean coverEmbedded=true;
                if(fmt.equals("MP3")&&!cover.isEmpty()){
                    status="Incorporando capa…";
                    try{Mp3Artwork.embed(f,title,Base64.decode(cover,Base64.DEFAULT));}
                    catch(Exception ex){coverEmbedded=false;android.util.Log.w("Nexus","Não foi possível incorporar a capa",ex);}
                }
                Uri uri=save(ctx,f,fmt);
                try{record(ctx,f.getName(),uri,fmt,title,cover,duration,f.length(),q);}catch(Exception e){android.util.Log.e("Nexus","Histórico indisponível",e);}
                progress=100;eta=-1;status=coverEmbedded?"Download concluído":"Download concluído (capa disponível apenas no Nexus)";phase="done";
            }catch(Exception e){android.util.Log.e("Nexus","Download falhou",e);phase=cancelRequested?"cancelled":"error";status=cancelRequested?"Download cancelado":"Não foi possível baixar. Confira a conexão, a disponibilidade do conteúdo e tente novamente.";progress=-1;eta=-1;}
            finally{processId="";File[] tmp=dir.listFiles();if(tmp!=null)for(File f:tmp)f.delete();dir.delete();busy=false;}
        });return true;
    }
    boolean cancel(){
        if(!busy||phase.equals("saving"))return false;
        cancelRequested=true;status="Cancelando…";
        String id=processId;if(!id.isEmpty())new Thread(()->{try{for(int i=0;i<10&&cancelRequested&&id.equals(processId);i++){if(YoutubeDL.getInstance().destroyProcessById(id))break;Thread.sleep(100);}}catch(Exception ignored){}},"nexus-cancel").start();return true;
    }
    private static String encode(Bitmap b){
        int w=b.getWidth(),h=b.getHeight();float scale=Math.min(1f,320f/Math.max(w,h));
        Bitmap small=Bitmap.createScaledBitmap(b,Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)),true);
        ByteArrayOutputStream out=new ByteArrayOutputStream();small.compress(Bitmap.CompressFormat.JPEG,75,out);
        if(small!=b)small.recycle();b.recycle();return Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP);
    }
    private static String thumbnail(String id){
        HttpsURLConnection conn=null;
        try{
            if(!id.matches("[A-Za-z0-9_-]{11}"))return "";
            conn=(HttpsURLConnection)new URL("https://i.ytimg.com/vi/"+id+"/hqdefault.jpg").openConnection();
            conn.setConnectTimeout(4000);conn.setReadTimeout(4000);conn.setInstanceFollowRedirects(false);
            if(conn.getResponseCode()!=200)return "";
            ByteArrayOutputStream out=new ByteArrayOutputStream();try(InputStream in=conn.getInputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>524288)return "";out.write(b,0,n);}}
            byte[] data=out.toByteArray();Bitmap b=BitmapFactory.decodeByteArray(data,0,data.length);return b==null?"":encode(b);
        }catch(Exception e){return "";}finally{if(conn!=null)conn.disconnect();}
    }
    private Uri save(Context c,File f,String fmt)throws IOException{
        ContentResolver r=c.getContentResolver();ContentValues v=new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME,f.getName());v.put(MediaStore.MediaColumns.MIME_TYPE,mime(fmt));
        v.put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/Nexus/"+(fmt.equals("MP4")?"Video":"Audio"));v.put(MediaStore.MediaColumns.IS_PENDING,1);
        Uri uri=r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);if(uri==null)throw new IOException("Sem destino");
        try{try(InputStream in=new FileInputStream(f);OutputStream out=r.openOutputStream(uri)){if(out==null)throw new IOException("Sem acesso");byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);}
            v.clear();v.put(MediaStore.MediaColumns.IS_PENDING,0);if(r.update(uri,v,null,null)==0)throw new IOException("Não salvo");return uri;
        }catch(Exception e){r.delete(uri,null,null);throw new IOException(e);}
    }
    static String mime(String fmt){return fmt.equals("MP4")?"video/mp4":fmt.equals("M4A")?"audio/mp4":"audio/mpeg";}
    synchronized JSONArray history(Context c){try{return new JSONArray(c.getSharedPreferences("nexus",0).getString("files","[]"));}catch(Exception e){return new JSONArray();}}
    private synchronized void record(Context c,String name,Uri uri,String fmt,String title,String cover,long duration,long size,String q)throws JSONException{
        JSONArray a=history(c);JSONObject o=new JSONObject();o.put("id",UUID.randomUUID().toString());o.put("name",name);o.put("title",title);o.put("uri",uri.toString());o.put("audio",!fmt.equals("MP4"));o.put("format",fmt);o.put("cover",cover);o.put("duration",duration);o.put("size",size);o.put("quality",q);a.put(o);c.getSharedPreferences("nexus",0).edit().putString("files",a.toString()).apply();
    }
    synchronized JSONObject file(Context c,String uri){JSONArray a=history(c);for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o!=null&&uri.equals(o.optString("uri")))return o;}return null;}
    synchronized boolean delete(Context c,String uri){
        JSONObject o=file(c,uri);if(o==null)return false;
        try{c.getContentResolver().delete(Uri.parse(uri),null,null);JSONArray a=history(c),b=new JSONArray();for(int i=0;i<a.length();i++){JSONObject x=a.optJSONObject(i);if(x!=null&&!uri.equals(x.optString("uri")))b.put(x);}c.getSharedPreferences("nexus",0).edit().putString("files",b.toString()).apply();return true;}catch(Exception e){return false;}
    }
    String snapshot(){JSONObject o=new JSONObject();try{o.put("busy",busy);o.put("phase",phase);o.put("status",status);o.put("title",title);o.put("format",format);o.put("quality",quality);o.put("cover",cover);o.put("progress",progress);o.put("eta",eta);o.put("query",query);}catch(JSONException ignored){}return o.toString();}
}
