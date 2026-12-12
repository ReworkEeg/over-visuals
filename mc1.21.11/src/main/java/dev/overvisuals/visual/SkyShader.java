package dev.overvisuals.visual;

/** На 1.21.11 шейдерные небеса пока не работают. */
public final class SkyShader {
    private SkyShader() { }
    public static final int FIRST = 2;
    public static boolean active() { return false; }
    public static boolean dark() { return false; }
    public static void render() { }
}
