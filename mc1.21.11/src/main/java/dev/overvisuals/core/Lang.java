package dev.overvisuals.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Язык интерфейса (выбирается при первом запуске и в настройках меню).
 * Английский: переводятся разделы, кнопки, подсказки и описания функций. Названия настроек пока на русском.
 */
public final class Lang {
    private Lang() { }

    public static boolean en() {
        try {
            return Modules.MENU.i("lang") == 1;
        } catch (Exception e) {
            return false;
        }
    }

    private static final Map<String, String> PH = new LinkedHashMap<>();
    private static final List<String[]> ORDERED = new ArrayList<>();
    private static final Map<String, String> CACHE = new HashMap<>();

    private static void p(String ru, String en) { PH.put(ru, en); }

    static {
        p("Нажмите клавишу или кнопку мыши  ·  Esc - убрать", "Press a key or mouse button  ·  Esc - clear");
        p("Вид панелей HUD", "HUD panel look");
        p("Размытие стекла, %", "Glass blur, %");
        p("Преломление стекла, %", "Glass refraction, %");
        p("Прозрачность стекла, %", "Glass transparency, %");
        p("Анимация меню", "Menu animation");
        p("Разбитое стекло", "Shattered glass");
        p("Разрыв бумаги", "Torn paper");
        p("Количество в секунду", "Amount per second");
        p("При крите (сильнее)", "On crit (stronger)");
        p("При ударе", "On hit");
        p("При убийстве", "On kill");
        p("При прыжке", "On jump");
        p("При приземлении", "On landing");
        p("Высота падения, блоков", "Fall height, blocks");
        p("Поднимать блоки", "Lift blocks");
        p("Количество волн", "Wave count");
        p("Сила подъёма", "Lift strength");
        p("Крошки от блоков", "Block crumbs");
        p("Контур сквозь блоки", "Outline through blocks");
        p("Мягкое свечение", "Soft glow");
        p("Цвет по редкости", "Color by rarity");
        p("Видно от 1 лица", "Visible in first person");
        p("Фигуры 3D", "3D shapes");
        p("Сердечки", "Hearts");
        p("Месяцы", "Moons");
        p("Бабочки", "Butterflies");
        p("Огоньки", "Flames");
        p("Взлетают", "Rise");
        p("Падают", "Fall");
        p("Парят", "Float");
        p("Надпись", "Lettering");
        p("Вихрь", "Swirl");
        p("Рамка", "Frame");
        p("Кресты", "Crosses");
        p("Форма крестов", "Cross shape");
        p("Обычные", "Classic");
        p("Готические", "Gothic");
        p("Плюсы", "Pluses");
        p("Кровь", "Blood");
        p("Вместо обычного звука", "Replace vanilla sound");
        p("Пятна держатся, сек", "Stains last, sec");
        p("Плавная", "Smooth");
        p("Тёмный", "Dark");
        p("Обычный", "Default");
        p("Неон", "Neon");
        p("Минимал", "Minimal");
        p("Компактный чат", "Compact chat");
        p("Размер чата, %", "Chat size, %");
        p("Ширина чата, %", "Chat width, %");
        p("Строк в чате", "Chat lines");
        p("Свой цвет", "Custom color");
        p("Потоки воды", "Water streams");
        p("Жидкое стекло", "Liquid glass");
        p("Разделы", "Sections");
        p("Инструменты", "Tools");
        p("Кристаллы 2.0", "Crystals 2.0");
        p("Превью", "Preview");
        p("Свой цвет неба", "Custom sky color");
        p("3D у цели", "3D near target");
        p("Сторона", "Side");
        p("Слева от цели", "Left of target");
        p("Справа от цели", "Right of target");
        p("На месте", "Arrived");
        p("Сбросить", "Reset");
        p("Ходьба, бег, прыжки", "Walking, running, jumping");
        p("Удар с замахом", "Attack with wind-up");
        p("Мобы тоже", "Mobs too");
        p("Живые руки от первого лица", "Lively first-person hands");
        p("Удар от первого лица", "First-person attack");
        p("Размах, %", "Range of motion, %");
        p("Ресурсы игры", "Game resources");
        p("Начать сначала: первая настройка", "Start over: first setup");
        p("Начать сначала", "Start over");
        p("Добро пожаловать", "Welcome");
        p("Нажмите любую клавишу", "Press any key");
        p("Свои экраны загрузки", "Custom loading screens");
        p("Качество отражений", "Reflection quality");
        p("Подключение", "Connecting");
        p("Верхний мир", "Overworld");
        p("Нижний мир", "The Nether");
        p("Край", "The End");
        p("Загрузка мира", "Loading world");
        p("Загрузка местности", "Loading terrain");
        p("Проходим через портал", "Passing through the portal");
        p("ПКМ по функции открывает её настройки", "Right-click a feature to open its settings");
        p("В чате HUD можно двигать мышью, а колесом менять размер", "In chat you can drag the HUD and resize it with the wheel");
        p("Цвет цифр урона настраивается в Damage Numbers", "Damage number colours are set in Damage Numbers");
        p("Готовые наборы функций лежат в настройках меню", "Ready-made presets are in the menu settings");
        p("Конфиги сохраняются в меню, раздел Инструменты", "Configs are saved in the menu, Tools section");
        p("Если нужно больше кадров, включите FPS Boost", "Need more frames? Turn on FPS Boost");
        p("Всю первую настройку можно пройти заново: Начать сначала", "You can redo the first setup: Start over");
        p("Модули", "Modules");
        p("Готово", "Done");
        p("ЛКМ двигать  ·  колесо размер  ·  ПКМ убрать", "LMB move  ·  wheel size  ·  RMB remove");
        p(" убран. Вернуть можно в меню, раздел HUD", " removed. Bring it back in the menu, HUD section");
        p("Чёрный", "Black");
        p("Плазменные разводы в стекле", "Plasma swirls in glass");
        p("Вид острова", "Island look");
        p("Наведите на карточку функции и нажмите на звёздочку", "Hover a feature card and click the star");
        p("Звёздочка на карточке добавляет функцию сюда", "The star on a card adds the feature here");
        p("  ·  ПКМ - настройки  ·  СКМ - клавиша", "  ·  RMB - settings  ·  MMB - key");
        p("  ·  Enter - включить первый", "  ·  Enter - toggle the first");
        p("ЛКМ - загрузить  ·  ПКМ - удалить", "LMB - load  ·  RMB - delete");
        p("+   Сохранить текущие настройки", "+   Save current settings");
        p("Сохранённых конфигов пока нет", "No saved configs yet");
        p("Ни одна функция не включена", "No features are enabled");
        p("Вид, цвет и поведение меню", "Look, color and behaviour of the menu");
        p("Внешний вид этого меню", "Appearance of this menu");
        p("Убрать из избранного", "Remove from favorites");
        p("Нажмите клавишу...", "Press a key...");
        p("Ничего не найдено", "Nothing found");
        p("Здесь пока пусто", "Nothing here yet");
        p("Открыть редактор HUD", "Open HUD editor");
        p("Начать сначала: первая настройка", "Start over: first setup");
        p("Пресет: Максимум FPS", "Preset: Max FPS");
        p("Пресет: Красивый", "Preset: Pretty");
        p("Пресет: PvP", "Preset: PvP");
        p("Размер всего HUD, %", "Whole HUD size, %");
        p("Размер меню, %", "Menu size, %");
        p("Меню паузы Over", "Over pause menu");
        p("Настройки меню", "Menu settings");
        p("Клавиша для «", "Key for «");
        p("В избранное", "Add to favorites");
        p("Поиск функций", "Search features");
        p("Редактор HUD", "HUD editor");
        p("Цвет акцента", "Accent color");
        p("Звуки меню", "Menu sounds");
        p("Тип меню", "Menu type");
        p("Стиль HUD", "HUD style");
        p("ИНСТРУМЕНТЫ", "TOOLS");
        p("Включённые", "Enabled");
        p("Избранное", "Favorites");
        p("результатов", "results");
        p("результата", "results");
        p("результат", "result");
        p("Обновлено: ", "Reloaded: ");
        p("Обновить", "Reload");
        p("Создан ", "Created ");
        p("Гардероб", "Wardrobe");
        p("Скрыть голову", "Hide head");
        p("Скрыть туловище", "Hide torso");
        p("Скрыть правую руку", "Hide right arm");
        p("Скрыть левую руку", "Hide left arm");
        p("Скрыть правую ногу", "Hide right leg");
        p("Скрыть левую ногу", "Hide left leg");
        p("Только у меня", "Only me");
        p("У всех игроков", "All players");
        p("Части тела", "Body parts");
        p("У кого", "For whom");
        p("Нажмите на часть тела, чтобы убрать или вернуть её", "Click a body part to remove it or bring it back");
        p("ЛКМ - взять или ткнуть  ·  ПКМ - покрутить", "LMB - grab or poke  ·  RMB - spin");
        p("Конфиги", "Configs");
        p("Конфиг ", "Config ");
        p("РАЗДЕЛЫ", "SECTIONS");
        p("Визуалы", "Visuals");
        p("Утилиты", "Utilities");
        p("Обычное", "Classic");
        p("Пульс", "Pulse");
        p("Игрок", "Player");
        p("Папка", "Folder");
        p("Поиск", "Search");
        p("Пусто", "Empty");
        p(" активно", " active");
        p(" включено", " enabled");
        p(" из ", " of ");
        p("функций", "features");
        p("функции", "features");
        p("функция", "feature");
        p("Ошибка: ", "Error: ");
        p("Мышь ", "Mouse ");
        p("ЛКМ", "LMB");
        p("ПКМ", "RMB");
        p("СКМ", "MMB");
        p("Нет", "None");
        p("Меню", "Menu");
        p("Язык / Language", "Language / Язык");
        p("Русский", "Русский");
        for (var e : PH.entrySet()) ORDERED.add(new String[]{e.getKey(), e.getValue()});
        ORDERED.sort((a, b) -> b[0].length() - a[0].length());
    }

