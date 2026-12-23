package com.mori.notification;

import java.util.List;

/** Outbound push abstraction. {@link FcmPushSender} delivers through Firebase Cloud Messaging. */
public interface PushSender {

    void send(List<DeviceToken> devices, String title, String body, String deepLink);
}
