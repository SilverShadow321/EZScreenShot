package com.silvershadow.ezscreenshot;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Process;
import android.os.ResultReceiver;
import java.io.InputStream;
import java.util.ArrayList;

/** Test APK only; deliberately platform-only so it runs independently of the target's Kotlin runtime. */
public class ShareProbeActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ResultReceiver receiver = getIntent().getParcelableExtra("result");
        Bundle reply = new Bundle();
        reply.putInt("uid", Process.myUid());
        boolean ok = false;
        try {
            ArrayList<Uri> uris;
            if (Intent.ACTION_SEND_MULTIPLE.equals(getIntent().getAction())) {
                uris = getIntent().getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            } else {
                uris = new ArrayList<>();
                Uri uri = getIntent().getParcelableExtra(Intent.EXTRA_STREAM);
                if (uri != null) uris.add(uri);
            }
            if (uris == null || uris.isEmpty() || uris.size() > 20) throw new IllegalArgumentException();
            long[] sizes = new long[uris.size()];
            byte[] buffer = new byte[8192];
            ok = true;
            for (int i = 0; i < uris.size(); i++) {
                Uri uri = uris.get(i);
                if (!"content".equals(uri.getScheme())) throw new IllegalArgumentException();
                try (InputStream input = getContentResolver().openInputStream(uri)) {
                    int read;
                    while ((read = input.read(buffer)) >= 0) sizes[i] += read;
                }
                ok &= sizes[i] > 0;
            }
            reply.putLongArray("sizes", sizes);
        } catch (Exception ignored) { ok = false; }
        if (receiver != null) receiver.send(ok ? RESULT_OK : RESULT_CANCELED, reply);
        finish();
    }
}