    /** Перевод строки интерфейса: целиком или по фразам внутри (для составных строк вроде «3 из 10 включено»). */
    /** Подписи из lang/ui_en.txt: целая строка, «^начало» или «$конец». */
    private static final Map<String, String> UI = new HashMap<>();
    private static final List<String[]> EDGE = new ArrayList<>();
    private static final java.util.regex.Pattern UNIT = java.util.regex.Pattern.compile("(-?[\\d.,]+\\s?)(км|м|с|мс|б/с)");

    static {
        try (var in = Lang.class.getResourceAsStream("/assets/overvisuals/lang/ui_en.txt")) {
            for (String l : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
                int i = l.indexOf('|');
                if (i < 1) continue;
                String ru = l.substring(0, i), en = l.substring(i + 1);
                if (ru.charAt(0) == '^' || ru.charAt(0) == '$') EDGE.add(new String[]{ru.substring(0, 1), ru.substring(1), en});
                else UI.put(ru, en);
            }
        } catch (Exception e) {
            System.err.println("[Over Visuals] Перевод не загружен: " + e);
        }
    }

    private static String whole(String s) {
        String r = PH.get(s);
        return r != null ? r : UI.get(s);
    }

    private static final Map<String, String> DRAWN = new HashMap<>();

    /** Перевод того, что рисуется на экране: только известные подписи, чужой текст (ники, чат, сервер) не меняется. */
    public static String shown(String s) {
        if (s == null || s.isEmpty() || !en()) return s;
        boolean cyr = false;
        for (int i = 0; i < s.length() && !cyr; i++) cyr = s.charAt(i) >= 0x400 && s.charAt(i) < 0x530;
        if (!cyr) return s;
        String c = DRAWN.get(s);
        if (c != null) return c;
        String out = whole(s);
        if (out == null) {
            out = s;
            var m = UNIT.matcher(s);
            if (m.matches()) out = m.group(1) + switch (m.group(2)) { case "км" -> "km"; case "м" -> "m"; case "с" -> "s"; case "мс" -> "ms"; default -> "b/s"; };
            else for (String[] e : EDGE)
                if (e[0].equals("^") ? out.startsWith(e[1]) : out.endsWith(e[1])) {
                    String rest = e[0].equals("^") ? out.substring(e[1].length()) : out.substring(0, out.length() - e[1].length());
                    String known = whole(rest);
                    if (known != null) rest = known;
                    out = e[0].equals("^") ? e[2] + rest : rest + e[2];
                }
        }
        if (DRAWN.size() > 4000) DRAWN.clear();
        DRAWN.put(s, out);
        return out;
    }

