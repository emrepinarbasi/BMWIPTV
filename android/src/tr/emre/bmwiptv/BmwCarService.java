package tr.emre.bmwiptv;

import com.google.android.apps.auto.sdk.CarActivity;
import com.google.android.apps.auto.sdk.CarActivityService;

public final class BmwCarService extends CarActivityService {
    @Override public Class<? extends CarActivity> getCarActivity(){return BmwCarActivity.class;}
}
