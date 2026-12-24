package dev.overvisuals.compat;

import dev.overvisuals.cos.Cos;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.render.SpecialGuiElementRenderer;
import net.minecraft.client.gui.render.state.special.SpecialGuiElementRenderState;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;

import java.util.List;

/**
 * 3D-превью вещей гардероба для 1.21.11: интерфейс там рисуется отложенно, поэтому все модели
 * кадра рисуются за один проход в отдельную текстуру размером с экран (как книга в столе зачарований).
 */
public final class CosPreview {
    private CosPreview() {}

    /** Одна модель: центр и полуразмер в пикселях окна, время для покачивания. */
    public record Item(Cos.Entry entry, float cx, float cy, float w, float h, double time) {}

    public record State(List<Item> items, java.util.function.BiConsumer<MatrixStack, VertexConsumerProvider> extra, int x1, int y1, int x2, int y2, float scale,
                        ScreenRect scissorArea, ScreenRect bounds) implements SpecialGuiElementRenderState {
        public State(List<Item> items, int w, int h) { this(items, null, w, h); }

        /** extra рисует что угодно своё в пикселях окна (персонаж меню). */
        public State(List<Item> items, java.util.function.BiConsumer<MatrixStack, VertexConsumerProvider> extra, int w, int h) {
            this(items, extra, 0, 0, w, h, 1f, null, SpecialGuiElementRenderState.createBounds(0, 0, w, h, null));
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
            ms.scale(1f / ws, 1f / ws, -1f / ws); // дальше - пиксели окна; ось Z уже перевёрнута игрой - возвращаем как в 1.21.4
            ms.translate(-(st.x2() - st.x1()) * ws / 2f, 0, 0); // к левому верхнему углу
            if (st.extra() != null) {
                st.extra().accept(ms, vertexConsumers);
                vertexConsumers.draw();
            }
            for (Item it : st.items()) {
                ms.push();
                ms.translate(it.cx(), it.cy(), 0);
                Cos.fit(ms, it.entry(), it.w(), it.h(), it.time());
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
