package tr.emre.bmwiptv;
import android.content.Context;
/** One server and playback owner for the phone and projected display. */
final class BmwRuntime {
    private static AppServer server;
    private static int clients;
    private static BmwScreen playback;
    private static volatile BmwScreen car;
    static AppServer acquire(Context context)throws Exception{
        if(server==null){AppServer candidate=new AppServer(context.getApplicationContext());try{candidate.start(15000,false);}catch(Exception e){candidate.stop();throw e;}server=candidate;}
        clients++;return server;
    }
    static void release(){if(clients>0&&--clients==0){server.stop();server=null;playback=null;car=null;}}
    static BmwScreen car(){return car;}
    static void attachCar(BmwScreen screen){if(playback!=null&&playback!=screen)playback.relinquishPlayback();car=screen;}
    static void detachCar(BmwScreen screen){if(car==screen)car=null;}
    static boolean claim(BmwScreen screen){if(car!=null&&car!=screen)return false;if(playback!=null&&playback!=screen)playback.relinquishPlayback();playback=screen;return true;}
    static boolean owns(BmwScreen screen){return playback==screen;}
    static void releaseOwner(BmwScreen screen){if(playback==screen)playback=null;}
}
