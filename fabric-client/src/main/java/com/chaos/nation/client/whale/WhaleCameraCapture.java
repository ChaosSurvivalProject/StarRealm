package com.chaos.nation.client.whale;

/** 相机世界坐标捕获（由 WhaleCameraMixin 每帧写入，渲染器读取）。线程安全用 volatile。 */
public final class WhaleCameraCapture {
    private static volatile double x, y, z;

    public static void set(double nx, double ny, double nz) {
        x = nx; y = ny; z = nz;
    }

    public static double x() { return x; }
    public static double y() { return y; }
    public static double z() { return z; }

    private WhaleCameraCapture() {}
}
