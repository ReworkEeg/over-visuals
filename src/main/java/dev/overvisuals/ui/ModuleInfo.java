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
            Map.entry("glowaura", "Мягкое цветное свечение и дым вокруг персонажа"),
            Map.entry("car", "Машина, на которой можно ездить"),
            Map.entry("browser", "Браузер прямо в игре: /browser"),
            Map.entry("nametags", "Красивые ники над игроками: здоровье, броня, пинг"),
            Map.entry("shaders", "Солнечный свет и тени, отражения в воде, дымка, свечение, лучи солнца"),
            Map.entry("betternear", "Игроки рядом: лицо, ник, расстояние и направление"),
            Map.entry("customcrosshair", "Свой прицел: форма, цвет, размер, толщина и зазор"),
            Map.entry("gps", "Впишите координаты: стрелка над прицелом покажет путь"),
            Map.entry("chams", "Рука и всё тело серебром, одним цветом, неоном или голограммой"),
            Map.entry("chunkanimator", "Новые чанки плавно приезжают на своё место"),
            Map.entry("handshader", "Руки и предмет в руке со стилями неба: сияние, волны, звёзды"),
            Map.entry("liveanim", "Живые движения игроков и мобов: шаг, бег, прыжок, удар с замахом, локти и колени"),
            Map.entry("timechanger", "Своё время суток только у вас"),
            Map.entry("trajectories", "Куда полетит стрела, жемчуг или трезубец"),
            Map.entry("damagenumbers", "Вылетающие цифры урона при ударе"),
            Map.entry("blockbreak", "Блоки трескаются и красиво рассыпаются"),
            Map.entry("hotkeys", "Список включённых функций, у которых есть клавиша"),
            Map.entry("cooldowns", "Откаты удара, жемчуга, щита и других предметов"),
            Map.entry("totems", "Сколько тотемов в инвентаре"),
            Map.entry("durability", "Предупреждение, когда броня или предмет ломается"),
            Map.entry("serverinfo", "Адрес, TPS, пинг и онлайн сервера"),
            Map.entry("freelook", "Осмотреться камерой, не поворачивая персонажа"),
            Map.entry("togglesneak", "Присед переключается нажатием"),
            Map.entry("autorespawn", "Мгновенное возрождение после смерти"),
            Map.entry("autogg", "Пишет gg в чат после конца игры"),
            Map.entry("chatplus", "Время сообщений, сворачивание повторов, длинная история"),
            Map.entry("screenshot", "Скриншот сразу в буфер обмена и превью"),
            Map.entry("waypoints", "Метки мира с расстоянием и лучом (/wp)"),
            Map.entry("watermark", "Остров сверху: режим, PvP и телепорт, ник, FPS, пинг, музыка. СКМ в чате или клавиша - панель с музыкой, таймерами и боссбарами"),
            Map.entry("targethud", "Панель с головой, здоровьем и бронёй противника"),
            Map.entry("inventory", "Показывает ваш инвентарь на экране"),
            Map.entry("potions", "Активные эффекты и оставшееся время"),
            Map.entry("armor", "Прочность надетой брони"),
            Map.entry("keystrokes", "Нажатия клавиш WASD и мыши"),
            Map.entry("coords", "Координаты и направление взгляда"),
            Map.entry("musicplayer", "Плеер под Dynamic Island: обложка, название, волны и прогресс. ЛКМ по нему в чате - пауза"),
            Map.entry("groundshader", "Мокрая земля и лужи: в них видно себя, блоки, небо и мобов; падают капли дождя"),
            Map.entry("arraylist", "Список включённых функций"),
            Map.entry("info", "FPS, пинг, скорость и другое"),
            Map.entry("combo", "Счётчик ударов подряд"),
            Map.entry("stats", "Убийства и время за сессию"),
            Map.entry("lowhp", "Предупреждение о низком здоровье"),
            Map.entry("hitmarker", "Отметка попадания у прицела"),
            Map.entry("targetesp", "Красивое выделение цели: птицы, кристаллы, молнии, квадрат и другие"),
            Map.entry("killeffect", "Эффекты и анимации при убийстве"),
            Map.entry("hitsound", "Свои звуки удара"),
            Map.entry("deathpoint", "Метка места смерти"),
            Map.entry("items", "Подсветка предметов на полу сквозь блоки"),
            Map.entry("weather", "Своя погода: снег, дождь, ясно"),
            Map.entry("blockoverlay", "Обводка блока под прицелом"),
            Map.entry("skybox", "Цвет неба, туман, без солнца и луны"),
            Map.entry("motionblur", "Плавное размытие картинки в движении"),
            Map.entry("aspect", "Растянутое разрешение"),
            Map.entry("trails", "След за игроком: лента, вода, светящиеся копии"),
            Map.entry("particles", "Свои частицы вокруг"),
            Map.entry("trailparticles", "Звёзды, сердечки, молнии и другие частицы за игроком"),
            Map.entry("shockwaves", "Ударные волны в виде Block Overlay расходятся по блокам от удара или прыжка"),
            Map.entry("hitparticles", "Частицы при ударе"),
            Map.entry("fakeplayer", "Манекен для тренировки"),
            Map.entry("textureminimalizer", "Блоки, предметы и сундуки одного цвета: минималистичный мир"),
            Map.entry("fullbright", "Полная яркость без факелов"),
            Map.entry("norender", "Убирает мешающее: огонь, тряску, тыкву, слепоту, тотем и т.д."),
            Map.entry("chinahat", "Шляпа-конус над головой"),
            Map.entry("viewmodel", "Положение предметов в руках"),
            Map.entry("swing", "Анимации взмаха рукой"),
            Map.entry("jumpcircles", "Круги на земле при прыжке"),
            Map.entry("pet", "Питомец ходит за вами"),
            Map.entry("custominv", "Новый вид инвентаря, сундуков и хотбара"),
            Map.entry("fpsboost", "Больше FPS: отсечение лишнего"),
            Map.entry("emotes", "Танцы и эмоции"),
            Map.entry("zoom", "Приближение как у подзорной трубы"),
            Map.entry("sprint", "Бег без зажатия клавиши"),
            Map.entry("nameprotect", "Прячет ваш ник на экране"),
            Map.entry("autoeat", "Сам ест, когда проголодались"),
            Map.entry("lockslot", "Блокировка слотов от выброса"),
            Map.entry("commandfix", "Команды в русской раскладке"),
            Map.entry("betteranim", "Анимации инвентаря, слотов, хотбара и таба"),
            Map.entry("customtab", "Свой список игроков со своим шрифтом"),
            Map.entry("customscoreboard", "Свой скорборд со своим шрифтом"),
            Map.entry("itemphysics", "Реалистичное падение предметов"),
            Map.entry("cosmetics", "Гардероб: шапки, плащи, крылья, ножи CS"),
            Map.entry("bodyparts", "Убирает части тела: голову, руки, ноги, туловище"),
            Map.entry("model", "Своя модель игрока"),
            Map.entry("spin", "Вращение модели игрока"),
            Map.entry("selfnametag", "Ваш ник над головой"));

    private static final Set<String> PLAYER = Set.of("viewmodel", "swing", "pet", "items3d", "clickpearl", "emotes", "zoom", "sprint",
            "cosmetics", "bodyparts", "model", "spin", "selfnametag", "chinahat", "custominv", "hitsound");

    public static String desc(Module m) {
        return dev.overvisuals.core.Lang.desc(m.id, DESC.getOrDefault(m.id, ""));
    }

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
