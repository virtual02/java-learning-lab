package com.example.javalab.wheel.aqs;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicIntegerFieldUpdater;
import java.util.concurrent.atomic.AtomicReferenceFieldUpdater;
import java.util.concurrent.locks.LockSupport;

/**
 * 简化版 AbstractQueuedSynchronizer：保留 state + CLH 双向队列 + CAS + park/unpark 的骨架，
 * 省略了中断、超时、共享模式与 Condition，便于对照 JDK 源码阅读。
 *
 * 模板方法：子类重写 tryAcquire / tryRelease，AQS 负责入队、挂起、唤醒。
 */
public abstract class MiniAQS {

    static final int CANCELLED = 1;
    static final int SIGNAL = -1;

    private volatile int state;
    private static final AtomicIntegerFieldUpdater<MiniAQS> STATE =
            AtomicIntegerFieldUpdater.newUpdater(MiniAQS.class, "state");

    private transient volatile Node head;
    private transient volatile Node tail;
    private static final AtomicReferenceFieldUpdater<MiniAQS, Node> HEAD =
            AtomicReferenceFieldUpdater.newUpdater(MiniAQS.class, Node.class, "head");
    private static final AtomicReferenceFieldUpdater<MiniAQS, Node> TAIL =
            AtomicReferenceFieldUpdater.newUpdater(MiniAQS.class, Node.class, "tail");
    private static final AtomicIntegerFieldUpdater<Node> WAIT_STATUS =
            AtomicIntegerFieldUpdater.newUpdater(Node.class, "waitStatus");

    private final AtomicInteger parkCount = new AtomicInteger();
    private final AtomicInteger unparkCount = new AtomicInteger();
    private final AtomicInteger queueLength = new AtomicInteger();
    private final AtomicInteger maxQueueLength = new AtomicInteger();

    /** 独占模式：尝试获取同步状态 */
    protected boolean tryAcquire(int arg) {
        throw new UnsupportedOperationException();
    }

    /** 独占模式：尝试释放同步状态，返回 true 表示完全释放、可以唤醒后继 */
    protected boolean tryRelease(int arg) {
        throw new UnsupportedOperationException();
    }

    protected final int getState() {
        return state;
    }

    protected final void setState(int newState) {
        state = newState;
    }

    protected final boolean compareAndSetState(int expect, int update) {
        return STATE.compareAndSet(this, expect, update);
    }

    // ===== 演示用钩子，子类可按需重写 =====
    protected void onQueued(Thread thread, int state, int queueLength) {
    }

    protected void onPark(Thread thread, int state, int queueLength) {
    }

    protected void onUnpark(Thread thread, int state, int queueLength) {
    }

    protected void onAcquired(Thread thread, int state, int queueLength) {
    }

    protected void onReleased(Thread thread, int state, int queueLength) {
    }

    public final int getQueueLength() {
        return queueLength.get();
    }

    public final int getMaxQueueLength() {
        return maxQueueLength.get();
    }

    public final int getParkCount() {
        return parkCount.get();
    }

    public final int getUnparkCount() {
        return unparkCount.get();
    }

    /** 独占模式获取：先 tryAcquire，失败则入队并挂起 */
    public final void acquire(int arg) {
        if (tryAcquire(arg)) {
            onAcquired(Thread.currentThread(), getState(), queueLength.get());
            return;
        }
        Node node = addWaiter();
        if (acquireQueued(node, arg)) {
            Thread.currentThread().interrupt();
        }
    }

    /** 独占模式释放：tryRelease 成功后唤醒后继 */
    public final boolean release(int arg) {
        if (tryRelease(arg)) {
            Node h = head;
            if (h != null && h.waitStatus != 0) {
                unparkSuccessor(h);
            }
            onReleased(Thread.currentThread(), getState(), queueLength.get());
            return true;
        }
        return false;
    }

    /** 队列中是否有前驱在等待（公平锁用） */
    protected final boolean hasQueuedPredecessors() {
        Node t = tail;
        Node h = head;
        Node s;
        return h != t && ((s = h.next) == null || s.thread != Thread.currentThread());
    }

    // ===== 入队 =====
    private Node addWaiter() {
        Node node = new Node(Thread.currentThread());
        Node pred = tail;
        if (pred != null) {
            node.prev = pred;
            if (compareAndSetTail(pred, node)) {
                pred.next = node;
                trackQueue(1);
                onQueued(node.thread, getState(), queueLength.get());
                return node;
            }
        }
        enq(node);
        onQueued(node.thread, getState(), queueLength.get());
        return node;
    }

