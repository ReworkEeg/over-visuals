package dev.overvisuals.visual;

/** Поза жертвы (углы костей в радианах) на время отрисовки копии. Читается миксинами. */
public final class KillPose {
    public static boolean active;
    public static float walkPos, walkAmount;
    public static float headScale = 1f;
    public static final float[] HEAD = new float[3], RIGHT_ARM = new float[3], LEFT_ARM = new float[3],
            RIGHT_LEG = new float[3], LEFT_LEG = new float[3]; // pitch, yaw, roll

    static void set(float[] bone, double pitch, double yaw, double roll) {
        bone[0] = (float) pitch;
        bone[1] = (float) yaw;
        bone[2] = (float) roll;
    }
}
