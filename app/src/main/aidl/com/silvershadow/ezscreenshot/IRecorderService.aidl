package com.silvershadow.ezscreenshot;

import android.view.SurfaceControl;

interface IRecorderService {
    void destroy() = 16777114;

    // Records the screen into the given read-write file. Returns quickly; throws IllegalStateException
    // with "code: reason" when it cannot start.
    void start(in ParcelFileDescriptor output, int fps, int maxSeconds) = 2;

    // Asks the recording to finish and returns at once.
    void stop() = 3;

    // "phase|elapsedMs|frames|fps|reason|lowestMemoryMb|detail"
    // phase is idle, recording, finishing, done or failed.
    String status() = 4;

    // Before start(): prepare capture with the supplied app-owned overlay layer excluded.
    // False means this API cannot exclude it; caller keeps Stop visible and warns the user.
    boolean excludeOverlay(in @nullable SurfaceControl overlay) = 5;

    // Stops sampling immediately. Acknowledges that no subsequent screen image can be encoded,
    // so the app may restore its toolbar while the encoder/file is still being finalized.
    boolean stopCapture() = 6;
}
