package com.xy.lucky.push.rpc;

import com.xy.lucky.push.service.PushDeviceService;
import com.xy.lucky.push.service.PushTaskService;
import com.xy.lucky.rpc.api.push.PushRpcService;
import com.xy.lucky.rpc.api.push.dto.OfflinePushCommand;
import com.xy.lucky.rpc.api.push.dto.PushDeviceRegisterCommand;
import com.xy.lucky.rpc.api.push.dto.PushDeviceUnregisterCommand;
import com.xy.lucky.rpc.api.push.dto.PushSendResult;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.util.StringUtils;

@DubboService
public class PushRpcServiceImpl implements PushRpcService {

    private final PushDeviceService pushDeviceService;
    private final PushTaskService pushTaskService;

    public PushRpcServiceImpl(PushDeviceService pushDeviceService, PushTaskService pushTaskService) {
        this.pushDeviceService = pushDeviceService;
        this.pushTaskService = pushTaskService;
    }

    @Override
    public void registerDevice(PushDeviceRegisterCommand command) {
        if (command == null || !StringUtils.hasText(command.getUserId())) {
            return;
        }
        pushDeviceService.register(command);
    }

    @Override
    public void unregisterDevice(PushDeviceUnregisterCommand command) {
        if (command == null || !StringUtils.hasText(command.getUserId())) {
            return;
        }
        pushDeviceService.unregister(command);
    }

    @Override
    public PushSendResult triggerOfflinePush(OfflinePushCommand command) {
        return pushTaskService.enqueueOffline(command);
    }
}
