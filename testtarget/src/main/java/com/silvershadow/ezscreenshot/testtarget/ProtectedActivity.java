package com.silvershadow.ezscreenshot.testtarget;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.TextView;

/** Deliberately protected, non-sensitive fixture. Never bundled in the delivery app. */
public class ProtectedActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        TextView text = new TextView(this);
        text.setGravity(Gravity.CENTER);
        text.setTextColor(Color.WHITE);
        text.setTextSize(28);
        text.setBackgroundColor(Color.rgb(36, 82, 124));
        text.setText("Protected capture test\n\nDemo data only");
        setContentView(text);
    }
}
