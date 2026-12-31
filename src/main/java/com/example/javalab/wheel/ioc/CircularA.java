package com.example.javalab.wheel.ioc;

@MiniComponent
public class CircularA {

    @MiniAutowired
    private CircularB circularB;

    public String hello() {
        return "A@" + Integer.toHexString(System.identityHashCode(this));
    }
}
