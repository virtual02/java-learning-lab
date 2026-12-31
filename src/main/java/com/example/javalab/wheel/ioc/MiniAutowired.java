package com.example.javalab.wheel.ioc;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** 标记需要容器注入的字段（相当于 @Autowired） */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface MiniAutowired {
}
