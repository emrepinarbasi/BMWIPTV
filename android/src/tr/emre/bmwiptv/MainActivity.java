package tr.emre.bmwiptv;
import android.app.Activity;import android.os.Bundle;import android.view.View;import android.view.Window;
public class MainActivity extends Activity implements BmwScreen.Host {
 private BmwScreen screen;
 public Window window(){return getWindow();}public void content(View view){setContentView(view);}public boolean projected(){return false;}public void permissions(String[] names,int code){requestPermissions(names,code);}public void exit(){moveTaskToBack(true);}
 @Override public void onCreate(Bundle state){super.onCreate(state);screen=new BmwScreen(this,this);screen.create();sharedVideo(getIntent());}
 @Override protected void onNewIntent(android.content.Intent intent){super.onNewIntent(intent);setIntent(intent);sharedVideo(intent);}
 private void sharedVideo(android.content.Intent intent){
  if(intent==null||!android.content.Intent.ACTION_SEND.equals(intent.getAction()))return;
  String text=intent.getStringExtra(android.content.Intent.EXTRA_TEXT);if(text==null)return;
  java.util.regex.Matcher match=java.util.regex.Pattern.compile("https://[^\\s<>]+",java.util.regex.Pattern.CASE_INSENSITIVE).matcher(text);
  while(match.find()){String url=YouTubePanel.normalize(match.group());if(url!=null&&YouTubePanel.videoUrl(url)){screen.sharedYouTube(url);return;}}
 }
 @Override public void onBackPressed(){if(screen!=null)screen.back();}
 @Override public void onConfigurationChanged(android.content.res.Configuration config){super.onConfigurationChanged(config);if(screen!=null)screen.configurationChanged();}
 @Override protected void onPause(){if(screen!=null)screen.pause();super.onPause();}
 @Override protected void onResume(){super.onResume();if(screen!=null)screen.resume();}
 @Override protected void onDestroy(){if(screen!=null)screen.destroy();super.onDestroy();}
}
