package net.minecraft.util.math;
public final class Vec3d {
    public static final Vec3d ZERO = new Vec3d(0, 0, 0);
    public final double x, y, z;
    public Vec3d(double x, double y, double z) { this.x = x; this.y = y; this.z = z; }
    public Vec3d add(double a, double b, double c) { return new Vec3d(x + a, y + b, z + c); }
    public Vec3d add(Vec3d o) { return new Vec3d(x + o.x, y + o.y, z + o.z); }
    public Vec3d subtract(Vec3d o) { return new Vec3d(x - o.x, y - o.y, z - o.z); }
    public Vec3d multiply(double k) { return new Vec3d(x * k, y * k, z * k); }
    public double dotProduct(Vec3d o) { return x * o.x + y * o.y + z * o.z; }
    public Vec3d crossProduct(Vec3d o) { return new Vec3d(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x); }
    public double lengthSquared() { return x * x + y * y + z * z; }
    public double length() { return Math.sqrt(lengthSquared()); }
    public Vec3d normalize() { double l = length(); return l < 1e-5 ? ZERO : new Vec3d(x / l, y / l, z / l); }
    public double squaredDistanceTo(Vec3d o) { return subtract(o).lengthSquared(); }
    public double distanceTo(Vec3d o) { return subtract(o).length(); }
    public Vec3d lerp(Vec3d o, double k) { return new Vec3d(x + (o.x - x) * k, y + (o.y - y) * k, z + (o.z - z) * k); }
}
