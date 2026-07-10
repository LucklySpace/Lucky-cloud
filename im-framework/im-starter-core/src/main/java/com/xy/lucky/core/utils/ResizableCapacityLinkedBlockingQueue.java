package com.xy.lucky.core.utils;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 可调整容量的任务队列
 *
 * @param <E>
 */
public class ResizableCapacityLinkedBlockingQueue<E> extends LinkedBlockingQueue<E> {
    private final ReentrantLock lock = new ReentrantLock();
    private final Condition notFull = lock.newCondition();
    private volatile int capacity;

    public ResizableCapacityLinkedBlockingQueue(int initialCapacity) {
        super();
        if (initialCapacity <= 0) {
            throw new IllegalArgumentException("Capacity must be positive");
        }
        this.capacity = initialCapacity;
    }

    public void setCapacity(int newCapacity) {
        lock.lock();
        try {
            if (newCapacity <= 0) throw new IllegalArgumentException("Capacity must be positive");
            int oldCapacity = this.capacity;
            this.capacity = newCapacity;
            if (newCapacity > oldCapacity) {
                notFull.signalAll();
            }
        } finally {
            lock.unlock();
        }
    }

    @Override
    public boolean offer(E e) {
        if (e == null) throw new NullPointerException();
        lock.lock();
        try {
            while (size() >= capacity) {
                if (!notFull.await(10, TimeUnit.MILLISECONDS)) {
                    return false;
                }
            }
            return super.offer(e);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return false;
        } finally {
            lock.unlock();
        }
    }

    @Override
    public boolean offer(E e, long timeout, TimeUnit unit) throws InterruptedException {
        if (e == null) {
            throw new NullPointerException();
        }
        long nanos = unit.toNanos(timeout);
        lock.lockInterruptibly();
        try {
            while (size() >= capacity) {
                if (nanos <= 0L) {
                    return false;
                }
                nanos = notFull.awaitNanos(nanos);
            }
            return super.offer(e);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void put(E e) throws InterruptedException {
        if (e == null) throw new NullPointerException();
        lock.lock();
        try {
            while (size() >= capacity) {
                notFull.await();
            }
            super.put(e);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public E take() throws InterruptedException {
        E item = super.take();
        signalNotFull();
        return item;
    }

    @Override
    public E poll() {
        E item = super.poll();
        if (item != null) {
            signalNotFull();
        }
        return item;
    }

    @Override
    public E poll(long timeout, TimeUnit unit) throws InterruptedException {
        E item = super.poll(timeout, unit);
        if (item != null) {
            signalNotFull();
        }
        return item;
    }

    @Override
    public boolean remove(Object o) {
        boolean removed = super.remove(o);
        if (removed) {
            signalNotFull();
        }
        return removed;
    }

    @Override
    public int remainingCapacity() {
        return Math.max(capacity - size(), 0);
    }

    public int capacity() {
        return capacity;
    }

    private void signalNotFull() {
        lock.lock();
        try {
            if (size() < capacity) {
                notFull.signal();
            }
        } finally {
            lock.unlock();
        }
    }
}
