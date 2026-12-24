package dev.overvisuals.visual;

import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import dev.overvisuals.cos.Cos;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;

/** BodyParts: выбранные части тела не рисуются (вместе со слоем скина, бронёй и предметом в этой руке). Видно только у вас. */
public final class BodyParts {
    private BodyParts() { }

    /** Порядок частей: голова, туловище, правая рука, левая рука, правая нога, левая нога. */
    public static final String[] IDS = {"head", "body", "rarm", "larm", "rleg", "lleg"},
            NAMES = {"Голова", "Туловище", "Правая рука", "Левая рука", "Правая нога", "Левая нога"};

    /** Скрыта ли часть в настройках (без учёта того, чей это игрок). */
    public static boolean hidden(int part) { return Modules.BODY_PARTS.enabled && Modules.BODY_PARTS.on(IDS[part]); }

    public static boolean any() {
        for (int i = 0; i < IDS.length; i++) if (hidden(i)) return true;
        return false;
    }

    /** Скрыть или вернуть часть; из гардероба модуль включается сам и начинает с целого тела. */
    public static void toggle(int part) {
        Module m = Modules.BODY_PARTS;
        boolean hide = !hidden(part);
        if (!m.enabled) for (String id : IDS) m.get(id).value = 0;
        m.get(IDS[part]).value = hide ? 1 : 0;
        m.enabled = true;
        if (!any()) m.enabled = false;
    }

    public static void showAll() {
        for (String id : IDS) Modules.BODY_PARTS.get(id).value = 0;
        Modules.BODY_PARTS.enabled = false;
    }

    public static boolean applies(PlayerEntityRenderState st) {
        return Modules.BODY_PARTS.enabled && (Modules.BODY_PARTS.i("who") == 1 || Cos.local(st));
    }

    public static ModelPart[] parts(BipedEntityModel<?> m) {
        return new ModelPart[]{m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg};
    }

    /** Прячет выбранные части; остальные не трогает. */
    public static void hide(BipedEntityModel<?> m) {
        ModelPart[] p = parts(m);
        for (int i = 0; i < p.length; i++) if (hidden(i)) p[i].visible = false;
    }

    /** Модель игрока после расстановки углов. Голову игра сама не включает обратно, поэтому возвращаем её явно. */
    public static void model(BipedEntityModel<?> m, PlayerEntityRenderState st) {
        m.head.visible = true;
        if (applies(st)) hide(m);
    }
}
