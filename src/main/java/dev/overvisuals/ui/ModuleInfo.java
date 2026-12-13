package dev.overvisuals.ui;

import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import dev.overvisuals.core.Setting;

import java.util.Map;
import java.util.Set;

/** Описания функций для карточек меню, группы для фильтров и избранное. */
public final class ModuleInfo {
    private ModuleInfo() {}

    public enum Group { OVERLAY, WORLD, PLAYER }

    private static final Map<String, String> DESC = Map.ofEntries(
            Map.entry("watermark", "Остров сверху: ник, FPS, пинг, уведомления и плашка музыки"),
            Map.entry("targethud", "Панель с головой, здоровьем и бронёй противника"),
            Map.entry("inventory", "Показывает ваш инвентарь на экране"),
            Map.entry("potions", "Активные эффекты и оставшееся время"),
            Map.entry("armor", "Прочность надетой брони"),
            Map.entry("keystrokes", "Нажатия клавиш WASD и мыши"),
            Map.entry("coords", "Координаты и направление взгляда"),
            Map.entry("arraylist", "Список включённых функций"),
            Map.entry("info", "FPS, пинг, скорость и другое"),
            Map.entry("combo", "Счётчик ударов подряд"),
            Map.entry("stats", "Убийства и время за сессию"),
            Map.entry("lowhp", "Предупреждение о низком здоровье"),
            Map.entry("hitmarker", "Отметка попадания у прицела"),
            Map.entry("targetesp", "Красивое выделение цели: кристаллы, молнии, квадрат и другие"),
            Map.entry("killeffect", "Эффекты и анимации при убийстве"),
            Map.entry("hitsound", "Свои звуки удара"),
            Map.entry("deathpoint", "Метка места смерти"),
            Map.entry("items", "Подсветка предметов на полу сквозь блоки"),
            Map.entry("weather", "Своя погода: снег, дождь, ясно"),
            Map.entry("blockoverlay", "Обводка блока под прицелом"),
            Map.entry("skybox", "Цвет неба, туман, без солнца и луны"),
            Map.entry("motionblur", "Плавное размытие картинки в движении"),
            Map.entry("aspect", "Растянутое разрешение"),
            Map.entry("trails", "След за игроком: лента, символы, модели"),
            Map.entry("particles", "Свои частицы вокруг"),
            Map.entry("hitparticles", "Частицы при ударе"),
            Map.entry("fakeplayer", "Манекен для тренировки"),
            Map.entry("fullbright", "Полная яркость без факелов"),
            Map.entry("norender", "Убирает мешающее: огонь, тряску, тыкву, слепоту, тотем и т.д."),
            Map.entry("chinahat", "Шляпа-конус над головой"),
            Map.entry("viewmodel", "Положение предметов в руках"),
            Map.entry("swing", "Анимации взмаха рукой"),
            Map.entry("jumpcircles", "Круги на земле при прыжке"),
            Map.entry("pet", "Питомец ходит за вами"),
            Map.entry("items3d", "Объёмные предметы из маленьких кубиков"),
            Map.entry("custominv", "Новый вид инвентаря, сундуков и хотбара"),
            Map.entry("fpsboost", "Больше FPS: отсечение лишнего"),
            Map.entry("clickpearl", "Бросок жемчуга по кнопке"),
            Map.entry("emotes", "Танцы и эмоции"),
            Map.entry("pool", "Бильярд прямо в игре"),
            Map.entry("zoom", "Приближение как у подзорной трубы"),
            Map.entry("sprint", "Бег без зажатия клавиши"),
            Map.entry("nameprotect", "Прячет ваш ник на экране"),
            Map.entry("autoeat", "Сам ест, когда проголодались"),
            Map.entry("lockslot", "Блокировка слотов от выброса"),
            Map.entry("commandfix", "Команды в русской раскладке"),
            Map.entry("betteranim", "Анимации инвентаря, слотов, хотбара и таба"),
            Map.entry("customtab", "Свой список игроков со своим шрифтом"),
            Map.entry("customscoreboard", "Свой скорборд со своим шрифтом"),
            Map.entry("crosshair", "Свой прицел: вид, цвет, размер, индикатор удара"),
            Map.entry("itemphysics", "Реалистичное падение предметов"),
            Map.entry("chess", "Шахматы в мире"),
            Map.entry("cosmetics", "Гардероб: шапки, плащи, крылья, ножи CS"),
            Map.entry("model", "Своя модель игрока"),
            Map.entry("spin", "Вращение модели игрока"),
            Map.entry("selfnametag", "Ваш ник над головой"));

    private static final Set<String> PLAYER = Set.of("viewmodel", "swing", "pet", "items3d", "clickpearl", "emotes", "zoom", "sprint",
            "cosmetics", "model", "spin", "selfnametag", "chinahat", "custominv", "hitsound");

    public static String desc(Module m) { return DESC.getOrDefault(m.id, ""); }

    public static Group group(Module m) {
        if (m.hud) return Group.OVERLAY;
        return PLAYER.contains(m.id) ? Group.PLAYER : Group.WORLD;
    }

    private static Setting favs() { return Modules.MENU.get("favs"); }

    public static boolean fav(Module m) {
        Setting f = favs();
        return f != null && ("," + f.text + ",").contains("," + m.id + ",");
    }

    public static void toggleFav(Module m) {
        Setting f = favs();
        if (f == null) return;
        if (fav(m)) f.text = ("," + f.text + ",").replace("," + m.id + ",", ",").replaceAll("^,+|,+$", "");
        else f.text = f.text.isEmpty() ? m.id : f.text + "," + m.id;
    }
}
