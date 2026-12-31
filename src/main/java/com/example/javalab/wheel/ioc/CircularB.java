package com.example.javalab.wheel.ioc;

@MiniComponent
public class CircularB {

    @MiniAutowired
    private CircularA circularA;

    public String hello() {
        return "B@" + Integer.toHexString(System.identityHashCode(this));
    }
}
