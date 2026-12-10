package tr.emre.bmwiptv;
import android.app.Activity;import android.os.Bundle;import android.view.View;import android.view.Window;
/** Debug-only projection lifecycle simulator, never packaged in release. */
public final class ProjectionHarnessActivity extends Activity implements BmwScreen.Host {
 private BmwScreen screen;public Window window(){return getWindow();}public void content(View v){setContentView(v);}public boolean projected(){return true;}public void permissions(String[] n,int c){}public void exit(){finish();}
 @Override public void onCreate(Bundle b){super.onCreate(b);screen=new BmwScreen(this,this);screen.create();screen.resume();}
 @Override public void onBackPressed(){screen.back();}
 @Override public void onDestroy(){screen.stop();screen.destroy();super.onDestroy();}
}
