package dev.overvisuals.core;

/** Одна настройка функции. Числа, переключатели, режимы и оттенок цвета хранятся в value. */
public class Setting {
    public enum Type { SLIDER, TOGGLE, MODE, HUE, TEXT, BUTTON, BIND }

    public final String id, name;
    public final Type type;
    public double value, min, max, step;
    /** Значение по умолчанию. */
    public double def;
    public String[] modes;
    public String text = "";
    /** Точный цвет RGB для настройки оттенка (выбран в окне цветов), -1 - не задан. */
    public int rgb = -1;
    /** Цвет по умолчанию (-1 - задан только оттенком). */
    public int rgbDef = -1;
    /** Действие кнопки (тип BUTTON). */
    public Runnable action;
    /** Скрыта из меню (выбирается в своём экране, например в гардеробе), но сохраняется в конфиге. */
    public boolean hidden;
    /** Показывать только при условии (например, в своей вкладке). */
    public java.util.function.BooleanSupplier when;

    public boolean shown() { return !hidden && (when == null || when.getAsBoolean()); }

    public Setting when(java.util.function.BooleanSupplier c) {
        when = c;
        return this;
    }

    public Setting byDefault(double v) {
        value = def = v;
        return this;
    }

    private Setting(String id, String name, Type type) {
        this.id = id;
        this.name = name;
        this.type = type;
    }

    public static Setting slider(String id, String name, double def, double min, double max, double step) {
        Setting s = new Setting(id, name, Type.SLIDER);
        s.value = s.def = def;
        s.min = min;
        s.max = max;
        s.step = step;
        return s;
    }

    public static Setting toggle(String id, String name, boolean def) {
        Setting s = slider(id, name, def ? 1 : 0, 0, 1, 1);
        return s.as(Type.TOGGLE);
    }

    public static Setting mode(String id, String name, String... modes) {
        Setting s = slider(id, name, 0, 0, modes.length - 1, 1).as(Type.MODE);
        s.modes = modes;
        return s;
    }

    public static Setting hue(String id, String name, double def) {
        return slider(id, name, def, 0, 360, 1).as(Type.HUE);
    }

    /** Отдельный цвет с готовым значением RGB (для функций, где цветов несколько). */
    public static Setting color(String id, String name, int rgb) {
        Setting s = hue(id, name, java.awt.Color.RGBtoHSB(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, null)[0] * 360);
        s.rgb = s.rgbDef = rgb & 0xFFFFFF;
        return s;
    }

    public static Setting text(String id, String name, String def) {
        Setting s = new Setting(id, name, Type.TEXT);
        s.text = def;
        return s;
    }

    /** Бинд: клавиша (код >= 0), кнопка мыши (-100 - номер) или ничего (-1). */
    public static Setting bind(String id, String name, int def) {
        return slider(id, name, def, -200, 1000, 1).as(Type.BIND);
    }

    public static int mouse(int button) { return -100 - button; }

    /** Название назначенной клавиши для меню. */
    public String keyName() {
        int v = i();
        if (v == -1) return "Нет";
        if (v <= -100) {
            int b = -100 - v;
            return switch (b) { case 0 -> "ЛКМ"; case 1 -> "ПКМ"; case 2 -> "СКМ"; default -> "Мышь " + (b + 1); };
        }
        return net.minecraft.client.util.InputUtil.Type.KEYSYM.createFromCode(v).getLocalizedText().getString();
    }

    /** Зажата ли сейчас назначенная клавиша / кнопка мыши. */
    public boolean down() {
        int v = i();
        if (v == -1) return false;
        var win = net.minecraft.client.MinecraftClient.getInstance().getWindow();
        long w = win.getHandle();
        if (v <= -100) return org.lwjgl.glfw.GLFW.glfwGetMouseButton(w, -100 - v) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
        return net.minecraft.client.util.InputUtil.isKeyPressed(win, v);
    }

    /** Кнопка в панели настроек: по нажатию выполняет действие. */
    public static Setting button(String id, String name, Runnable action) {
        Setting s = new Setting(id, name, Type.BUTTON);
        s.action = action;
        return s;
    }

    private Setting as(Type t) {
        Setting s = new Setting(id, name, t);
        s.value = value;
        s.def = def;
        s.min = min;
        s.max = max;
        s.step = step;
        return s;
    }

    public Setting hide() {
        hidden = true;
        return this;
    }

    public void set(double v) {
        if (!Double.isFinite(v)) return;
        v = Math.round((v - min) / step) * step + min;
        value = Math.max(min, Math.min(max, v));
    }

    public float f() { return (float) value; }
    public int i() { return (int) Math.round(value); }
    public boolean on() { return value > 0.5; }
}
