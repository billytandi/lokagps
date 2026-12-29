package com.lokagps.app.ipc;

import com.lokagps.app.ipc.IEngineCallback;

/**
 * Simulation engine owned by the :engine process and driven by MockService (:injector).
 */
interface IEngineService {
    void setCallback(IEngineCallback callback);
    void start(String configJson);
    void recover();
    void pause();
    void resume();
    void stop();
    void updateSpeed(double targetSpeedKmh);
    void setEnhanceRealism(boolean enabled);
    void setHoldAtEnd(boolean enabled);
    void updateRealismPercent(int percent);
    String getStateJson();
}
