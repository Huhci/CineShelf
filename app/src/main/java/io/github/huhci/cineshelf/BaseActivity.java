package io.github.huhci.cineshelf;

import android.app.Activity;
import android.content.Context;

/** Activity base that applies the in-app appearance before any resource is inflated. */
public abstract class BaseActivity extends Activity {

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(ThemeManager.wrap(newBase));
    }
}
