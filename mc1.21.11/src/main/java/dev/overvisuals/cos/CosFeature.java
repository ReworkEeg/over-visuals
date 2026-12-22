package dev.overvisuals.cos;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;

/** Слой косметики поверх модели игрока. */
public class CosFeature extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {
    public CosFeature(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> ctx) {
        super(ctx);
    }

    @Override
    public void render(MatrixStack ms, net.minecraft.client.render.command.OrderedRenderCommandQueue queue, int light, PlayerEntityRenderState state, float limbAngle, float limbDistance) {
        dev.overvisuals.visual.HatSpot.record(ms, state, getContextModel());
        try {
            dev.overvisuals.compat.Deferred vcp = new dev.overvisuals.compat.Deferred();
            Cos.renderPlayer(Cos.copy(ms), vcp, light, state, getContextModel());
            vcp.submit(queue);
        } catch (Throwable t) {
            Cos.warn(t); // косметика не должна ронять игру
        }
    }
}
