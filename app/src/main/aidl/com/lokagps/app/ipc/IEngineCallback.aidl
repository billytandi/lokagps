package com.lokagps.app.ipc;

oneway interface IEngineCallback {
    void onState(String stateJson);
}
