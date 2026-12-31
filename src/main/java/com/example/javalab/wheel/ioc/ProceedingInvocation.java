package com.example.javalab.wheel.ioc;

/** 供切面调用的连接点：proceed() 执行目标方法 */
public interface ProceedingInvocation {
    Object proceed() throws Throwable;

    String getTargetClass();

    String getMethodName();
}
