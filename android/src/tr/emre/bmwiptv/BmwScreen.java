package tr.emre.bmwiptv;

import android.view.ContextThemeWrapper;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.Window;
import android.content.Intent;
import android.content.res.Configuration;
import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.media3.datasource.DefaultDataSource;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebChromeClient;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.media.AudioManager;
import android.provider.Settings;
import android.os.Handler;
import android.os.Looper;
import android.view.TextureView;
import android.graphics.Matrix;
import android.net.Uri;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.VideoSize;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy;
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory;

/** Android host for the local BMW IPTV library and native media playback. */
public final class BmwScreen extends ContextThemeWrapper {
    interface Host {Window window();void content(View view);boolean projected();void permissions(String[] names,int code);void exit();}
    private final Host host;
    private boolean destroyed,acquired,webReady;
    private volatile String selectedMedia="{}",activeHandoff="",remoteHandoff="",remoteLoadId="";
    private String pendingRemoteMedia,pendingRemoteYouTube;
    private final DeviceControls controls=new DeviceControls();
    BmwScreen(Context context,Host host){super(context,R.style.KareTheme);this.host=host;}
    private Window getWindow(){return host.window();}
    private void setContentView(View view){host.content(view);}
    private SharedPreferences getPreferences(int mode){return getSharedPreferences("MainActivity",mode);}
    private void requestPermissions(String[] names,int code){host.permissions(names,code);}
    private void runOnUiThread(Runnable action){mediaHandler.post(()->{if(!destroyed)action.run();});}

    private WebView web;
    private YouTubePanel youtube;
    private FrameLayout safeContent;
    private View fullscreen;
    private View launchCover;
    private long launchedAt;
    private boolean nativeFullscreen;
    private WebChromeClient.CustomViewCallback fullscreenCallback;
    private volatile float appBrightness;
    private AudioManager audio;
    private ExoPlayer nativePlayer;
    private AppServer appServer;
    private VideoDownloads downloads;
    private boolean nativeLive, resumeOnForeground;
    private String nativeLoadId = "";
    private int nativeRetryCount;
    private boolean nativeRetryPending;
    private Runnable startupWatchdog;
    private int loadGeneration;
    private String nativeErrorMessage = "";
    private TextureView videoTexture;
    private final Handler mediaHandler = new Handler(Looper.getMainLooper());
    private volatile String mediaSnapshot = "{\"ready\":0,\"position\":0,\"duration\":0,\"playing\":false,\"error\":0}";
    private boolean nativeSeeking, nativeHasFrame;
    private int nativeError, nativeSeekId;
    private final Runnable mediaPoll = new Runnable() { @Override public void run() { updateMediaSnapshot(); mediaHandler.postDelayed(this,50); } };

