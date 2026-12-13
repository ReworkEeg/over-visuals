package dev.overvisuals.visual;

import dev.overvisuals.core.Modules;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.util.math.MathHelper;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Item Physics: выпавшие предметы кувыркаются в полёте (быстрее - чем быстрее летят),
 * не подпрыгивают и не крутятся на земле, а плавно ложатся плашмя (блоки - на грань).
 */
public final class ItemPhysics {
    private ItemPhysics() {}

    /** Данные, которые миксин кладёт в состояние отрисовки предмета. */
    public interface State {
        void ov$set(boolean on, float angle, float rest, boolean block, float yaw);
        boolean ov$on();
        float ov$angle();
        float ov$rest();
        boolean ov$block();
        float ov$yaw();
    }

    /** {угол, "лежит" 0..1, время последнего кадра}. */
    private static final Map<Integer, float[]> DATA = new HashMap<>();
    private static long lastClean;
    /** Состояние, которое сейчас рисуется (рисование идёт в одном потоке). */
    public static State current;

    public static boolean on() { return Modules.ITEM_PHYSICS.enabled; }

    public static void update(ItemEntity e, State st) {
        if (!on()) {
            st.ov$set(false, 0, 0, false, 0);
            return;
        }
        long now = System.nanoTime();
        float[] d = DATA.computeIfAbsent(e.getId(), k -> new float[]{(e.getId() * 37) % 360, 0, now / 1e9f % 100000});
        float t = now / 1e9f % 100000;
        float dt = MathHelper.clamp(t - d[2], 0, 0.1f);
        d[2] = t;
        boolean block = e.getStack().getItem() instanceof BlockItem;
        boolean flat = Modules.ITEM_PHYSICS.on("flat");
        boolean ground = e.isOnGround() || (e.getVelocity().lengthSquared() < 1e-4 && !e.isTouchingWater());
        float step = block || !flat ? 90 : 180, target0 = block || !flat ? 0 : 90;
        if (!ground) {
            double v = e.getVelocity().length();
            float speed = (float) MathHelper.clamp(v * 9, 0.35, 2.2);
            if (e.isTouchingWater()) speed *= 0.3f;
            d[0] += dt * 420 * speed * Modules.ITEM_PHYSICS.f("spin") / 100f;
            d[1] = Math.max(0, d[1] - dt * 4);
        } else {
            // доворачиваем до ближайшего устойчивого положения
            float target = Math.round((d[0] - target0) / step) * step + target0;
            d[0] += (target - d[0]) * Math.min(1, dt * 14);
            d[1] = Math.min(1, d[1] + dt * 5);
        }
        d[0] %= 360 * 64;
        float yaw = (e.getId() * 73.13f) % 360;
        st.ov$set(true, d[0], d[1], block || !flat, yaw);
        if (now - lastClean > 5_000_000_000L) {
            lastClean = now;
            float limit = t - 5;
            for (Iterator<float[]> it = DATA.values().iterator(); it.hasNext(); ) if (it.next()[2] < limit) it.remove();
        }
    }

    /** Высота центра: без подпрыгивания, у лежащего плашмя - почти у земли. */
    public static float y(float vanillaY, float age, float uniqueOffset) {
        State s = current;
        if (s == null || !s.ov$on()) return vanillaY;
        float bob = MathHelper.sin(age / 10.0F + uniqueOffset) * 0.1F + 0.1F;
        float base = vanillaY - bob;
        if (s.ov$block()) return base;
        return MathHelper.lerp(s.ov$rest(), base, 0.035f);
    }

    /** Поворот вокруг вертикали: свой у каждого предмета и неподвижный. */
    public static float yaw(float vanilla) {
        State s = current;
        if (s == null || !s.ov$on()) return vanilla;
        return s.ov$yaw() * MathHelper.RADIANS_PER_DEGREE;
    }

    /** Кувырок вокруг горизонтальной оси (на земле - лёжа). */
    public static org.joml.Quaternionf tumble() {
        State s = current;
        if (s == null || !s.ov$on()) return null;
        return new org.joml.Quaternionf().rotationX(s.ov$angle() * MathHelper.RADIANS_PER_DEGREE);
    }
}
