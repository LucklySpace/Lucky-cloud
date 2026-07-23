package com.xy.lucky.live.util;

import java.util.concurrent.ThreadFactory;

/**
 * 守护线程工厂：给线程命名（便于排障）并设为 daemon，进程退出不被这些后台线程挂住。
 * im-live 里所有脱离 Netty 事件循环的执行器（超时调度、状态帧下发、落库归档）都用它建线程。
 */
public final class Daemons {

    private Daemons() {
    }

    public static ThreadFactory factory(String name) {
        return runnable -> {
            Thread thread = new Thread(runnable, name);
            thread.setDaemon(true);
            return thread;
        };
    }
}
