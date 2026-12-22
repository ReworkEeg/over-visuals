package dev.overvisuals.mixin;

import dev.overvisuals.ui.LoadScreen;
import dev.overvisuals.ui.Preload;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.SplashOverlay;
import net.minecraft.resource.ResourceReload;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.IntSupplier;

/** Свой экран загрузки вместо красного; держится, пока не прогрузятся модули мода. */
@Mixin(SplashOverlay.class)
public class SplashOverlayMixin {
    @Shadow @Final private ResourceReload reload;
    @Shadow @Final private boolean reloading;
    @Shadow private float progress;
    @Shadow private long reloadCompleteTime;
    @Shadow private long reloadStartTime;

    @Redirect(method = {"render", "tick"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/resource/ResourceReload;isComplete()Z"))
    private boolean overvisuals$hold(ResourceReload r) { return r.isComplete() && (reloading || Preload.advance()); }

    @Redirect(method = "render", at = @At(value = "INVOKE", target = "Ljava/util/function/IntSupplier;getAsInt()I"))
    private int overvisuals$color(IntSupplier s) { return LoadScreen.BG; }

    @Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/DrawContext;drawTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIFFIIIIIII)V"))
    private void overvisuals$logo(DrawContext c, com.mojang.blaze3d.pipeline.RenderPipeline f, net.minecraft.util.Identifier id, int x, int y, float u, float v,
                                  int w, int h, int rw, int rh, int tw, int th, int color) { }

    @Inject(method = "renderProgressBar", at = @At("HEAD"), cancellable = true)
    private void overvisuals$bar(DrawContext c, int x0, int y0, int x1, int y1, float a, CallbackInfo ci) { ci.cancel(); }

    @Inject(method = "render", at = @At("TAIL"))
    private void overvisuals$draw(DrawContext ctx, int mx, int my, float delta, CallbackInfo ci) {
        long now = net.minecraft.util.Util.getMeasuringTimeMs();
        float a = 1;
        if (reloadCompleteTime > -1) a = 1 - Math.max(0, Math.min(1, (now - reloadCompleteTime) / 1000f - 1));
        else if (reloading && reloadStartTime > -1) a = Math.max(0.15f, Math.min(1, (now - reloadStartTime) / 500f));
        LoadScreen.render(ctx, a, reloading ? progress : progress * 0.6f + Preload.progress() * 0.4f,
                reloading || !reload.isComplete() ? "Ресурсы игры" : Preload.label());
    }
}
