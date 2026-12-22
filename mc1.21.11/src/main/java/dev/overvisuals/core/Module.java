package dev.overvisuals.core;

import java.util.Arrays;
import java.util.List;

public class Module {
    public final String id, name;
    public final boolean hud;
    public final List<Setting> settings;
    /** Настройки читаются тысячи раз за кадр - ищем сразу, без перебора. */
    private final java.util.HashMap<String, Setting> byId = new java.util.HashMap<>();
    private Setting hueSetting;
    public boolean enabled;
    /** Клавиша включения (-1 - нет). */
    public int key = -1;
    public boolean misc, player;

    /** 0 - Visuals, 1 - HUD, 2 - Misc, 4 - Игрок. */
    public int tab() { return player ? 4 : misc ? 2 : hud ? 1 : 0; }

    public Module asPlayer() {
        player = true;
        return this;
    }

    /** Не показывается в меню (управляется из гардероба). */
    public boolean hidden;

    public Module asHidden() {
        hidden = true;
        return this;
    }

    public Module asMisc() {
        misc = true;
        return this;
    }

    public Module(String id, String name, boolean hud, Setting... settings) {
        this.id = id;
        this.name = name;
        this.hud = hud;
        this.settings = Arrays.asList(settings);
        for (Setting s : settings) byId.putIfAbsent(s.id, s);
        // насыщенность выбирается в окне цветов вместе с оттенком - отдельный ползунок не нужен
        boolean hasHue = false;
        for (Setting s : settings) if (s.type == Setting.Type.HUE) {
            hasHue = true;
            if (hueSetting == null) hueSetting = s;
        }
        if (hasHue) for (Setting s : settings) if (s.id.equals("sat")) s.hidden = true;
    }

    public Setting get(String key) {
        Setting s = byId.get(key);
        if (s == null) throw new IllegalArgumentException(key);
        return s;
    }

    public float f(String key) { return get(key).f(); }
    public int i(String key) { return get(key).i(); }
    public boolean on(String key) { return get(key).on(); }

    /** Цвет ARGB из настройки оттенка + насыщенности "sat" (если есть). */
    public int color() {
        if (hueSetting != null && hueSetting.rgb >= 0) return hueSetting.rgb | 0xFF000000;
        Setting sats = byId.get("sat");
        float sat = sats == null ? 0.8f : sats.f() / 100f;
        return java.awt.Color.HSBtoRGB(f("hue") / 360f, sat, 1f) | 0xFF000000;
    }

    /** Цвет конкретной настройки: основной «hue» или один из дополнительных. */
    public int color(Setting s) {
        if (s == null || s == hueSetting) return color();
        return s.rgb >= 0 ? s.rgb | 0xFF000000 : java.awt.Color.HSBtoRGB(s.f() / 360f, 0.8f, 1f) | 0xFF000000;
    }

    public int color(String id) { return color(byId.get(id)); }

    /** Яркость выбранного цвета (чёрный - 0), 1 если цвет задан только оттенком. */
    public float bright() {
        for (Setting s : settings)
            if (s.type == Setting.Type.HUE && s.rgb >= 0)
                return java.awt.Color.RGBtoHSB((s.rgb >> 16) & 255, (s.rgb >> 8) & 255, s.rgb & 255, null)[2];
        return 1f;
    }
}
