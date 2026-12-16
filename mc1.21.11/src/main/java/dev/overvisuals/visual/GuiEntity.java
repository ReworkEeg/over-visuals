package dev.overvisuals.visual;

/** Сейчас рисуется модель сущности в интерфейсе (инвентарь, Target HUD): ники над ней не нужны. */
public final class GuiEntity {
    public static int depth;

    public static boolean active() { return depth > 0; }
}