    void create() {
        try {appServer=BmwRuntime.acquire(getApplicationContext());acquired=true;}
        catch(Exception e){ android.widget.TextView message=new android.widget.TextView(this);message.setText("BMW IPTV başlatılamadı. Uygulamayı kapatıp yeniden aç.");setContentView(message);return; }
        downloads = new VideoDownloads(this);
        audio = (AudioManager)getSystemService(AUDIO_SERVICE);
        appBrightness = getPreferences(MODE_PRIVATE).getFloat("brightness", Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 180)/255f);
        getWindow().setStatusBarColor(Color.rgb(239,248,255));
        getWindow().setNavigationBarColor(Color.rgb(239,248,255));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        if(!host.projected()&&getPreferences(MODE_PRIVATE).contains("brightness")) applyBrightness(appBrightness);
        if (android.os.Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams params = getWindow().getAttributes();
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(params);
        }
        safeContent = new FrameLayout(this);
        safeContent.setBackgroundColor(Color.rgb(239,248,255));
        safeContent.setOnApplyWindowInsetsListener((view, insets) -> {
            int left, top, right, bottom;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                left = safe.left; top = safe.top; right = safe.right; bottom = safe.bottom;
            } else {
                left = insets.getSystemWindowInsetLeft(); top = insets.getSystemWindowInsetTop();
                right = insets.getSystemWindowInsetRight(); bottom = insets.getSystemWindowInsetBottom();
                if (android.os.Build.VERSION.SDK_INT >= 28 && insets.getDisplayCutout() != null) {
                    left = Math.max(left, insets.getDisplayCutout().getSafeInsetLeft());
                    top = Math.max(top, insets.getDisplayCutout().getSafeInsetTop());
                    right = Math.max(right, insets.getDisplayCutout().getSafeInsetRight());
                    bottom = Math.max(bottom, insets.getDisplayCutout().getSafeInsetBottom());
                }
            }
            view.setPadding(left, top, right, bottom);
            return android.os.Build.VERSION.SDK_INT >= 30 ? WindowInsets.CONSUMED : insets.consumeSystemWindowInsets();
        });
        setContentView(safeContent);
        launchedAt=android.os.SystemClock.elapsedRealtime();
        videoTexture = new TextureView(this);
        videoTexture.setVisibility(View.GONE);
        safeContent.addView(videoTexture,new FrameLayout.LayoutParams(-1,-1));
        safeContent.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->resizeNativeVideo());
        web = new WebView(this);
        // Emulator ANGLE/SwiftShader can reuse damaged tiles from old pages. Rasterize only
        // the HTML controls there; the separate Media3 TextureView keeps video accelerated.
        boolean emulator = android.os.Build.FINGERPRINT.contains("sdk_gphone") || android.os.Build.HARDWARE.equals("ranchu") || android.os.Build.HARDWARE.equals("goldfish");
        if (emulator) web.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        web.setBackgroundColor(Color.rgb(239,248,255));
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setMediaPlaybackRequiresUserGesture(false);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view,String url){
                webReady=true;publishRemoteSelections();
                long delay=Math.max(0,700-(android.os.SystemClock.elapsedRealtime()-launchedAt));
                mediaHandler.postDelayed(()->{if(launchCover!=null){safeContent.removeView(launchCover);launchCover=null;}},delay);
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return !"127.0.0.1".equals(request.getUrl().getHost()) || request.getUrl().getPort()!=5176;
            }
        });
        web.addJavascriptInterface(controls, "KareDevice");
        web.setWebChromeClient(new WebChromeClient() {
            @Override public Bitmap getDefaultVideoPoster() { return Bitmap.createBitmap(1,1,Bitmap.Config.ARGB_8888); }
            @Override public void onShowCustomView(View view, CustomViewCallback callback) {
                if (fullscreen != null) { callback.onCustomViewHidden(); return; }
                fullscreen = view; fullscreenCallback = callback;
                web.setVisibility(View.GONE);
                safeContent.addView(view, new FrameLayout.LayoutParams(-1, -1));
            }
            @Override public void onHideCustomView() { hideFullscreen(); }
        });
        safeContent.addView(web, new FrameLayout.LayoutParams(-1, -1));
        showLaunchCover();
        // The bridge is reachable only from this APK's loopback UI.
        WebView.setWebContentsDebuggingEnabled((getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0);
        web.loadUrl("http://127.0.0.1:5176/"+(host.projected()?"?car=1":""));
        safeContent.requestApplyInsets();
        mediaHandler.post(mediaPoll);
    }
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private void showLaunchCover(){
        android.widget.LinearLayout content=new android.widget.LinearLayout(this);content.setOrientation(android.widget.LinearLayout.VERTICAL);content.setGravity(android.view.Gravity.CENTER);content.setBackgroundColor(Color.rgb(239,248,255));
        android.widget.ImageView logo=new android.widget.ImageView(this);logo.setImageResource(tr.emre.bmwiptv.R.drawable.kare_mark);logo.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        content.addView(logo,new android.widget.LinearLayout.LayoutParams(dp(176),dp(176)));
        android.widget.TextView name=new android.widget.TextView(this);name.setText("BMW IPTV");name.setTextSize(34);name.setTextColor(Color.rgb(22,59,97));name.setTypeface(android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL));name.setLetterSpacing(.08f);name.setGravity(android.view.Gravity.CENTER);
        android.widget.LinearLayout.LayoutParams textParams=new android.widget.LinearLayout.LayoutParams(-2,-2);textParams.topMargin=dp(2);content.addView(name,textParams);launchCover=content;safeContent.addView(content,new FrameLayout.LayoutParams(-1,-1));
    }
    private void applyBrightness(float value) {
        if(host.projected())return;
        appBrightness = Math.max(0.05f, Math.min(1f, value));
        WindowManager.LayoutParams params = getWindow().getAttributes();
        params.screenBrightness = appBrightness;
        getWindow().setAttributes(params);
    }
    void sharedYouTube(String url){controls.openYouTube(url);}
    void configurationChanged() {
        if (web != null) web.evaluateJavascript("window.dispatchEvent(new Event('kare:theme-changed'))", null);
    }

    public final class DeviceControls {
        @JavascriptInterface public boolean isAndroidAutoActive(){return BmwRuntime.car()!=null;}
        @JavascriptInterface public void prepareMedia(String json){if(json!=null&&json.length()<32000)selectedMedia=json;}
        @JavascriptInterface public void goHome(){runOnUiThread(()->{releaseNativeMedia();resumeOnForeground=false;host.exit();});}
        @JavascriptInterface public void openYouTube(String address){
            String url=YouTubePanel.normalize(address);if(url==null)return;
            runOnUiThread(()->{
                if(!host.projected()&&YouTubePanel.videoUrl(url)&&BmwRuntime.car()!=null){BmwRuntime.car().receiveYouTube(url);return;}
                openYouTubeLocal(url);
            });
        }
        @JavascriptInterface public boolean systemDarkTheme() {
            return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        }
        @JavascriptInterface public String downloadStatus(String key) { return downloads.status(key); }
        @JavascriptInterface public String startDownload(String key, String title, String address) {
            if (Build.VERSION.SDK_INT < 29 && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                if(host.projected())return "İndirmeyi telefondan başlat.";
                runOnUiThread(() -> requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 27));
                return "Depolama iznini verdikten sonra İndir’e tekrar dokun.";
            }
            try {
                Uri uri = Uri.parse(address);
                String path = uri.getPath();
                if (!"http".equals(uri.getScheme()) || !"127.0.0.1".equals(uri.getHost()) || uri.getPort() != 5176 || path == null)
                    return "Bu video indirilemiyor.";
                String upstream;
                if (path.startsWith("/api/stream/")) upstream = appServer.resolveStream(address);
                else if (path.startsWith("/sample/") && path.endsWith(".mp4")) upstream = AppServer.sampleUrl(path);
                else return "Bu video indirilemiyor.";
                return downloads.enqueue(key, title, upstream);
            } catch (Exception ignored) {
                return "İndirme için video adresi alınamadı.";
            }
        }
        @JavascriptInterface public String removeDownload(String key) {
            try { downloads.remove(key); return ""; }
            catch (RuntimeException error) { return "Dosya silinemedi."; }
        }
        @JavascriptInterface public void shareDownload(String key) {
            if(host.projected())return;
            Intent share = downloads.share(key);
            if (share != null) runOnUiThread(() -> startActivity(Intent.createChooser(share, "Videoyu paylaş")));
        }
        @JavascriptInterface public String getState() {
            int maximum = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            float volume = maximum>0 ? audio.getStreamVolume(AudioManager.STREAM_MUSIC)/(float)maximum : 0f;
            return "{\"brightness\":"+appBrightness+",\"volume\":"+volume+",\"keepScreenOn\":true,\"fullscreen\":"+nativeFullscreen+"}";
        }
        @JavascriptInterface public void setBrightness(double value) {
            if(Double.isNaN(value) || Double.isInfinite(value)) return;
            runOnUiThread(() -> { applyBrightness((float)value); getPreferences(MODE_PRIVATE).edit().putFloat("brightness",appBrightness).apply(); });
        }
        @JavascriptInterface public void setVolume(double value) {
            if(Double.isNaN(value) || Double.isInfinite(value)) return;
            int maximum = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            int level = (int)Math.round(Math.max(0d,Math.min(1d,value))*maximum);
            audio.setStreamVolume(AudioManager.STREAM_MUSIC,level,0);
        }
        @JavascriptInterface public void exitFullscreen() { runOnUiThread(() -> setNativeFullscreen(false)); }
        @JavascriptInterface public void toggleFullscreen() { runOnUiThread(() -> setNativeFullscreen(!nativeFullscreen)); }
        @JavascriptInterface public String getMediaState() {return forwardedState();}
        @JavascriptInterface public void loadMedia(String address, double resumeSeconds, boolean isLive) {
            loadMediaRequest(address, resumeSeconds, isLive, "");
        }
        @JavascriptInterface public void loadMediaRequest(String address, double resumeSeconds, boolean isLive, String requestId) {
            Uri uri = Uri.parse(address);
            String path = uri.getPath();
            if (!"http".equals(uri.getScheme()) || !"127.0.0.1".equals(uri.getHost()) || uri.getPort() != 5176 || path == null) return;
            boolean offline = "/offline".equals(path);
            if (!offline && !path.startsWith("/api/stream/") && !path.startsWith("/sample/")) return;
            Uri local = offline ? downloads.completedUri(uri.getQueryParameter("item")) : null;
            String resolved = address;
            boolean resolutionFailed = false;
            if (isLive) {
                try {
                    // Resolve credentials locally; ExoPlayer owns the live HTTP connection.
                    resolved = path.startsWith("/api/stream/") ? appServer.resolveStream(address) : AppServer.sampleUrl(path);
                } catch (Exception ignored) {
                    resolutionFailed = true;
                }
            }
            final String playbackAddress = offline ? (local == null ? "" : local.toString()) : resolved;
            final boolean unavailable = resolutionFailed || (offline && local == null);
            runOnUiThread(() -> {
                if(routeMedia(address,resumeSeconds,isLive,requestId))return;
                if(!BmwRuntime.claim(BmwScreen.this))return;
                Runnable prepare=()->{
                cancelStartupWatchdog();
                activeHandoff=selectionHandoff();
                final int generation = ++loadGeneration;
                // Stop the previous source before exposing a new load to the UI.
                if (nativePlayer != null) {
                    nativePlayer.stop();
                    nativePlayer.clearMediaItems();
                }
                nativeLoadId = requestId;
                nativeLive = isLive;
                nativeError = 0;
                nativeErrorMessage = "";
                nativeSeeking = false;
                nativeSeekId = 0;
                nativeHasFrame = false;
                nativeRetryCount = 0;
                nativeRetryPending = false;
                mediaSnapshot = emptyMediaSnapshot();
                videoTexture.setVisibility(View.VISIBLE);
                web.setBackgroundColor(Color.TRANSPARENT);
                ensureNativePlayer();
                if (unavailable) {
                    nativeError = offline ? 3 : 2;
                    nativeErrorMessage = offline ? "İndirilen dosya bulunamadı." : "Canlı yayın adresi alınamadı.";
                    updateMediaSnapshot();
                    return;
                }
                MediaItem.Builder item = new MediaItem.Builder().setUri(playbackAddress).setMediaId(requestId);
                if ("mpegts".equals(uri.getQueryParameter("format"))) item.setMimeType("video/mp2t");
                else if ("hls".equals(uri.getQueryParameter("format"))) item.setMimeType("application/x-mpegURL");
                long start = isLive || !Double.isFinite(resumeSeconds) ? 0 : Math.max(0, (long) (resumeSeconds * 1000));
                nativePlayer.setMediaItem(item.build(), start);
                nativePlayer.prepare();
                nativePlayer.setPlayWhenReady(true);
                updateMediaSnapshot();
                startupWatchdog = () -> {
                    if (generation != loadGeneration || nativePlayer == null || nativeHasFrame || nativePlayer.isPlaying() || nativeError != 0) return;
                    nativeRetryPending = false;
                    nativePlayer.stop();
                    nativeError = 2;
                    nativeErrorMessage = "Sağlayıcıdan görüntü alınamadı. Başka bir kanalı deneyebilirsin.";
                    updateMediaSnapshot();
                };
                mediaHandler.postDelayed(startupWatchdog, 30000);
                };
                startProjected(prepare);
            });
        }
        @JavascriptInterface public void goLiveMedia() {
            if(forwardControl("live",0,0))return;
            runOnUiThread(() -> { if (nativePlayer != null && nativeLive) { nativePlayer.seekToDefaultPosition(); nativePlayer.play(); } });
        }
        @JavascriptInterface public void playMedia() {if(forwardControl("play",0,0))return; runOnUiThread(() -> { if (nativePlayer != null) nativePlayer.play(); }); }
        @JavascriptInterface public void pauseMedia() {if(forwardControl("pause",0,0))return; runOnUiThread(() -> { if (nativePlayer != null) nativePlayer.pause(); }); }
        @JavascriptInterface public void seekMedia(double seconds, int requestId) {
            if (!Double.isFinite(seconds)) return;
            if(forwardControl("seek",seconds,requestId))return;
            runOnUiThread(() -> {
                if (nativePlayer == null || nativeLive) return;
                final int generation = loadGeneration;
                nativeSeeking = true;
                nativeSeekId = requestId;
                nativePlayer.seekTo(Math.max(0, (long) (seconds * 1000)));
                updateMediaSnapshot();
                mediaHandler.postDelayed(() -> {
                    if (generation == loadGeneration && nativePlayer != null && nativePlayer.getPlaybackState() == Player.STATE_READY) {
                        nativeSeeking = false;
                        updateMediaSnapshot();
                    }
                }, 200);
            });
        }
        @JavascriptInterface public void muteMedia(boolean muted){if(forwardControl("mute",muted?1:0,0))return;runOnUiThread(()->{if(nativePlayer!=null)nativePlayer.setVolume(muted?0f:1f);});}
        @JavascriptInterface public void stopMedia() {
            runOnUiThread(() -> {
                if(!host.projected()&&!remoteHandoff.isEmpty()){remoteHandoff="";remoteLoadId="";return;}
                ++loadGeneration;
                cancelStartupWatchdog();
                nativeRetryPending = false;
                if (nativePlayer != null) {
                    nativePlayer.stop();
                    nativePlayer.clearMediaItems();
                }
                nativeHasFrame = false;
                nativeSeeking = false;
                nativeError = 0;
                mediaSnapshot = emptyMediaSnapshot();releaseOwner();
            });
        }
        @JavascriptInterface public void releaseMedia() { runOnUiThread(() -> releaseNativeMedia()); }
    }

    private String selectionHandoff(){try{return new org.json.JSONObject(selectedMedia).optString("__handoffId");}catch(Exception e){return "";}}
    private boolean routeMedia(String address,double seconds,boolean live,String loadId){
        BmwScreen target=BmwRuntime.car();if(host.projected()||target==null||target==this)return false;
        try{
            org.json.JSONObject item=new org.json.JSONObject(selectedMedia);
            if(item.optString("id").isEmpty())return false;
            remoteHandoff=java.util.UUID.randomUUID().toString();remoteLoadId=loadId;
            item.put("url",address).put("__handoffId",remoteHandoff);
            target.receiveItem(item.toString());return true;
        }catch(Exception e){return false;}
    }
    private String forwardedState(){
        if(!host.projected()&&!remoteHandoff.isEmpty()){
            BmwScreen target=BmwRuntime.car();
            try{
                org.json.JSONObject state=target!=null&&remoteHandoff.equals(target.activeHandoff)?new org.json.JSONObject(target.mediaSnapshot):new org.json.JSONObject().put("ready",0).put("error",0);
                if(target==null)state.put("error",2).put("errorMessage","Android Auto’da BMW IPTV ekranını yeniden aç.");
                return state.put("loadId",remoteLoadId).toString();
            }catch(Exception ignored){}
        }
        return mediaSnapshot;
    }
    private boolean forwardControl(String action,double value,int id){
        BmwScreen target=BmwRuntime.car();if(host.projected()||target==null||remoteHandoff.isEmpty()||!remoteHandoff.equals(target.activeHandoff))return false;
        switch(action){case "play":target.controls.playMedia();break;case "pause":target.controls.pauseMedia();break;case "seek":target.controls.seekMedia(value,id);break;case "mute":target.controls.muteMedia(value!=0);break;case "live":target.controls.goLiveMedia();break;}
        return true;
    }
    private void receiveItem(String json){closeYouTube();pendingRemoteMedia=json;pendingRemoteYouTube=null;publishRemoteSelections();}
    private void receiveYouTube(String url){pendingRemoteYouTube=url;pendingRemoteMedia=null;publishRemoteSelections();}
    private void publishRemoteSelections(){
        if(!webReady||web==null)return;
        if(pendingRemoteMedia!=null){String item=pendingRemoteMedia;pendingRemoteMedia=null;web.evaluateJavascript("window.__BMW_PENDING_MEDIA__="+item+";window.dispatchEvent(new Event('bmw:remote-media'))",null);}
        if(pendingRemoteYouTube!=null){String url=pendingRemoteYouTube;pendingRemoteYouTube=null;web.evaluateJavascript("window.__BMW_PENDING_YOUTUBE__="+org.json.JSONObject.quote(url)+";window.dispatchEvent(new Event('bmw:remote-youtube'))",null);}
    }
    private void openYouTubeLocal(String url){
        if(youtube!=null){youtube.load(url);return;}
        boolean phoneBrowser=!host.projected()&&BmwRuntime.car()!=null;
        if(!phoneBrowser){releaseNativeMedia();if(!BmwRuntime.claim(this))return;}
        Runnable open=()->{
            web.setVisibility(View.GONE);
            youtube=new YouTubePanel(this,url,()->closeYouTube(),enabled->setNativeFullscreen(enabled),video->{
                BmwScreen target=BmwRuntime.car();if(host.projected()||target==null)return false;
                target.runOnUiThread(()->target.receiveYouTube(video));
                android.widget.Toast.makeText(this,"Video Android Auto’ya gönderildi",android.widget.Toast.LENGTH_SHORT).show();return true;
            },host.projected());
            safeContent.addView(youtube,new FrameLayout.LayoutParams(-1,-1));
        };
        if(phoneBrowser)open.run();else startProjected(open);
    }
    private void startProjected(Runnable action){
        if(!host.projected()){action.run();return;}
        int request=++loadGeneration;
        try{startForegroundService(new Intent(this,BmwPlaybackService.class));awaitForeground(action,request,0);}
        catch(RuntimeException error){mediaSnapshot="{\"error\":2,\"errorMessage\":\"Android Auto oynatıcısı başlatılamadı.\"}";releaseOwner();}
    }
    private void awaitForeground(Runnable action,int request,int attempt){
        if(destroyed||request!=loadGeneration)return;
        if(BmwPlaybackService.ready){action.run();return;}
        if(attempt>=30){releaseOwner();return;}
        mediaHandler.postDelayed(()->awaitForeground(action,request,attempt+1),100);
    }
    private void releaseOwner(){if(BmwRuntime.owns(this)){BmwRuntime.releaseOwner(this);if(host.projected())stopService(new Intent(this,BmwPlaybackService.class));}}
    private void ensureNativePlayer() {
        if (nativePlayer != null) return;
        NextRenderersFactory factory = new NextRenderersFactory(this);
        factory.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON);
        factory.setEnableDecoderFallback(true);
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
            .setUserAgent("BMW-IPTV/1.0")
            .setConnectTimeoutMs(6000)
            .setReadTimeoutMs(8000)
            .setAllowCrossProtocolRedirects(true);
        DefaultMediaSourceFactory sources = new DefaultMediaSourceFactory(this)
            .setDataSourceFactory(new DefaultDataSource.Factory(this, http))
            .setLoadErrorHandlingPolicy(new DefaultLoadErrorHandlingPolicy(2));
        nativePlayer = new ExoPlayer.Builder(this)
            .setRenderersFactory(factory)
            .setMediaSourceFactory(sources)
            .setLoadControl(new DefaultLoadControl.Builder().setBufferDurationsMs(1500, 20000, 250, 1000).build())
            .build();
        nativePlayer.setAudioAttributes(new androidx.media3.common.AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true);
        nativePlayer.setVideoTextureView(videoTexture);
        nativePlayer.addListener(new Player.Listener() {
            @Override public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_READY) nativeSeeking = false;
                updateMediaSnapshot();
            }
            @Override public void onIsPlayingChanged(boolean playing) { updateMediaSnapshot(); }
            @Override public void onRenderedFirstFrame() {
                nativeHasFrame = true;
                nativeRetryCount = 0;
                cancelStartupWatchdog();
                updateMediaSnapshot();
            }
            @Override public void onVideoSizeChanged(VideoSize size) { resizeNativeVideo(); updateMediaSnapshot(); }
            @Override public void onPlayerError(PlaybackException error) {
                if (nativeLive && transientLiveError(error) && nativeRetryCount < 2) {
                    scheduleLiveRetry();
                    return;
                }
                cancelStartupWatchdog();
                nativeError = error.errorCode >= 2000 && error.errorCode < 3000 ? 2 : 3;
                nativeErrorMessage = nativeError == 2
                    ? "Sağlayıcı yanıt vermedi. Yeniden deneyebilir veya başka içeriğe geçebilirsin."
                    : "Bu dosyanın ses veya görüntü biçimi açılamadı.";
                updateMediaSnapshot();
            }
        });
    }

    private boolean transientLiveError(PlaybackException error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) {
                int status = ((androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) cause).responseCode;
                return status == 404 || status == 408 || status == 409 || status == 425 || status == 429 || status >= 500;
            }
        }
        return error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW
            || error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED
            || error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
            || error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT;
    }

    private void scheduleLiveRetry() {
        if (nativeRetryPending) return;
        nativeRetryPending = true;
        final int generation = loadGeneration;
        long delay = 500L * ++nativeRetryCount;
        mediaHandler.postDelayed(() -> {
            if (generation != loadGeneration || nativePlayer == null || !nativeRetryPending || nativeError != 0) return;
            nativeRetryPending = false;
            nativePlayer.seekToDefaultPosition();
            nativePlayer.prepare();
            nativePlayer.play();
            updateMediaSnapshot();
        }, delay);
    }

    private void cancelStartupWatchdog() {
        if (startupWatchdog != null) mediaHandler.removeCallbacks(startupWatchdog);
        startupWatchdog = null;
    }

    private String emptyMediaSnapshot() {
        return "{\"loadId\":" + org.json.JSONObject.quote(nativeLoadId)
            + ",\"ready\":0,\"position\":0,\"duration\":0,\"playing\":false,\"error\":0}";
    }
    private void releaseNativeMedia() {
        releaseOwner();
        ++loadGeneration;
        cancelStartupWatchdog();
        nativeRetryPending = false;
        if (nativePlayer != null) {
            nativePlayer.release();
            nativePlayer = null;
        }
        if (videoTexture != null) videoTexture.setVisibility(View.GONE);
        if (web != null) web.setBackgroundColor(Color.rgb(239,248,255));
        mediaSnapshot = emptyMediaSnapshot();
    }

    private void updateMediaSnapshot() {
        if (nativePlayer == null) return;
        long duration = nativePlayer.getDuration();
        if (duration == C.TIME_UNSET || duration < 0) duration = 0;
        int state = nativePlayer.getPlaybackState();
        int ready = state == Player.STATE_READY && (nativeHasFrame || nativePlayer.getVideoFormat() == null)
            ? 4 : duration > 0 ? 1 : 0;
        VideoSize size = nativePlayer.getVideoSize();
        mediaSnapshot = "{\"loadId\":" + org.json.JSONObject.quote(nativeLoadId)
            + ",\"ready\":" + ready
            + ",\"position\":" + nativePlayer.getCurrentPosition() / 1000d
            + ",\"duration\":" + duration / 1000d
            + ",\"seekStart\":0,\"seekEnd\":0,\"atLive\":" + nativeLive
            + ",\"buffered\":" + nativePlayer.getBufferedPosition() / 1000d
            + ",\"playing\":" + nativePlayer.isPlaying()
            + ",\"seeking\":" + nativeSeeking
            + ",\"seekId\":" + nativeSeekId
            + ",\"ended\":" + (state == Player.STATE_ENDED)
            + ",\"width\":" + size.width
            + ",\"height\":" + size.height
            + ",\"error\":" + nativeError
            + ",\"errorMessage\":" + org.json.JSONObject.quote(nativeErrorMessage) + "}";
    }
    private void resizeNativeVideo(){
        if(nativePlayer==null||videoTexture==null)return;
        VideoSize size=nativePlayer.getVideoSize();int w=videoTexture.getWidth(),h=videoTexture.getHeight();
        if(w<=0||h<=0||size.width<=0||size.height<=0)return;
        float scale=Math.min(w/(float)size.width,h/(float)size.height);
        Matrix transform=new Matrix();transform.setScale(size.width*scale/w,size.height*scale/h,w/2f,h/2f);videoTexture.setTransform(transform);
    }
    private void setNativeFullscreen(boolean enabled) {
        nativeFullscreen = enabled;
        if(host.projected())return;
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            android.view.WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                if (enabled) controller.hide(WindowInsets.Type.systemBars());
                else controller.show(WindowInsets.Type.systemBars());
            }
        } else {
            web.setSystemUiVisibility(enabled ? View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY : View.SYSTEM_UI_FLAG_VISIBLE);
        }
        safeContent.requestApplyInsets();
    }
    private void closeYouTube(){
        if(youtube==null)return;YouTubePanel old=youtube;youtube=null;old.destroy();safeContent.removeView(old);web.setVisibility(View.VISIBLE);releaseOwner();
    }
    private void hideFullscreen() {
        if (fullscreen == null) return;
        safeContent.removeView(fullscreen); fullscreen = null;
        web.setVisibility(View.VISIBLE);
        if (fullscreenCallback != null) fullscreenCallback.onCustomViewHidden();
        fullscreenCallback = null;
    }
    void back() {
        if(youtube!=null){youtube.back();return;}
        if (nativeFullscreen) { setNativeFullscreen(false); return; }
        if (fullscreen != null) { hideFullscreen(); return; }
        web.evaluateJavascript("window.dispatchEvent(new KeyboardEvent('keydown', {key:'Escape', bubbles:true}))", null);
    }
    void pause(){if(youtube!=null)youtube.pause();resumeOnForeground=nativePlayer!=null&&nativePlayer.getPlayWhenReady();if(nativePlayer!=null)nativePlayer.pause();}
    void resume(){if(host.projected())BmwRuntime.attachCar(this);if(youtube!=null)youtube.resume();if(resumeOnForeground&&nativePlayer!=null){nativePlayer.play();resumeOnForeground=false;}}
    void stop(){if(host.projected()){BmwRuntime.detachCar(this);relinquishPlayback();}}
    void relinquishPlayback(){resumeOnForeground=false;closeYouTube();releaseNativeMedia();}
    void destroy(){destroyed=true;BmwRuntime.detachCar(this);closeYouTube();mediaHandler.removeCallbacksAndMessages(null);releaseNativeMedia();if(acquired){BmwRuntime.release();acquired=false;}if(web!=null){safeContent.removeView(web);web.removeJavascriptInterface("KareDevice");web.destroy();web=null;}}
}
