package com.example.javalab.wheel.ioc;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 手写 mini-Spring 容器：注解扫描 → 实例化 → 字段注入 → AOP 动态代理 → 单例池。
 * 用三级缓存解决单例字段注入的循环依赖，并把每一步记录下来供前端回放。
 */
public class MiniIocContainer {

    public static class Step {
        public int seq;
        public String type;
        public String bean;
        public String message;
    }

    public static class BeanInfo {
        public String name;
        public String className;
        public boolean proxied;
        public String deps;
    }

    public static class Result {
        public boolean success;
        public String error;
        public List<Step> steps;
        public List<BeanInfo> beans;
        public Map<String, Object> call;
    }

    private final boolean allowCircular;
    private final boolean enableAop;
    private final List<Step> steps = new ArrayList<Step>();

    /** beanName → 类 */
    private final Map<String, Class<?>> defs = new LinkedHashMap<String, Class<?>>();
    private final Map<String, Object> singletonObjects = new HashMap<String, Object>();      // 一级缓存：成品
    private final Map<String, Object> earlySingletonObjects = new HashMap<String, Object>(); // 二级缓存：半成品
    private final Map<String, Object> singletonFactories = new HashMap<String, Object>();    // 三级缓存：提前暴露的引用
    private final Set<String> creating = new LinkedHashSet<String>();                        // 正在创建的 Bean

    private Class<?> aspectClass;
    private Object aspectInstance;

    public MiniIocContainer(List<Class<?>> classes, boolean allowCircular, boolean enableAop) {
        this.allowCircular = allowCircular;
        this.enableAop = enableAop;
        for (Class<?> c : classes) {
            if (c.isAnnotationPresent(MiniAspect.class)) {
                this.aspectClass = c;
            } else if (c.isAnnotationPresent(MiniComponent.class)) {
                MiniComponent ann = c.getAnnotation(MiniComponent.class);
                String name = ann.value().isEmpty() ? decapitalize(c.getSimpleName()) : ann.value();
                defs.put(name, c);
            }
        }
    }

    public Result start() {
        Result r = new Result();
        r.steps = steps;
        try {
            LogAspect.LOGS.clear();
            step("REGISTER", "-", "扫描到 " + defs.size() + " 个组件：" + String.join("、", defs.keySet())
                    + (aspectClass != null && enableAop ? "；切面：" + aspectClass.getSimpleName() : "；AOP 未开启"));
            if (enableAop && aspectClass != null) {
                aspectInstance = aspectClass.newInstance();
            }
            for (String name : new ArrayList<String>(defs.keySet())) {
                getBean(name);
            }
            r.beans = infos();

            if (defs.containsKey("userServiceImpl")) {
                Object bean = getBean("userServiceImpl");
                UserService userService = (UserService) bean;
                String ret = userService.createOrder("小明");
                Map<String, Object> call = new LinkedHashMap<String, Object>();
                call.put("target", "userService.createOrder(\"小明\")");
                call.put("result", ret);
                List<String> logs;
                synchronized (LogAspect.LOGS) {
                    logs = new ArrayList<String>(LogAspect.LOGS);
                }
                call.put("logs", logs);
                r.call = call;
            }
            r.success = true;
        } catch (Throwable t) {
            r.success = false;
            r.error = t.getMessage() == null ? t.toString() : t.getMessage();
            r.beans = infos();
        }
        return r;
    }

