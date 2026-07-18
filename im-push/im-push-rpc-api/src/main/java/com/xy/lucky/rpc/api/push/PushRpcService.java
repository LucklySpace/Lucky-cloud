package com.xy.lucky.rpc.api.push;

import com.xy.lucky.rpc.api.push.dto.OfflinePushCommand;
import com.xy.lucky.rpc.api.push.dto.PushDeviceRegisterCommand;
import com.xy.lucky.rpc.api.push.dto.PushDeviceUnregisterCommand;
import com.xy.lucky.rpc.api.push.dto.PushSendResult;

public interface PushRpcService {

    void registerDevice(PushDeviceRegisterCommand command);

    void unregisterDevice(PushDeviceUnregisterCommand command);

    PushSendResult triggerOfflinePush(OfflinePushCommand command);
}
