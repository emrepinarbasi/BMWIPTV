package tr.emre.bmwiptv;

import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.KeyEvent;
import com.google.android.apps.auto.sdk.CarActivity;

/** Projected display entry point using the same SDK interface as Fermata Auto. */
public final class BmwCarActivity extends CarActivity implements BmwScreen.Host {
    private BmwScreen screen;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        setIgnoreConfigChanges(0xFFFFFFFF);
        getCarUiController().getStatusBarController().hideAppHeader();
        getCarUiController().getMenuController().hideMenuButton();
        screen=new BmwScreen(this,this);screen.create();
    }
    public Window window(){return c();}
    public void content(View view){setContentView(view);}
    public boolean projected(){return true;}
    public void exit(){super.onBackPressed();}
    public void permissions(String[] names,int code){}
    @Override public void onConfigurationChanged(android.content.res.Configuration configuration){super.onConfigurationChanged(configuration);if(screen!=null)screen.configurationChanged();}
    @Override public void onBackPressed(){if(screen!=null)screen.back();}
    @Override public boolean onKeyDown(int code,KeyEvent event){
        if(code==KeyEvent.KEYCODE_BACK){if(event.getRepeatCount()==0)onBackPressed();return true;}
        return super.onKeyDown(code,event);
    }
    @Override public boolean onKeyUp(int code,KeyEvent event){
        return code==KeyEvent.KEYCODE_BACK||super.onKeyUp(code,event);
    }
    @Override public void onResume(){super.onResume();if(screen!=null)screen.resume();}
    @Override public void onPause(){if(screen!=null)screen.pause();super.onPause();}
    @Override public void onStop(){if(screen!=null)screen.stop();super.onStop();}
    @Override public void onDestroy(){if(screen!=null){screen.destroy();screen=null;}super.onDestroy();}
}
