package com.xy.lucky.push.provider;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.AndroidNotification;
import com.google.firebase.messaging.ApnsConfig;
import com.google.firebase.messaging.Aps;
import com.google.firebase.messaging.ApsAlert;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.Notification;
import com.xy.lucky.push.config.PushProperties;
import com.xy.lucky.push.domain.PushDevicePo;
import com.xy.lucky.push.domain.PushTaskPo;
import com.xy.lucky.rpc.api.push.enums.PushChannel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.ByteArrayInputStream;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
public class FcmPushProvider implements PushProvider {

    private final PushProperties.Provider properties;
    private final PushPayloadFactory payloadFactory;
    private volatile FirebaseApp firebaseApp;

    public FcmPushProvider(PushProperties properties, PushPayloadFactory payloadFactory) {
        this.properties = properties.getFcm();
        this.payloadFactory = payloadFactory;
    }

    @Override
    public PushChannel channel() {
        return PushChannel.FCM;
    }

    @Override
    public boolean enabled() {
        return properties.isEnabled()
                && (StringUtils.hasText(properties.getCredentialsJson())
                || StringUtils.hasText(properties.getCredentialsPath())
                || StringUtils.hasText(System.getenv("GOOGLE_APPLICATION_CREDENTIALS")));
    }

    @Override
    public ProviderPushResult send(PushDevicePo device, PushTaskPo task) {
        if (!enabled()) {
            return ProviderPushResult.skipped("FCM 未启用");
        }
        if (!StringUtils.hasText(device.getToken())) {
            return ProviderPushResult.invalidToken("EMPTY_TOKEN", "FCM token is empty");
        }
        try {
            String messageId = FirebaseMessaging.getInstance(firebaseApp()).send(buildMessage(device, task), properties.isDryRun());
            return ProviderPushResult.sent(messageId);
        } catch (FirebaseMessagingException e) {
            MessagingErrorCode code = e.getMessagingErrorCode();
            if (code == MessagingErrorCode.UNREGISTERED || code == MessagingErrorCode.SENDER_ID_MISMATCH) {
                return ProviderPushResult.invalidToken(code.name(), e.getMessage());
            }
            return ProviderPushResult.failed(code == null ? "FCM_ERROR" : code.name(), e.getMessage());
        } catch (Exception e) {
            log.warn("FCM 推送失败: taskId={}, deviceId={}, err={}", task.getTaskId(), device.getDeviceId(), e.getMessage());
            return ProviderPushResult.failed("FCM_ERROR", e.getMessage());
        }
    }

    private Message buildMessage(PushDevicePo device, PushTaskPo task) {
        PushMessagePayload payload = payloadFactory.build(task, device);
        Message.Builder builder = Message.builder()
                .setToken(device.getToken())
                .putAllData(payload.data())
                .setAndroidConfig(buildAndroidConfig(payload))
                .setApnsConfig(buildApnsConfig(payload));
        if (!payload.silent()) {
            builder.setNotification(Notification.builder()
                    .setTitle(payload.title())
                    .setBody(payload.body())
                    .build());
        }
        return builder.build();
    }

    private AndroidConfig buildAndroidConfig(PushMessagePayload payload) {
        AndroidConfig.Builder builder = AndroidConfig.builder()
                .setTtl(TimeUnit.SECONDS.toMillis(payload.ttlSeconds()))
                .setPriority(payload.highPriority() ? AndroidConfig.Priority.HIGH : AndroidConfig.Priority.NORMAL);
        if (StringUtils.hasText(payload.collapseKey())) {
            builder.setCollapseKey(payload.collapseKey());
        }
        if (!payload.silent()) {
            AndroidNotification.Builder notification = AndroidNotification.builder()
                    .setTitle(payload.title())
                    .setBody(payload.body());
            if (StringUtils.hasText(properties.getClickAction())) {
                notification.setClickAction(properties.getClickAction());
            }
            builder.setNotification(notification.build());
        }
        return builder.build();
    }

    private ApnsConfig buildApnsConfig(PushMessagePayload payload) {
        Aps.Builder aps = Aps.builder();
        if (payload.silent()) {
            aps.setContentAvailable(true);
        } else {
            aps.setAlert(ApsAlert.builder()
                    .setTitle(payload.title())
                    .setBody(payload.body())
                    .build());
            if (StringUtils.hasText(properties.getSound())) {
                aps.setSound(properties.getSound());
            }
        }
        if (payload.badge() != null) {
            aps.setBadge(payload.badge());
        }
        ApnsConfig.Builder builder = ApnsConfig.builder()
                .putHeader("apns-priority", payload.silent() ? "5" : (payload.highPriority() ? "10" : "5"))
                .setAps(aps.build());
        if (StringUtils.hasText(payload.collapseKey())) {
            builder.putHeader("apns-collapse-id", payload.collapseKey());
        }
        return builder.build();
    }

    private FirebaseApp firebaseApp() throws Exception {
        if (firebaseApp != null) {
            return firebaseApp;
        }
        synchronized (this) {
            if (firebaseApp != null) {
                return firebaseApp;
            }
            String appName = "im-push-fcm-" + (StringUtils.hasText(properties.getProjectId()) ? properties.getProjectId() : "default");
            try {
                firebaseApp = FirebaseApp.getInstance(appName);
            } catch (IllegalStateException ignored) {
                FirebaseOptions.Builder builder = FirebaseOptions.builder().setCredentials(loadCredentials());
                if (StringUtils.hasText(properties.getProjectId())) {
                    builder.setProjectId(properties.getProjectId());
                }
                firebaseApp = FirebaseApp.initializeApp(builder.build(), appName);
            }
            return firebaseApp;
        }
    }

    private GoogleCredentials loadCredentials() throws Exception {
        if (StringUtils.hasText(properties.getCredentialsJson())) {
            try (InputStream input = new ByteArrayInputStream(properties.getCredentialsJson().getBytes(StandardCharsets.UTF_8))) {
                return GoogleCredentials.fromStream(input);
            }
        }
        if (StringUtils.hasText(properties.getCredentialsPath())) {
            try (InputStream input = new FileInputStream(properties.getCredentialsPath())) {
                return GoogleCredentials.fromStream(input);
            }
        }
        return GoogleCredentials.getApplicationDefault();
    }
}
