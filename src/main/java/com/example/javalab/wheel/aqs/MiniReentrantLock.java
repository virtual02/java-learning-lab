package com.example.javalab.wheel.aqs;

/**
 * 基于 MiniAQS 实现的可重入互斥锁：state 记录重入次数，owner 记录持有线程，
 * 支持公平 / 非公平两种模式，并可注册监听器记录锁事件用于演示。
 */
public class MiniReentrantLock {

    public static final class Event {
        public final long t;
        public final String thread;
        public final String action;
        public final int state;
        public final int queueLength;

        Event(long t, String thread, String action, int state, int queueLength) {
            this.t = t;
            this.thread = thread;
            this.action = action;
            this.state = state;
            this.queueLength = queueLength;
        }
    }

    public interface EventListener {
        void onEvent(Event event);
    }

    private final Sync sync;
    private final long startNanos = System.nanoTime();
    private volatile EventListener listener;

    public MiniReentrantLock(boolean fair) {
        this.sync = fair ? new FairSync() : new NonfairSync();
    }

    public void setListener(EventListener listener) {
        this.listener = listener;
    }

    public void lock() {
        sync.acquire(1);
    }

    public void unlock() {
        int before = sync.getState();
        sync.release(1);
        if (before > 1) {
            // 重入场景：释放一次后仍持有锁，release 不会唤醒后继，这里补一条事件
            emit(Thread.currentThread(), "释放一次（仍持有，state=" + sync.getState() + "）", sync.getState(), sync.getQueueLength());
        }
    }

    public boolean tryLock() {
        return sync.tryAcquire(1);
    }

    public boolean isHeldByCurrentThread() {
        return sync.isHeldExclusively();
    }

    public int getHoldCount() {
        return sync.getHoldCount();
    }

    /** AQS 同步状态：ReentrantLock 中即重入次数 */
    public int getState() {
        return sync.getState();
    }

    public int getQueueLength() {
        return sync.getQueueLength();
    }

    public int getMaxQueueLength() {
        return sync.getMaxQueueLength();
    }

    public int getParkCount() {
        return sync.getParkCount();
    }

    public int getUnparkCount() {
        return sync.getUnparkCount();
    }

    private void emit(Thread t, String action, int state, int queueLength) {
        EventListener l = this.listener;
        if (l == null) {
            return;
        }
        l.onEvent(new Event((System.nanoTime() - startNanos) / 1_000_000L,
                t == null ? "?" : t.getName(), action, state, queueLength));
    }

    abstract class Sync extends MiniAQS {
        private Thread owner;

        final void setExclusiveOwnerThread(Thread t) {
            owner = t;
        }

        final Thread getExclusiveOwnerThread() {
            return owner;
        }

        final boolean isHeldExclusively() {
            return getExclusiveOwnerThread() == Thread.currentThread();
        }

        final int getHoldCount() {
            return isHeldExclusively() ? getState() : 0;
        }

        @Override
        protected final boolean tryRelease(int releases) {
            int c = getState() - releases;
            if (Thread.currentThread() != getExclusiveOwnerThread()) {
                throw new IllegalMonitorStateException("当前线程没有持有该锁");
            }
            boolean free = false;
            if (c == 0) {
                free = true;
                setExclusiveOwnerThread(null);
            }
            setState(c);
            return free;
        }

        /** 重入：同一线程再次获取时 state 递增 */
        final boolean reentrant(int acquires) {
            Thread current = Thread.currentThread();
            if (current == getExclusiveOwnerThread()) {
                int next = getState() + acquires;
                if (next < 0) {
                    throw new Error("Maximum lock count exceeded");
                }
                setState(next);
                return true;
            }
            return false;
        }

        @Override
        protected void onQueued(Thread t, int s, int q) {
            emit(t, "入队等待", s, q);
        }

        @Override
        protected void onPark(Thread t, int s, int q) {
            emit(t, "park 挂起", s, q);
        }

        @Override
        protected void onUnpark(Thread t, int s, int q) {
            emit(t, "unpark 唤醒", s, q);
        }

        @Override
        protected void onAcquired(Thread t, int s, int q) {
            emit(t, s == 1 ? "获得锁" : "重入（state=" + s + "）", s, q);
        }

        @Override
        protected void onReleased(Thread t, int s, int q) {
            emit(t, "释放锁", s, q);
        }
    }

    /** 非公平锁：lock() 时先直接 CAS 抢一次，不管队列里有没有人 */
    final class NonfairSync extends Sync {
        @Override
        protected boolean tryAcquire(int acquires) {
            Thread current = Thread.currentThread();
            if (getState() == 0 && compareAndSetState(0, acquires)) {
                setExclusiveOwnerThread(current);
                return true;
            }
            return reentrant(acquires);
        }
    }

    /** 公平锁：队列中有前驱等待时不抢，严格按 FIFO */
    final class FairSync extends Sync {
        @Override
        protected boolean tryAcquire(int acquires) {
            if (getState() == 0 && !hasQueuedPredecessors() && compareAndSetState(0, acquires)) {
                setExclusiveOwnerThread(Thread.currentThread());
                return true;
            }
            return reentrant(acquires);
        }
    }
}
