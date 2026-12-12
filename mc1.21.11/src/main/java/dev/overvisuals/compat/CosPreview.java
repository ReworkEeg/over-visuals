package dev.overvisuals.compat;

import dev.overvisuals.cos.Cos;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.render.SpecialGuiElementRenderer;
import net.minecraft.client.gui.render.state.special.SpecialGuiElementRenderState;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Quaternionf;

import java.util.List;

/**
 * 3D-превью вещей гардероба для 1.21.11: интерфейс там рисуется отложенно, поэтому все модели
 * кадра рисуются за один проход в отдельную текстуру размером с экран (как книга в столе зачарований).
 */
public final class CosPreview {
    private CosPreview() {}

    /** Одна модель: центр и полуразмер в пикселях окна, время для покачивания. */
    public record Item(Cos.Entry entry, float cx, float cy, float half, double time) {}

    public record State(List<Item> items, int x1, int y1, int x2, int y2, float scale,
                        ScreenRect scissorArea, ScreenRect bounds) implements SpecialGuiElementRenderState {
        public State(List<Item> items, int w, int h) {
            this(items, 0, 0, w, h, 1f, null, SpecialGuiElementRenderState.createBounds(0, 0, w, h, null));
        }
    }

    public static final class Renderer extends SpecialGuiElementRenderer<State> {
        public Renderer(VertexConsumerProvider.Immediate immediate) {
            super(immediate);
        }

        @Override
        public Class<State> getElementClass() {
            return State.class;
        }

        @Override
        protected float getYOffset(int height, int windowScaleFactor) {
            return 0; // начало координат - верх текстуры
        }

        @Override
        protected void render(State st, MatrixStack ms) {
            MinecraftClient mc = MinecraftClient.getInstance();
            mc.gameRenderer.getDiffuseLighting().setShaderLights(DiffuseLighting.Type.ENTITY_IN_UI);
            float ws = (float) mc.getWindow().getScaleFactor();
            ms.scale(1f / ws, 1f / ws, 1f / ws); // дальше - пиксели окна
            ms.translate(-(st.x2() - st.x1()) * ws / 2f, 0, 0); // к левому верхнему углу
            for (Item it : st.items()) {
                float[] b = Cos.bounds(it.entry());
                float ext = Math.max(b[2] - b[0], b[3] - b[1]) / 16f;
                float k = it.half() * 2 / Math.max(0.05f, ext);
                ms.push();
                ms.translate(it.cx(), it.cy(), 0);
                ms.scale(k, k, -k);
                ms.multiply(new Quaternionf().rotationX(-0.25f).rotateY((float) (Math.PI + 0.5 + Math.sin(it.time()) * 0.6)));
                ms.translate(-(b[0] + b[2]) / 32f, -(b[1] + b[3]) / 32f, 0);
                try {
                    Cos.preview(Cos.copy(ms), vertexConsumers, it.entry(), 0xF000F0);
                } catch (Throwable t) {
                    Cos.warn(t);
                }
                vertexConsumers.draw();
                ms.pop();
            }
        }

        @Override
        protected String getName() {
            return "overvisuals cosmetics";
        }
    }
}