    public static String t(String s) {
        if (s == null || s.isEmpty() || !en()) return s;
        String c = CACHE.get(s);
        if (c != null) return c;
        String out = whole(s);
        if (out == null) {
            out = s;
            boolean cyr = false;
            for (int i = 0; i < s.length() && !cyr; i++) cyr = Character.UnicodeBlock.of(s.charAt(i)) == Character.UnicodeBlock.CYRILLIC;
            if (cyr) for (String[] r : ORDERED) if (out.contains(r[0])) out = out.replace(r[0], r[1]);
        }
        if (CACHE.size() > 4000) CACHE.clear();
        CACHE.put(s, out);
        return out;
    }

    private static final Map<String, String> DESC = Map.ofEntries(
            Map.entry("glowaura", "Soft colored glow and smoke around your character"),
            Map.entry("car", "A car you can drive"),
            Map.entry("browser", "A web browser inside the game: /browser"),
            Map.entry("nametags", "Clean nametags over players: health, armor, ping"),
            Map.entry("shaders", "Real sunlight and shadows, water reflections, haze, glow, sun rays"),
            Map.entry("betternear", "Nearby players: face, name, distance and direction"),
            Map.entry("customcrosshair", "Your own crosshair: shape, color, size, thickness and gap"),
            Map.entry("gps", "Type coordinates: an arrow above the crosshair shows the way"),
            Map.entry("chams", "Your hand and whole body in one colour, neon, metal or hologram"),
            Map.entry("chunkanimator", "New chunks smoothly slide into place"),
            Map.entry("handshader", "Hands and held item with sky styles: aurora, waves, stars"),
            Map.entry("liveanim", "Lifelike motion for players and mobs: walk, run, jump, strikes, bending elbows and knees"),
            Map.entry("timechanger", "Your own time of day, only for you"),
            Map.entry("trajectories", "Where an arrow, pearl or trident will fly"),
            Map.entry("damagenumbers", "Damage numbers popping out on hit"),
            Map.entry("blockbreak", "Blocks crack and crumble beautifully"),
            Map.entry("hotkeys", "List of enabled features that have a key"),
            Map.entry("cooldowns", "Cooldowns of attack, pearl, shield and other items"),
            Map.entry("totems", "How many totems are in your inventory"),
            Map.entry("durability", "Warning when armor or an item is about to break"),
            Map.entry("serverinfo", "Server address, TPS, ping and online"),
            Map.entry("freelook", "Look around with the camera without turning the player"),
            Map.entry("togglesneak", "Sneak toggles with a press"),
            Map.entry("autorespawn", "Instant respawn after death"),
            Map.entry("autogg", "Writes gg in chat after a game ends"),
            Map.entry("chatplus", "Message time, stacked repeats, long history"),
            Map.entry("screenshot", "Screenshot straight to clipboard with a preview"),
            Map.entry("waypoints", "World markers with distance and a beam (/wp)"),
            Map.entry("watermark", "Island on top: mode, PvP and teleport, name, FPS, ping, music. MMB in chat or a key opens a panel with music, timers and boss bars"),
            Map.entry("targethud", "Panel with the opponent's head, health and armor"),
            Map.entry("inventory", "Shows your inventory on screen"),
            Map.entry("potions", "Active effects and time left"),
            Map.entry("armor", "Durability of worn armor"),
            Map.entry("keystrokes", "WASD and mouse presses"),
            Map.entry("coords", "Coordinates and facing direction"),
            Map.entry("musicplayer", "Player under the Dynamic Island: cover, title, waves and progress. LMB on it in chat - pause"),
            Map.entry("groundshader", "Wet ground and puddles reflecting you, blocks, sky and mobs; falling raindrops"),
            Map.entry("arraylist", "List of enabled features"),
            Map.entry("info", "FPS, ping, speed and more"),
            Map.entry("combo", "Hits in a row counter"),
            Map.entry("stats", "Kills and session time"),
            Map.entry("lowhp", "Low health warning"),
            Map.entry("hitmarker", "Hit marker at the crosshair"),
            Map.entry("targetesp", "Beautiful target highlight: crystals, lightning, square and more"),
            Map.entry("killeffect", "Effects and animations on kill"),
            Map.entry("hitsound", "Custom hit sounds"),
            Map.entry("deathpoint", "Marker where you died"),
            Map.entry("items", "Highlights items on the ground through blocks"),
            Map.entry("weather", "Your own weather: snow, rain, clear"),
            Map.entry("blockoverlay", "Outline of the block under the crosshair"),
            Map.entry("skybox", "Sky color, fog, no sun and moon, shader skies"),
            Map.entry("motionblur", "Smooth motion blur"),
            Map.entry("aspect", "Stretched resolution"),
            Map.entry("trails", "A trail behind the player: ribbon, symbols, models"),
            Map.entry("particles", "Custom particles around you"),
            Map.entry("trailparticles", "Stars, hearts, bolts and other particles behind you"),
            Map.entry("shockwaves", "Shockwaves drawn as a block overlay spread from hits and landings"),
            Map.entry("hitparticles", "Particles on hit"),
            Map.entry("fakeplayer", "Training dummy"),
            Map.entry("textureminimalizer", "Blocks, items and chests in one color: a minimal world"),
            Map.entry("fullbright", "Full brightness without torches"),
            Map.entry("norender", "Removes distractions: fire, shake, pumpkin, blindness, totem and more"),
            Map.entry("chinahat", "A cone hat over your head"),
            Map.entry("viewmodel", "Position of items in hands"),
            Map.entry("swing", "Hand swing animations"),
            Map.entry("jumpcircles", "Circles on the ground when jumping"),
            Map.entry("pet", "A pet follows you"),
            Map.entry("custominv", "New look of inventory, chests and hotbar"),
            Map.entry("fpsboost", "More FPS by culling the unneeded"),
            Map.entry("emotes", "Dances and emotes"),
            Map.entry("zoom", "Zoom like a spyglass"),
            Map.entry("sprint", "Sprint without holding the key"),
            Map.entry("nameprotect", "Hides your name on screen"),
            Map.entry("autoeat", "Eats by itself when you are hungry"),
            Map.entry("lockslot", "Locks slots from being dropped"),
            Map.entry("commandfix", "Commands typed in the Russian layout"),
            Map.entry("betteranim", "Animations for inventory, slots, hotbar and tab"),
            Map.entry("customtab", "Custom player list with its own font"),
            Map.entry("customscoreboard", "Custom scoreboard with its own font"),
            Map.entry("itemphysics", "Realistic item drops"),
            Map.entry("cosmetics", "Wardrobe: hats, capes, wings, CS knives"),
            Map.entry("bodyparts", "Removes body parts: head, arms, legs, torso"),
            Map.entry("model", "Your own player model"),
            Map.entry("spin", "Player model spinning"),
            Map.entry("selfnametag", "Your name above your head"));

    public static String desc(String id, String ru) {
        if (!en()) return ru;
        return DESC.getOrDefault(id, ru);
    }
}