    private Object getBean(String name) throws Exception {
        Object bean = singletonObjects.get(name);
        if (bean != null) {
            return bean;
        }
        Object early = earlySingletonObjects.get(name);
        if (early != null && allowCircular) {
            return early;
        }

        if (creating.contains(name)) {
            if (!allowCircular) {
                step("ERROR", name, "检测到循环依赖（" + String.join(" → ", creating) + " → " + name
                        + "），三级缓存已关闭 → 抛出 BeanCurrentlyInCreationException");
                throw new RuntimeException("BeanCurrentlyInCreationException：循环依赖 "
                        + String.join(" → ", creating) + " → " + name);
            }
            Object exposed = singletonFactories.get(name);
            if (exposed != null) {
                earlySingletonObjects.put(name, exposed);
                step("EARLY_REF", name, "在三级缓存 singletonFactories 找到提前暴露的引用，升级到二级缓存 earlySingletonObjects，直接返回早期对象 "
                        + name + "（它还没完成属性注入）");
                return exposed;
            }
        }

        Class<?> clazz = defs.get(name);
        if (clazz == null) {
            throw new RuntimeException("未找到 Bean 定义：" + name);
        }
        creating.add(name);
        Object instance = clazz.newInstance();
        step("INSTANTIATE", name, "反射调用无参构造器实例化 " + clazz.getSimpleName() + "（此时所有字段都是 null）");

        if (allowCircular) {
            singletonFactories.put(name, instance);
            step("EXPOSE_EARLY", name, "放入三级缓存 singletonFactories，提前暴露引用，供循环依赖使用");
        }

        for (Field f : clazz.getDeclaredFields()) {
            if (!f.isAnnotationPresent(MiniAutowired.class)) {
                continue;
            }
            String depName = resolveDepName(f.getType());
            Object dep = getBean(depName);
            boolean fromEarly = allowCircular && earlySingletonObjects.get(depName) == dep;
            f.setAccessible(true);
            f.set(instance, dep);
            step("INJECT", name, "注入字段 " + f.getName() + " ← " + depName
                    + (fromEarly ? "（拿到的是提前暴露的早期引用）" : "（拿到的是已完成初始化 / 已代理的成品）"));
        }

        Object finalBean = instance;
        if (enableAop && aspectInstance != null && clazz.getInterfaces().length > 0) {
            finalBean = createProxy(instance);
            step("PROXY", name, "命中切面 " + aspectClass.getSimpleName() + " → 用 JDK 动态代理包装为 "
                    + finalBean.getClass().getName());
        }

        singletonFactories.remove(name);
        earlySingletonObjects.remove(name);
        singletonObjects.put(name, finalBean);
        creating.remove(name);
        step("INIT", name, "完成初始化，放入一级缓存 singletonObjects（单例池）");
        return finalBean;
    }

    private String resolveDepName(Class<?> type) {
        for (Map.Entry<String, Class<?>> e : defs.entrySet()) {
            if (type.isAssignableFrom(e.getValue())) {
                return e.getKey();
            }
        }
        throw new RuntimeException("找不到类型为 " + type.getSimpleName() + " 的 Bean");
    }

    private Object createProxy(final Object target) {
        Class<?>[] interfaces = target.getClass().getInterfaces();
        return Proxy.newProxyInstance(getClass().getClassLoader(), interfaces, new InvocationHandler() {
            @Override
            public Object invoke(Object proxy, final Method method, final Object[] args) throws Throwable {
                if (method.getDeclaringClass() == Object.class) {
                    return method.invoke(target, args);
                }
                final Method m = method;
                final Object[] a = args;
                ProceedingInvocation invocation = new ProceedingInvocation() {
                    @Override
                    public Object proceed() throws Throwable {
                        try {
                            return m.invoke(target, a);
                        } catch (InvocationTargetException e) {
                            throw e.getCause();
                        }
                    }

                    @Override
                    public String getTargetClass() {
                        return target.getClass().getSimpleName();
                    }

                    @Override
                    public String getMethodName() {
                        return m.getName();
                    }
                };
                try {
                    Method around = aspectInstance.getClass().getMethod("around", ProceedingInvocation.class);
                    return around.invoke(aspectInstance, invocation);
                } catch (InvocationTargetException e) {
                    throw e.getCause();
                }
            }
        });
    }

    private List<BeanInfo> infos() {
        List<BeanInfo> list = new ArrayList<BeanInfo>();
        for (Map.Entry<String, Class<?>> e : defs.entrySet()) {
            Object bean = singletonObjects.get(e.getKey());
            if (bean == null) {
                continue;
            }
            BeanInfo info = new BeanInfo();
            info.name = e.getKey();
            info.className = e.getValue().getSimpleName();
            info.proxied = Proxy.isProxyClass(bean.getClass());
            List<String> deps = new ArrayList<String>();
            for (Field f : e.getValue().getDeclaredFields()) {
                if (f.isAnnotationPresent(MiniAutowired.class)) {
                    deps.add(f.getName());
                }
            }
            info.deps = String.join(", ", deps);
            list.add(info);
        }
        return list;
    }

    private void step(String type, String bean, String message) {
        Step s = new Step();
        s.seq = steps.size() + 1;
        s.type = type;
        s.bean = bean;
        s.message = message;
        steps.add(s);
    }

    private static String decapitalize(String s) {
        if (s == null || s.isEmpty()) {
            return s;
        }
        return Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }
}