    private Node enq(final Node node) {
        for (;;) {
            Node t = tail;
            if (t == null) {
                if (compareAndSetHead(new Node())) {
                    tail = head;
                }
            } else {
                node.prev = t;
                if (compareAndSetTail(t, node)) {
                    t.next = node;
                    trackQueue(1);
                    return t;
                }
            }
        }
    }

    // ===== 队列中自旋 / 挂起 / 获取 =====
    final boolean acquireQueued(final Node node, int arg) {
        boolean interrupted = false;
        try {
            for (;;) {
                final Node p = node.predecessor();
                if (p == head && tryAcquire(arg)) {
                    setHead(node);
                    p.next = null; // 断开旧 head，帮助 GC
                    onAcquired(Thread.currentThread(), getState(), queueLength.get());
                    return interrupted;
                }
                if (shouldParkAfterFailedAcquire(p, node) && parkAndCheckInterrupt(node)) {
                    interrupted = true;
                }
            }
        } catch (RuntimeException e) {
            cancelAcquire(node);
            throw e;
        }
    }

    private void setHead(Node node) {
        head = node;
        node.thread = null;
        node.prev = null;
        trackQueue(-1);
    }

    /** 挂起前先把前驱标记为 SIGNAL：告诉前驱“释放时记得唤醒我” */
    private static boolean shouldParkAfterFailedAcquire(Node pred, Node node) {
        int ws = pred.waitStatus;
        if (ws == SIGNAL) {
            return true;
        }
        if (ws > 0) {
            // 跳过已取消的前驱
            do {
                node.prev = pred = pred.prev;
            } while (pred.waitStatus > 0);
            pred.next = node;
        } else {
            compareAndSetWaitStatus(pred, ws, SIGNAL);
        }
        return false;
    }

    private boolean parkAndCheckInterrupt(Node node) {
        parkCount.incrementAndGet();
        onPark(node.thread, getState(), queueLength.get());
        LockSupport.park(this);
        return Thread.interrupted();
    }

    // ===== 释放与唤醒 =====
    private void unparkSuccessor(Node node) {
        int ws = node.waitStatus;
        if (ws < 0) {
            compareAndSetWaitStatus(node, ws, 0);
        }
        Node s = node.next;
        if (s == null || s.waitStatus > 0) {
            s = null;
            for (Node t = tail; t != null && t != node; t = t.prev) {
                if (t.waitStatus <= 0) {
                    s = t;
                }
            }
        }
        if (s != null) {
            unparkCount.incrementAndGet();
            onUnpark(s.thread, getState(), queueLength.get());
            LockSupport.unpark(s.thread);
        }
    }

    private void cancelAcquire(Node node) {
        if (node == null) {
            return;
        }
        node.thread = null;
        Node pred = node.prev;
        while (pred != null && pred.waitStatus > 0) {
            pred = pred.prev;
        }
        node.prev = pred;
        node.waitStatus = CANCELLED;
        if (tail == node) {
            compareAndSetTail(node, pred);
        }
        if (pred != null) {
            pred.next = node.next;
        }
        if (node.next != null) {
            node.next.prev = pred;
        }
        trackQueue(-1);
    }

    private void trackQueue(int delta) {
        int now = queueLength.addAndGet(delta);
        for (;;) {
            int max = maxQueueLength.get();
            if (now <= max || maxQueueLength.compareAndSet(max, now)) {
                break;
            }
        }
    }

    private boolean compareAndSetHead(Node update) {
        return HEAD.compareAndSet(this, null, update);
    }

    private boolean compareAndSetTail(Node expect, Node update) {
        return TAIL.compareAndSet(this, expect, update);
    }

    private static boolean compareAndSetWaitStatus(Node node, int expect, int update) {
        return WAIT_STATUS.compareAndSet(node, expect, update);
    }

    static final class Node {
        volatile int waitStatus;
        volatile Node prev;
        volatile Node next;
        volatile Thread thread;

        Node() {
        }

        Node(Thread thread) {
            this.thread = thread;
        }

        Node predecessor() {
            Node p = prev;
            if (p == null) {
                throw new NullPointerException();
            }
            return p;
        }
    }
}
