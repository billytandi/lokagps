package com.lokagps.app.ipc;

import com.lokagps.app.ipc.IMockListener;

/**
 * Control surface exposed by MockService (:injector process) to the UI and notification actions.
 * All complex payloads are JSON strings to keep the binder contract stable.
 */
interface IMockController {
    void startSession(String configJson);
    void pause();
    void resume();
    void stop();
    void updateSpeed(double targetSpeedKmh);
    void setEnhanceRealism(boolean enabled);
    void setHoldAtEnd(boolean enabled);
    void updateRealismPercent(int percent);
    String getStateJson();
    String getActiveConfigJson();
    void registerListener(IMockListener listener);
    void unregisterListener(IMockListener listener);
}
