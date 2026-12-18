package io.github.huhci.cineshelf;

import android.app.Application;

/** Holds application resources without retaining an Activity. */
public final class CineShelfApp extends Application {
    @Override public void onCreate() {
        super.onCreate();
        I18n.init(this);
    }
}
