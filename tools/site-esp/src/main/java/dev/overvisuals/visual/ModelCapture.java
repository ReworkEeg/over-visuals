package dev.overvisuals.visual;
import net.minecraft.util.math.Vec3d;
import java.util.List;
public final class ModelCapture {
    public static final class Vertex {
        public float x, y, z, u, v, nx, ny, nz;
        public Vec3d pos() { return new Vec3d(x, y, z); }
    }
    public record Part(String layer, List<Vertex[]> quads) { }
}
