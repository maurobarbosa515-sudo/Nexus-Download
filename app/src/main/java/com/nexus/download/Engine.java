package com.nexus.download;

import android.content.*;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.ffmpeg.FFmpeg;
import java.io.*;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import org.json.*;
import kotlin.Unit;

final class Engine {
    static final Engine I = new Engine();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    volatile boolean busy = false;
    volatile int progress = 0;
    volatile String status = "Nenhum download em andamento";
    volatile String format = "";
    private boolean initialized = false;
    private boolean updated = false;
    static boolean valid(String url) {
        try {
            java.net.URI u = new java.net.URI(url);
            String h = u.getHost();
            return "https".equalsIgnoreCase(u.getScheme()) && h != null && u.getUserInfo() == null && (u.getPort() == -1 || u.getPort() == 443) && (h.equalsIgnoreCase("youtu.be") || h.equalsIgnoreCase("youtube.com") || h.toLowerCase(java.util.Locale.ROOT).endsWith(".youtube.com"));
        } catch (Exception e) { return false; }
    }
    synchronized boolean start(Context c, String url, boolean audio, String quality) {
        if (busy || !valid(url)) return false;
        Context ctx = c.getApplicationContext();
        busy = true; progress = 0; format = audio ? "MP3" : "MP4"; status = "Preparando download…";
        worker.execute(() -> {
            File dir = new File(ctx.getCacheDir(), "download-" + UUID.randomUUID());
            try {
                if (!dir.mkdirs()) throw new IOException("cache");
                if (!initialized) { YoutubeDL.getInstance().init(ctx); FFmpeg.getInstance().init(ctx); initialized = true; }
                if (!updated) {
                    status = "Verificando motor de download…";
                    try { YoutubeDL.getInstance().updateYoutubeDL(ctx, YoutubeDL.UpdateChannel._STABLE); updated = true; }
                    catch (Exception ex) { android.util.Log.w("Nexus", "Atualização indisponível", ex); }
                }
                status = "Conectando…";
                YoutubeDLRequest req = new YoutubeDLRequest(url);
                req.addOption("--no-playlist"); req.addOption("--no-mtime"); req.addOption("--restrict-filenames"); req.addOption("--no-warnings");
                req.addOption("--socket-timeout", "25"); req.addOption("--retries", "3"); req.addOption("--fragment-retries", "3");
                req.addOption("-o", new File(dir, "%(title).120s-%(id)s.%(ext)s").getAbsolutePath());
                if (audio) { req.addOption("-x"); req.addOption("--audio-format", "mp3"); req.addOption("--audio-quality", "192K"); }
                else { String h = "[height<=" + quality + "]"; req.addOption("-f", "bv*[ext=mp4]" + h + "+ba[ext=m4a]/b[ext=mp4]" + h + "/b" + h); req.addOption("--merge-output-format", "mp4"); req.addOption("--recode-video", "mp4"); }
                YoutubeDL.getInstance().execute(req, UUID.randomUUID().toString(), (p, eta, line) -> {
                    if (p >= 0) progress = Math.min(99, Math.max(progress, p.intValue()));
                    status = progress >= 99 ? "Finalizando arquivo…" : "Baixando… " + progress + "%";
                    return Unit.INSTANCE;
                });
                File[] files = dir.listFiles((d,n) -> n.endsWith(audio ? ".mp3" : ".mp4"));
                if (files == null || files.length != 1 || files[0].length() == 0) throw new IOException("Arquivo final ausente");
                File f = files[0]; status = "Salvando no dispositivo…";
                Uri uri = save(ctx, f, audio);
                try { record(ctx, f.getName(), uri, audio); } catch(Exception e) { android.util.Log.e("Nexus", "Arquivo salvo, histórico indisponível", e); }
                progress = 100; status = "Download concluído";
            } catch (Exception ex) { status = "Não foi possível baixar. Confira o link e a conexão e tente novamente."; android.util.Log.e("Nexus", "Download falhou", ex); }
            finally { File[] temp = dir.listFiles(); if (temp != null) for (File f : temp) f.delete(); dir.delete(); busy = false; }
        });
        return true;
    }
    private Uri save(Context c, File f, boolean audio) throws IOException {
        ContentResolver r = c.getContentResolver(); ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, f.getName()); v.put(MediaStore.MediaColumns.MIME_TYPE, audio ? "audio/mpeg" : "video/mp4");
        v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Nexus/" + (audio ? "Audio" : "Video")); v.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri uri = r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v); if (uri == null) throw new IOException("Sem destino");
        try { try (InputStream in = new FileInputStream(f); OutputStream out = r.openOutputStream(uri)) { if (out == null) throw new IOException("Sem acesso"); byte[] buf = new byte[65536]; int n; while ((n=in.read(buf)) != -1) out.write(buf,0,n); }
            v.clear(); v.put(MediaStore.MediaColumns.IS_PENDING,0); if (r.update(uri,v,null,null) == 0) throw new IOException("Não salvo"); return uri;
        } catch (Exception e) { r.delete(uri,null,null); throw new IOException(e); }
    }
    synchronized JSONArray history(Context c) { try { return new JSONArray(c.getSharedPreferences("nexus",0).getString("files","[]")); } catch(Exception e) { return new JSONArray(); } }
    private synchronized void record(Context c,String name,Uri uri,boolean audio) throws JSONException {
        JSONArray a = history(c); JSONObject o = new JSONObject(); o.put("name",name); o.put("uri",uri.toString()); o.put("audio",audio); a.put(o); c.getSharedPreferences("nexus",0).edit().putString("files",a.toString()).apply();
    }
}
