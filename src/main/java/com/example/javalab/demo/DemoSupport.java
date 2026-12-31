package com.example.javalab.demo;

/**
 * 演示接口的参数收敛工具：把前端传来的值限制在安全范围内，避免拖垮演示服务。
 */
public final class DemoSupport {

    private DemoSupport() {
    }

    public static int clamp(Object raw, int def, int min, int max) {
        int v = def;
        if (raw instanceof Number) {
            v = ((Number) raw).intValue();
        } else if (raw != null) {
            try {
                v = (int) Math.round(Double.parseDouble(String.valueOf(raw)));
            } catch (Exception ignore) {
                v = def;
            }
        }
        return Math.max(min, Math.min(max, v));
    }

    public static long clampLong(Object raw, long def, long min, long max) {
        long v = def;
        if (raw instanceof Number) {
            v = ((Number) raw).longValue();
        } else if (raw != null) {
            try {
                v = Math.round(Double.parseDouble(String.valueOf(raw)));
            } catch (Exception ignore) {
                v = def;
            }
        }
        return Math.max(min, Math.min(max, v));
    }
}
