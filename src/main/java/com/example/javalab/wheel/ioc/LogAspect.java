package com.example.javalab.wheel.ioc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 日志切面：在目标方法前后各记一条日志（相当于 @Around 通知） */
@MiniAspect
public class LogAspect {

    public static final List<String> LOGS = Collections.synchronizedList(new ArrayList<String>());

    public Object around(ProceedingInvocation invocation) throws Throwable {
        LOGS.add("【前置通知】准备调用 " + invocation.getTargetClass() + "." + invocation.getMethodName() + "()");
        Object result = invocation.proceed();
        LOGS.add("【后置通知】方法返回：" + result);
        return result;
    }
}
