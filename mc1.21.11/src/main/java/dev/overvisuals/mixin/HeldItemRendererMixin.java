package dev.overvisuals.mixin;

import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.entity.LivingEntity;
import net.minecraft.registry.tag.ItemTags;
import dev.overvisuals.visual.Weapons;

@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {
    @org.spongepowered.asm.mixin.Shadow
    private void renderArmHoldingItem(MatrixStack matrices, net.minecraft.client.render.command.OrderedRenderCommandQueue consumers, int light, float equip, float swing, net.minecraft.util.Arm arm) { throw new AssertionError(); }

    private static final String TARGET = "renderFirstPersonItem";

    /** Режим "Сам машина": рук от первого лица нет. */
    @Inject(method = "renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/network/ClientPlayerEntity;I)V",
            at = @At("HEAD"), cancellable = true)
    private void overvisuals$carHands(float tickDelta, MatrixStack matrices, net.minecraft.client.render.command.OrderedRenderCommandQueue consumers,
                                      net.minecraft.client.network.ClientPlayerEntity player, int light, CallbackInfo ci) {
        if (dev.overvisuals.car.Cars.hidePlayer()) ci.cancel();
    }

    /** Для своих анимаций отключаем обычный взмах. */
    @ModifyVariable(method = TARGET, at = @At("HEAD"), ordinal = 2, argsOnly = true)
    private float overvisuals$noVanillaSwing(float swing, AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand, float swing2, ItemStack item) {
        return dev.overvisuals.visual.LiveHands.strike(item) ? 0f : Modules.SWING.enabled && Modules.SWING.i("mode") > 0 ? 0f : swing;
    }

    @Inject(method = TARGET, at = @At("HEAD"))
    private void overvisuals$transform(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand,
                                       float swing, ItemStack item, float equip, MatrixStack matrices,
                                       net.minecraft.client.render.command.OrderedRenderCommandQueue consumers, int light, CallbackInfo ci) {
        Weapons.view = new org.joml.Matrix4f(matrices.peek().getPositionMatrix());
        Weapons.viewNormal = new org.joml.Matrix3f(matrices.peek().getNormalMatrix());
        matrices.push();
        float side = (hand == Hand.MAIN_HAND) == (player.getMainArm() == net.minecraft.util.Arm.RIGHT) ? 1f : -1f;
        if (Modules.VIEW_MODEL.enabled) {
            Module m = Modules.VIEW_MODEL;
            matrices.translate(m.f("x") * side, m.f("y"), m.f("z"));
        }
        // поворот и масштаб вокруг точки, где лежит предмет
        matrices.translate(0.56f * side, -0.52f, -0.72f);
        dev.overvisuals.visual.LiveHands.sway(matrices, player, tickDelta, side);
        if (dev.overvisuals.visual.LiveHands.strike(item))
            dev.overvisuals.visual.LiveHands.hit(matrices, player, hand == Hand.MAIN_HAND, hand == player.preferredHand, tickDelta, side, item);
        int mode = Modules.SWING.enabled ? Modules.SWING.i("mode") : 0;
        if (mode > 0 && hand == player.preferredHand) {
            float p = player.getHandSwingProgress(tickDelta);
            float wave = (float) Math.sin(p * Math.PI);
            float snap = (float) Math.sin(Math.sqrt(p) * Math.PI);
            switch (mode) {
                case 1 -> { // плавная
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-35f * wave * side));
                    matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-45f * snap));
                }
                case 2 -> { // удар сверху
                    matrices.translate(0f, 0.15f * wave, 0f);
                    matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-100f * snap));
                }
                case 3 -> matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-360f * p)); // вертушка
                case 5 -> { // горизонтальный взмах: клинок ложится плашмя и легко проходит справа налево
                    float k = Math.min(1f, wave * 2.2f);
                    float sweep = (float) Math.cos(p * Math.PI); // 1 -> -1
                    matrices.translate(0.12f * sweep * side * k - 0.08f * side * k, 0.06f * k, -0.08f * k);
                    matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(50f * side * k));
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(28f * sweep * side * k));
                }
                case 6 -> { // рывок: резкий бросок вперёд с доворотом, короткая отдача и плавный возврат
                    float jerk = p < 0.18f ? (float) Math.sin(p / 0.18f * Math.PI / 2) : (float) Math.pow(1 - (p - 0.18f) / 0.82f, 2.2);
                    float kick = (float) (Math.sin(Math.min(1, p / 0.5f) * Math.PI) * Math.exp(-p * 3));
                    matrices.translate(-0.08f * jerk * side, 0.04f * jerk - 0.06f * kick, -0.55f * jerk);
                    matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-38f * jerk + 12f * kick));
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(14f * jerk * side));
                    matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-10f * kick * side));
                }
                default -> matrices.translate(-0.2f * wave * side, 0.05f * wave, -0.45f * snap); // тычок
            }
        }
        if (hand == player.preferredHand && item.isIn(ItemTags.SWORDS)) Weapons.inspectTransform(matrices, side);
        // пустая рука и карта рисуются без renderItem: поворот идёт вокруг руки там, где она сейчас (с учётом отката удара)
        if (Modules.VIEW_MODEL.enabled && (item.isEmpty() || item.contains(net.minecraft.component.DataComponentTypes.MAP_ID))) {
            matrices.translate(0f, -0.6f * equip, 0f);
            overvisuals$turn(matrices, side);
            matrices.translate(0f, 0.6f * equip, 0f);
        }
        matrices.translate(-0.56f * side, 0.52f, 0.72f);
    }

    private static void overvisuals$turn(MatrixStack matrices, float side) {
        Module m = Modules.VIEW_MODEL;
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(m.f("rx")));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(m.f("ry") * side));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(m.f("rz") * side));
        float k = m.f("scale") / 100f;
        matrices.scale(k, k, k);
    }

    /** View Model: поворот и размер последними, вокруг самого предмета - взмах и откат удара идут по осям экрана и не уводят его в сторону. */
    @Inject(method = "renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemDisplayContext;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;I)V", at = @At("HEAD"))
    private void overvisuals$viewModel(LivingEntity entity, ItemStack stack, ItemDisplayContext mode,
                                       MatrixStack matrices, net.minecraft.client.render.command.OrderedRenderCommandQueue consumers, int light, CallbackInfo ci) {
        if (!Modules.VIEW_MODEL.enabled || !mode.isFirstPerson() || entity != net.minecraft.client.MinecraftClient.getInstance().player) return;
        overvisuals$turn(matrices, mode == ItemDisplayContext.FIRST_PERSON_LEFT_HAND ? -1f : 1f);
    }

    /** View Model: предмет не уходит вниз за экран, пока идёт откат удара. */
    @org.spongepowered.asm.mixin.injection.Redirect(method = "updateHeldItems",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;getHandEquippingProgress(F)F"))
    private float overvisuals$noDip(net.minecraft.client.network.ClientPlayerEntity p, float delta) {
        return Modules.VIEW_MODEL.enabled && Modules.VIEW_MODEL.on("still") ? 1f : p.getHandEquippingProgress(delta);
    }

    /** View Model: меч, потерявший прочность от удара, - тот же меч, заново его не достаём. */
    @Inject(method = "shouldSkipHandAnimationOnSwap", at = @At("HEAD"), cancellable = true)
    private void overvisuals$sameItem(ItemStack from, ItemStack to, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> ci) {
        if (!Modules.VIEW_MODEL.enabled || from == to || !from.isDamageable() || !ItemStack.areItemsEqual(from, to) || from.getDamage() == to.getDamage()) return;
        ItemStack same = from.copy();
        same.setDamage(to.getDamage());
        if (ItemStack.areEqual(same, to)) ci.setReturnValue(true);
    }

    /** Скин на меч от первого лица: вместо обычной модели рисуем свою. */
    @Inject(method = "renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemDisplayContext;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;I)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void overvisuals$weaponSkin(LivingEntity entity, ItemStack stack, ItemDisplayContext mode,
                                        MatrixStack matrices, net.minecraft.client.render.command.OrderedRenderCommandQueue consumers, int light, CallbackInfo ci) {
        if (!mode.isFirstPerson() || !Weapons.replaces(stack)) return;
        if (entity != net.minecraft.client.MinecraftClient.getInstance().player) return;
        try {
            boolean leftHanded = mode == ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
            dev.overvisuals.compat.Deferred d = new dev.overvisuals.compat.Deferred();
            if (Weapons.firstPerson(dev.overvisuals.cos.Cos.copy(matrices), d, light, leftHanded, stack)) ci.cancel();
            d.submit(consumers);
        } catch (Throwable t) {
            dev.overvisuals.cos.Cos.warn(t);
        }
    }

    @Inject(method = TARGET, at = @At("RETURN"))
    private void overvisuals$restore(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand,
                                     float swing, ItemStack item, float equip, MatrixStack matrices,
                                     net.minecraft.client.render.command.OrderedRenderCommandQueue consumers, int light, CallbackInfo ci) {
        // часы на второй руке и она свободна: показываем её (обычно игра её не рисует)
        if (hand == Hand.OFF_HAND && item.isEmpty() && dev.overvisuals.cos.Cos.wrist() && (player.getMainArm() == net.minecraft.util.Arm.RIGHT) == dev.overvisuals.cos.Cos.wristLeft() && !player.isInvisible() && !player.isUsingSpyglass()) {
            ItemStack main = player.getMainHandStack();
            if (!main.contains(net.minecraft.component.DataComponentTypes.MAP_ID) && !Weapons.knife(main))
                renderArmHoldingItem(matrices, consumers, light, equip, 0f, player.getMainArm().getOpposite());
        }
        matrices.pop();
    }
}
