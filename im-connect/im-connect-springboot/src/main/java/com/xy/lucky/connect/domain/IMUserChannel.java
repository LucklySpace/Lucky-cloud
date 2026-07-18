package com.xy.lucky.connect.domain;

import com.xy.lucky.core.enums.IMDeviceType;
import io.netty.channel.Channel;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.function.BiConsumer;

/**
 * 单用户的三个固定设备组槽位。
 * <p>设备组是固定的 MOBILE/DESKTOP/WEB，使用三个 volatile 引用替代每用户一个 ConcurrentHashMap，
 * 单机百万用户时可避免百万个内部 Map、桶数组和节点对象。写入由 UserChannelMap 的外层 compute 串行化，
 * volatile 仅用于无锁读取可见性。</p>
 */
public final class IMUserChannel {

    private volatile Channel mobile;
    private volatile Channel desktop;
    private volatile Channel web;

    public Channel get(IMDeviceType.DeviceGroup group) {
        return switch (group) {
            case MOBILE -> mobile;
            case DESKTOP -> desktop;
            case WEB -> web;
        };
    }

    public Channel put(IMDeviceType.DeviceGroup group, Channel channel) {
        Channel previous = get(group);
        switch (group) {
            case MOBILE -> mobile = channel;
            case DESKTOP -> desktop = channel;
            case WEB -> web = channel;
        }
        return previous;
    }

    public Channel remove(IMDeviceType.DeviceGroup group) {
        return put(group, null);
    }

    public Channel removeIfSame(IMDeviceType.DeviceGroup group, Channel expected) {
        Channel current = get(group);
        if (current == expected) {
            put(group, null);
            return current;
        }
        return null;
    }

    public void removeOtherGroups(IMDeviceType.DeviceGroup retained,
                                  BiConsumer<IMDeviceType.DeviceGroup, Channel> removedConsumer) {
        removeOther(IMDeviceType.DeviceGroup.MOBILE, retained, removedConsumer);
        removeOther(IMDeviceType.DeviceGroup.DESKTOP, retained, removedConsumer);
        removeOther(IMDeviceType.DeviceGroup.WEB, retained, removedConsumer);
    }

    private void removeOther(IMDeviceType.DeviceGroup candidate,
                             IMDeviceType.DeviceGroup retained,
                             BiConsumer<IMDeviceType.DeviceGroup, Channel> removedConsumer) {
        if (candidate == retained) {
            return;
        }
        Channel removed = remove(candidate);
        if (removed != null) {
            removedConsumer.accept(candidate, removed);
        }
    }

    public Collection<Channel> snapshot() {
        Channel m = mobile;
        Channel d = desktop;
        Channel w = web;
        int size = (m == null ? 0 : 1) + (d == null ? 0 : 1) + (w == null ? 0 : 1);
        if (size == 0) {
            return Collections.emptyList();
        }
        if (size == 1) {
            return Collections.singletonList(m != null ? m : d != null ? d : w);
        }
        ArrayList<Channel> channels = new ArrayList<>(size);
        if (m != null) channels.add(m);
        if (d != null) channels.add(d);
        if (w != null) channels.add(w);
        return channels;
    }

    public int size() {
        return (mobile == null ? 0 : 1) + (desktop == null ? 0 : 1) + (web == null ? 0 : 1);
    }

    public boolean isEmpty() {
        return mobile == null && desktop == null && web == null;
    }
}
