package com.signalbooster.app.privilege;

interface ISignalPrivilegeService {
    int getUid();
    boolean reconnectCellularData();
    boolean reconnectWifi();
    int setAllowedNetworkTypes(long bitmask);
}
