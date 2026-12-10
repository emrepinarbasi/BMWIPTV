package tr.emre.bmwiptv;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.net.Uri;
import android.view.View;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Button;
import android.widget.TextView;

/** Separate, unprivileged WebView: remote pages never receive the IPTV device bridge. */
final class YouTubePanel extends FrameLayout {
    private final WebView browser;
    private final LinearLayout page;
    private View video;
    private WebChromeClient.CustomViewCallback videoCallback;
    private final Runnable close;
    private final java.util.function.Consumer<Boolean> immersive;

    private String lastForwarded="";
    private final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable silencePhone=new Runnable(){public void run(){
        if(!lastForwarded.isEmpty()&&videoUrl(browser.getUrl()))browser.evaluateJavascript("document.querySelectorAll('video').forEach(v=>v.pause())",null);
        handler.postDelayed(this,500);
    }};
    YouTubePanel(Context activity, String path, Runnable close, java.util.function.Consumer<Boolean> immersive, java.util.function.Predicate<String> handoff, boolean projected) {
        super(activity);this.close=close;this.immersive=immersive;
        setBackgroundColor(Color.rgb(239,248,255));
        page=new LinearLayout(activity);page.setOrientation(LinearLayout.VERTICAL);
        addView(page,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout bar=new LinearLayout(activity);bar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(Color.rgb(226,242,255));
        Button back=new Button(activity);back.setText("‹");back.setTextSize(30);back.setContentDescription("Geri");back.setOnClickListener(v->back());
        int height=Math.round(56*getResources().getDisplayMetrics().density);
        bar.addView(back,new LinearLayout.LayoutParams(height,height));
        TextView name=new TextView(activity);name.setText("YouTube");name.setTextColor(Color.rgb(22,59,97));name.setTextSize(22);
        bar.addView(name,new LinearLayout.LayoutParams(0,height,1));
        Button home=new Button(activity);home.setText("BMW IPTV");home.setContentDescription("BMW IPTV’ye dön");home.setOnClickListener(v->close.run());bar.addView(home);
        page.addView(bar,new LinearLayout.LayoutParams(-1,height));
        browser=new WebView(activity);browser.setBackgroundColor(Color.WHITE);
        browser.getSettings().setJavaScriptEnabled(true);browser.getSettings().setDomStorageEnabled(true);
        browser.getSettings().setAllowFileAccess(false);browser.getSettings().setAllowContentAccess(false);
        browser.getSettings().setMediaPlaybackRequiresUserGesture(!projected);
        browser.setWebViewClient(new WebViewClient(){
            private boolean transfer(String url){
                if(!videoUrl(url)||url.equals(lastForwarded))return false;
                if(!handoff.test(url))return false;
                lastForwarded=url;
                browser.evaluateJavascript("document.querySelectorAll('video').forEach(v=>v.pause())",null);
                return true;
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){
                return !allowed(request.getUrl())||(request.isForMainFrame()&&transfer(request.getUrl().toString()));
            }
            @Override public void doUpdateVisitedHistory(WebView view,String url,boolean reload){transfer(url);}
            @Override public void onPageFinished(WebView view,String url){android.webkit.CookieManager.getInstance().flush();transfer(url);}
        });
        browser.setWebChromeClient(new WebChromeClient(){
            @Override public Bitmap getDefaultVideoPoster(){return Bitmap.createBitmap(1,1,Bitmap.Config.ARGB_8888);}
            @Override public void onShowCustomView(View view,CustomViewCallback callback){
                if(video!=null){callback.onCustomViewHidden();return;}
                video=view;videoCallback=callback;page.setVisibility(View.GONE);setBackgroundColor(Color.BLACK);
                addView(view,new FrameLayout.LayoutParams(-1,-1));immersive.accept(true);
            }
            @Override public void onHideCustomView(){exitVideo();}
        });
        page.addView(browser,new LinearLayout.LayoutParams(-1,0,1));
        load(path);handler.postDelayed(silencePhone,500);
    }
    static String normalize(String address){
        if(address==null||address.length()>8192)return null;
        String url=address.startsWith("/")?"https://m.youtube.com"+address:address;
        Uri uri=Uri.parse(url);
        if("https".equals(uri.getScheme())&&"youtu.be".equalsIgnoreCase(uri.getHost())){
            String id=uri.getLastPathSegment();if(id==null||!id.matches("[A-Za-z0-9_-]{6,64}"))return null;
            return "https://m.youtube.com/watch?v="+id;
        }
        return allowed(uri)?url:null;
    }
    static boolean videoUrl(String address){
        String url=normalize(address);if(url==null)return false;Uri uri=Uri.parse(url);
        String host=uri.getHost(),path=uri.getPath();
        if(host==null||!(host.equals("youtube.com")||host.endsWith(".youtube.com"))||path==null)return false;
        return (path.equals("/watch")&&uri.getQueryParameter("v")!=null)||path.startsWith("/shorts/")||path.startsWith("/live/");
    }
    void load(String address){String url=normalize(address);if(url!=null){lastForwarded="";browser.loadUrl(url);}}
    private static boolean allowed(Uri uri){
        if(!"https".equals(uri.getScheme()))return false;
        String host=uri.getHost();return host!=null&&(host.equals("youtube.com")||host.endsWith(".youtube.com")||host.equals("accounts.google.com")||host.equals("consent.google.com"));
    }
    boolean hasFullscreenVideo(){return video!=null;}
    private void exitVideo(){
        if(video==null)return;removeView(video);video=null;page.setVisibility(View.VISIBLE);setBackgroundColor(Color.rgb(239,248,255));
        WebChromeClient.CustomViewCallback callback=videoCallback;videoCallback=null;immersive.accept(false);if(callback!=null)callback.onCustomViewHidden();
    }
    void back(){if(video!=null){exitVideo();return;}if(browser.canGoBack()){browser.goBack();return;}close.run();}
    void pause(){browser.evaluateJavascript("document.querySelectorAll('video').forEach(v=>v.pause())",null);browser.onPause();}
    void resume(){browser.onResume();}
    void destroy(){handler.removeCallbacksAndMessages(null);android.webkit.CookieManager.getInstance().flush();exitVideo();browser.stopLoading();page.removeView(browser);browser.destroy();}
}
