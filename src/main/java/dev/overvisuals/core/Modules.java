package dev.overvisuals.core;

import java.util.List;

public final class Modules {
    private static Setting sat(double def) { return Setting.slider("sat", "Насыщенность", def, 0, 100, 1); }

    /** Настройка с другим значением по умолчанию (для режимов, где по умолчанию не первый пункт). */
    private static Setting def(Setting s, double value) {
        s.value = value;
        return s;
    }

    /** Позиция и размер HUD-элемента (их же двигает редактор HUD). */
    private static Setting[] place(double x, double y) {
        return new Setting[]{Setting.slider("x", "Позиция X, %", x, 0, 100, 0.1),
                Setting.slider("y", "Позиция Y, %", y, 0, 100, 0.1),
                Setting.slider("size", "Размер", 100, 50, 200, 5),
                Setting.slider("alpha", "Непрозрачность", 85, 20, 100, 5)};
    }

    private static Setting[] with(Setting[] a, Setting... b) {
        Setting[] r = java.util.Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        return r;
    }

    public static final Module WATERMARK = new Module("watermark", "Watermark", true, with(place(50, 1),
            Setting.mode("style", "Вид", "Остров", "Полный", "Компактный", "Только логотип", "Modern Island"),
            Setting.text("title", "Надпись", "Over Visuals"),
            Setting.toggle("nick", "Ник и голова", true),
            Setting.toggle("fps", "FPS", true),
            Setting.toggle("ping", "Пинг", true),
            Setting.toggle("time", "Время", false),
            Setting.toggle("server", "Адрес сервера", false),
            Setting.toggle("music", "Плашка «Сейчас играет»", true),
            Setting.toggle("lyrics", "Текст песни", true).when(() -> Modules.WATERMARK.i("style") == 4),
            Setting.toggle("glow", "Мягкое свечение", true),
            Setting.text("source", "Источник музыки", "").hide()));

    public static final Module TARGET_HUD = new Module("targethud", "Target HUD", true, with(place(62, 58),
            Setting.mode("style", "Вид", "Компакт", "Кольцо")));

    public static final Module INVENTORY = new Module("inventory", "Inventory", true, with(place(1, 70),
            Setting.toggle("title", "Заголовок", true)));

    public static final Module POTIONS = new Module("potions", "Potions", true, with(place(1, 30),
            Setting.toggle("bar", "Полоска времени", true)));

    public static final Module ARMOR = new Module("armor", "Armor HUD", true, with(place(42, 82),
            Setting.toggle("hands", "Предметы в руках", true),
            Setting.toggle("percent", "Прочность в %", true)));

    public static final Module KEYSTROKES = new Module("keystrokes", "Keystrokes", true, with(place(1, 45),
            Setting.toggle("mouse", "Кнопки мыши и CPS", true),
            Setting.toggle("space", "Пробел", true)));

    public static final Module COORDS = new Module("coords", "Coordinates", true, with(place(1, 92),
            Setting.toggle("nether", "Координаты в Аду/мире", true),
            Setting.toggle("facing", "Направление", true)));

    public static final Module ARRAY_LIST = new Module("arraylist", "ArrayList", true, with(place(100, 1),
            Setting.hue("hue", "Цвет полоски", 210), sat(60)));

    public static final Module INFO = new Module("info", "Info", true, with(place(1, 6),
            Setting.toggle("attach", "Рядом с Watermark", true),
            Setting.toggle("fps", "FPS", true),
            Setting.toggle("ping", "Пинг", true),
            Setting.toggle("speed", "Скорость, блоков/с", true),
            Setting.toggle("time", "Время", true),
            Setting.toggle("coords", "Координаты", true),
            Setting.toggle("online", "Игроков онлайн", false)));

    public static final Module COMBO = new Module("combo", "Combo Counter", true, with(place(50, 60),
            Setting.slider("window", "Пауза до сброса, сек", 1.5, 0.5, 4, 0.1)));

    public static final Module STATS = new Module("stats", "Session Stats", true, with(place(1, 55),
            Setting.toggle("kd", "K/D", true),
            Setting.toggle("streak", "Серия убийств", true),
            Setting.toggle("time", "Время сессии", true)));

    public static final Module LOW_HP = new Module("lowhp", "Low HP Warning", true,
            Setting.slider("hp", "Порог, сердец", 3, 1, 10, 0.5),
            Setting.slider("strength", "Яркость, %", 70, 20, 100, 5),
            Setting.toggle("pulse", "Пульсация как сердцебиение", true));

    public static final Module HITMARKER = new Module("hitmarker", "Hitmarker", true,
            Setting.slider("size", "Размер", 100, 50, 250, 5),
            Setting.toggle("kill", "Красный при убийстве", true),
            Setting.hue("hue", "Цвет", 0), sat(0));

    /** Общие настройки меню и HUD (не показывается в списке, открывается кнопкой во вкладке HUD). */
    public static final Module MENU = new Module("menu", "Настройки меню", true,
            Setting.mode("type", "Тип меню", "Over", "Обычное", "Пульс", "Rockstar"),
            Setting.toggle("sounds", "Звуки меню", true),
            Setting.mode("style", "Стиль", "Тёмный", "Liquid Glass").when(() -> Modules.MENU.i("type") == 1),
            Setting.mode("view", "Вид меню", "Объёмное в мире", "Обычный").when(() -> Modules.MENU.i("type") == 1),
            Setting.mode("anim", "Анимация меню", "Плавная", "Разбитое стекло", "Разрыв бумаги").when(() -> Modules.MENU.i("type") == 1),
            Setting.slider("glass", "Прозрачность стекла, %", 55, 10, 90, 5).when(() -> Modules.MENU.i("style") == 1 && Modules.MENU.i("type") == 1),
            Setting.slider("menuScale", "Размер меню, %", 100, 60, 150, 5),
            Setting.slider("hudScale", "Размер всего HUD, %", 100, 50, 200, 5),
            Setting.mode("hud", "Стиль HUD", "Quick", "Over"),
            Setting.hue("hue", "Цвет акцента", 0), sat(0),
            Setting.button("editor", "Открыть редактор HUD", () -> net.minecraft.client.MinecraftClient.getInstance()
                    .setScreen(new dev.overvisuals.ui.HudEditor())),
            Setting.button("pvp", "Пресет: PvP", () -> dev.overvisuals.core.Presets.apply(0)),
            Setting.button("pretty", "Пресет: Красивый", () -> dev.overvisuals.core.Presets.apply(1)),
            Setting.button("fps", "Пресет: Максимум FPS", () -> dev.overvisuals.core.Presets.apply(2)),
            Setting.toggle("pause", "Меню паузы Over", true),
            Setting.slider("bg", "Фон главного меню", 4, 0, 5, 1).hide(),
            Setting.slider("otheme", "Тема меню Over", 0, 0, 7, 1).hide(),
            Setting.text("favs", "Избранное", "").hide());

    public static final Module TARGET_ESP = new Module("targetesp", "Target ESP", false,
            Setting.mode("mode", "Режим", "Кристаллы", "Призраки", "Scan", "Круг", "Свечение", "Карты", "Атом", "Сердца", "Квадрат", "Аура", "Молнии"),
            Setting.hue("hue", "Цвет", 200), sat(100),
            Setting.slider("speed", "Скорость", 1, 0.2, 3, 0.1),
            Setting.slider("size", "Размер", 1, 0.5, 2, 0.1),
            Setting.slider("dist", "Расстояние от цели, %", 100, 40, 300, 5));

    public static final Module GLOW_AURA = new Module("glowaura", "GlowAura", false,
            Setting.hue("hue", "Цвет", 300), sat(60),
            Setting.slider("radius", "Размер свечения", 32, 8, 80, 1),
            Setting.slider("power", "Яркость, %", 100, 20, 200, 10),
            Setting.toggle("smoke", "Цветной дым", true),
            Setting.slider("smokeamt", "Сила дыма, %", 100, 10, 100, 5).when(() -> Modules.GLOW_AURA.on("smoke")),
            Setting.slider("smokespeed", "Скорость дыма, %", 100, 10, 300, 10).when(() -> Modules.GLOW_AURA.on("smoke")));

    public static final Module KILL_EFFECT = new Module("killeffect", "Kill Effect", false,
            Setting.mode("mode", "Эффект", dev.overvisuals.visual.KillEffects.NAMES),
            Setting.slider("pieces", "Кусков тела", 26, 10, 60, 2).when(() -> Modules.KILL_EFFECT.i("mode") != 6),
            Setting.slider("speed", "Скорость", 1, 0.5, 2, 0.1),
            Setting.slider("volume", "Громкость, %", 70, 0, 100, 5),
            Setting.toggle("mobs", "Работает на мобах", true),
            Setting.slider("fx", "Частицы, %", 100, 25, 200, 25),
            Setting.toggle("shake", "Тряска камеры", true),
            Setting.hue("hue", "Цвет", 210).hide(), sat(30).hide());

    public static final Module HIT_SOUND = new Module("hitsound", "Hit Sound", false,
            Setting.mode("sound", "Звук удара", "Soft Bell", "Soft Hit", "Bell", "Neverlose", "Soft", "Bell 2",
                    "Minecraft: колокольчик", "Minecraft: опыт", "Minecraft: стрела"),
            Setting.mode("kill", "Звук убийства", "Нет", "Перелив", "Гонг", "Как удар, но выше"),
            Setting.slider("volume", "Громкость, %", 80, 0, 100, 5),
            Setting.slider("pitch", "Высота, %", 100, 50, 200, 5),
            Setting.toggle("random", "Чуть разная высота", true));

    public static final Module DEATH_POINT = new Module("deathpoint", "Death Point", false,
            Setting.toggle("clear", "Убрать, когда дойдёшь", true),
            Setting.hue("hue", "Цвет", 0), sat(70));

    public static final Module ITEM_HIGHLIGHT = new Module("items", "Item Highlight", false,
            Setting.slider("radius", "Радиус, блоков", 24, 8, 48, 1),
            Setting.toggle("names", "Названия и количество", true),
            Setting.toggle("walls", "Видно сквозь блоки", true),
            Setting.toggle("aura", "Аура вокруг предметов", true),
            Setting.hue("hue", "Цвет", 190), sat(40));

    public static final Module WEATHER = new Module("weather", "Weather", false,
            Setting.toggle("clear", "Убрать дождь, снег и грозу (визуально)", true),
            Setting.mode("mode", "Своя погода", "Снег", "Сакура", "Листья", "Звёзды", "Дождь", "Нет"),
            Setting.slider("amount", "Количество", 100, 20, 300, 10).when(() -> Modules.WEATHER.i("mode") != 5));

    public static final Module BLOCK_OVERLAY = new Module("blockoverlay", "Block Overlay", false,
            Setting.hue("hue", "Цвет", 0), sat(0),
            Setting.slider("fill", "Заливка, %", 25, 0, 90, 5),
            Setting.slider("line", "Толщина линии", 2, 0, 6, 0.5));

    public static final Module SKYBOX = new Module("skybox", "Skybox", false,
            Setting.mode("style", "Стиль", "Свой цвет", "Полярное сияние", "Световые волны", "Каустика", "Облака", "Матрица", "Звёздное поле", "Тьма"),
            Setting.slider("sspeed", "Скорость анимации, %", 100, 0, 400, 10).when(() -> Modules.SKYBOX.i("style") >= 2),
            Setting.slider("sscale", "Масштаб рисунка, %", 100, 30, 300, 10).when(() -> Modules.SKYBOX.i("style") >= 2),
            Setting.slider("sint", "Яркость неба, %", 100, 20, 250, 10).when(() -> Modules.SKYBOX.i("style") >= 2),
            Setting.mode("apal", "Цвета сияния", "Зелёное", "Зелёно-розовое", "Синее", "Цвет неба").when(() -> Modules.SKYBOX.i("style") == 1),
            Setting.slider("aint", "Яркость сияния, %", 100, 20, 200, 10).when(() -> Modules.SKYBOX.i("style") == 1),
            Setting.slider("aspeed", "Скорость сияния, %", 100, 0, 400, 10).when(() -> Modules.SKYBOX.i("style") == 1),
            Setting.toggle("astars", "Звёзды", true).when(() -> Modules.SKYBOX.i("style") == 1),
            Setting.toggle("anight", "Ночное освещение мира", true).when(() -> dev.overvisuals.visual.SkyShader.dark()),
            Setting.toggle("aclouds", "Облака", false).when(() -> Modules.SKYBOX.i("style") >= 1),
            Setting.hue("hue", "Цвет неба", 270).when(() -> Modules.SKYBOX.i("style") != 1 || Modules.SKYBOX.i("apal") == 3), sat(60),
            Setting.slider("bright", "Яркость, %", 70, 5, 100, 5),
            Setting.slider("horizon", "Оттенок горизонта", 30, -180, 180, 5).when(() -> Modules.SKYBOX.i("style") == 0),
            Setting.toggle("nosun", "Убрать солнце, луну и звёзды", true).when(() -> Modules.SKYBOX.i("style") == 0),
            Setting.toggle("fog", "Туман", true),
            Setting.slider("fogdist", "Дальность тумана, %", 45, 5, 100, 5).when(() -> Modules.SKYBOX.on("fog")),
            Setting.slider("fogsky", "Туман в небе, %", 35, 0, 100, 5).when(() -> Modules.SKYBOX.on("fog")));

    public static final Module MOTION_BLUR = new Module("motionblur", "Motion Blur", false,
            Setting.slider("strength", "Сила размытия, %", 55, 10, 90, 5));

    public static final Module ASPECT = new Module("aspect", "Aspect Ratio", false,
            Setting.slider("ratio", "Растяг по ширине, %", 130, 50, 200, 5));

    public static final Module TRAILS = new Module("trails", "Trails", false,
            Setting.mode("mode", "Вид", "Простой", "Модель 3D", "Следы", "Светлая лента", "Вода", "Glass Vapour"),
            Setting.hue("hue", "Цвет", 190), sat(60),
            Setting.slider("life", "Длительность, сек", 1.5, 0.3, 6, 0.1),
            Setting.slider("alpha", "Непрозрачность, %", 50, 10, 100, 5),
            Setting.slider("interval", "Копия раз в, мс", 250, 50, 1000, 50).when(() -> Modules.TRAILS.i("mode") == 1));

    public static final Module PARTICLES = new Module("particles", "Particles", false,
            Setting.mode("mode", "Режим", "Шарики", "Снежинки", "Текст", "Сакура"),
            Setting.text("text", "Текст", "Over Visuals").when(() -> Modules.PARTICLES.i("mode") == 2),
            Setting.slider("count", "Количество", 150, 20, 600, 10),
            Setting.slider("radius", "Радиус", 16, 6, 40, 1),
            Setting.slider("size", "Размер", 1, 0.3, 3, 0.1),
            Setting.slider("speed", "Скорость падения", 1, 0.2, 4, 0.1),
            Setting.hue("hue", "Цвет", 200).when(() -> Modules.PARTICLES.i("mode") != 3), sat(40));

    public static final Module HIT_PARTICLES = new Module("hitparticles", "Hit Particles", false,
            Setting.mode("mode", "Режим", "Шарики", "Урон (HP)"),
            Setting.slider("count", "Количество шариков", 20, 5, 80, 1).when(() -> Modules.HIT_PARTICLES.i("mode") == 0),
            Setting.slider("size", "Размер", 1, 0.3, 3, 0.1),
            Setting.mode("palette", "Окраска", "Один цвет", "Переход цвета", "Радуга").when(() -> Modules.HIT_PARTICLES.i("mode") == 0),
            Setting.hue("hue", "Цвет", 45).when(() -> Modules.HIT_PARTICLES.i("mode") == 0 && Modules.HIT_PARTICLES.i("palette") < 2),
            sat(80).when(() -> Modules.HIT_PARTICLES.i("palette") < 2));

    public static final Module FAKE_PLAYER = new Module("fakeplayer", "FakePlayer", false,
            Setting.toggle("armor", "Копировать вашу броню", true),
            Setting.slider("hp", "Здоровье", 20, 2, 20, 2),
            Setting.slider("respawn", "Появление после смерти, сек", 8, 1, 30, 1)).asPlayer();

    public static final Module FULLBRIGHT = new Module("fullbright", "Fullbright", false);

    public static final Module NO_RENDER = new Module("norender", "NoRender", false,
            Setting.toggle("fire", "Огонь на экране", true),
            Setting.toggle("hurtcam", "Тряска при уроне", true),
            Setting.toggle("pumpkin", "Тыква и пудровый снег", true),
            Setting.toggle("water", "Вода и блоки на экране", true),
            Setting.toggle("portal", "Портал и тошнота", true),
            Setting.toggle("blind", "Слепота и тьма", true),
            Setting.toggle("totem", "Анимация тотема", false),
            Setting.toggle("vignette", "Виньетка", true),
            Setting.toggle("bossbar", "Боссбар", false),
            Setting.toggle("scoreboard", "Скорборд", false),
            Setting.toggle("armor", "Броня на игроках и мобах", false),
            Setting.toggle("weather", "Дождь и снег", false));

    /** NoRender включён и пункт key отмечен. */
    public static boolean noRender(String key) { return NO_RENDER.enabled && NO_RENDER.on(key); }

    public static final Module CHINA_HAT = new Module("chinahat", "China Hat", false,
            Setting.hue("hue", "Цвет", 0), sat(80),
            Setting.slider("size", "Размер, %", 100, 50, 200, 5),
            Setting.slider("alpha", "Непрозрачность, %", 60, 15, 100, 5)).asMisc();

    public static final Module VIEW_MODEL = new Module("viewmodel", "View Model", false,
            Setting.slider("x", "Сдвиг вбок", 0, -1, 1, 0.1),
            Setting.slider("y", "Сдвиг вверх", 0, -1, 1, 0.1),
            Setting.slider("z", "Сдвиг вглубь", 0, -1, 1, 0.1),
            Setting.slider("rx", "Поворот X", 0, -180, 180, 5),
            Setting.slider("ry", "Поворот Y", 0, -180, 180, 5),
            Setting.slider("rz", "Поворот Z", 0, -180, 180, 5),
            Setting.slider("scale", "Размер, %", 100, 30, 200, 5)).asMisc();

    public static final Module SWING = new Module("swing", "Swing Animation", false,
            Setting.mode("mode", "Анимация", "Обычная", "Плавная", "Удар сверху", "Вертушка", "Тычок",
                    "Горизонтальный взмах", "Рывок")).asMisc();

    public static final Module JUMP_CIRCLES = new Module("jumpcircles", "Jump Circles", false,
            Setting.hue("hue", "Цвет", 200), sat(80),
            Setting.slider("radius", "Радиус", 1.4, 0.5, 3, 0.1),
            Setting.slider("width", "Толщина", 0.16, 0.04, 0.5, 0.02),
            Setting.slider("life", "Длительность, сек", 0.9, 0.3, 2, 0.1)).asMisc();

    public static final Module PET = new Module("pet", "Pet", false,
            Setting.slider("size", "Размер, %", 100, 25, 1000, 5),
            Setting.slider("distance", "Дистанция, блоков", 1.8, 1, 5, 0.2),
            Setting.button("choose", "Выбрать питомца", () -> net.minecraft.client.MinecraftClient.getInstance()
                    .setScreen(new dev.overvisuals.ui.CosmeticsScreen(dev.overvisuals.cos.Cos.Slot.PET)))).asMisc().asHidden();

    public static final Module BROWSER = new Module("browser", "Browser", false,
            Setting.button("open", "Открыть браузер (/browser)", () -> dev.overvisuals.OverVisuals.openBrowser(null))).asMisc();

    public static final Module CAR = new Module("car", "Car", false,
            Setting.mode("mode", "Режим", "За рулём", "Сам машина", "Садиться и выходить", "Просто модель"),
            Setting.bind("enter", "Сесть / выйти", org.lwjgl.glfw.GLFW.GLFW_KEY_G).when(() -> Modules.CAR.i("mode") == 2),
            Setting.button("place", "Поставить машину рядом со мной", dev.overvisuals.car.Cars::placeHere)
                    .when(() -> Modules.CAR.i("mode") >= 2),
            Setting.mode("car", "Машина", dev.overvisuals.car.CarModel.names()),
            Setting.toggle("factory", "Заводской цвет", true),
            Setting.hue("hue", "Цвет кузова", 0).when(() -> !Modules.CAR.on("factory")),
            sat(80).when(() -> !Modules.CAR.on("factory")),
            Setting.slider("height", "Высота подвески, см", 0, -10, 15, 1),
            Setting.slider("stiff", "Жёсткость подвески, %", 55, 10, 100, 5),
            Setting.slider("travel", "Ход подвески, см", 12, 2, 30, 1),
            Setting.slider("camber", "Развал колёс, °", 0, -15, 10, 1),
            Setting.slider("track", "Вынос колёс, см", 0, -10, 15, 1),
            Setting.slider("wheel", "Размер колёс, %", 100, 70, 140, 5),
            Setting.slider("scale", "Размер машины, %", 100, 50, 150, 5),
            Setting.toggle("steering", "Крутить руль", true)).asMisc();

    public static final Module ITEMS_3D = new Module("items3d", "3D Items", false,
            Setting.mode("shape", "Форма", "Объёмная", "Плоская"),
            Setting.slider("puff", "Объём", 1, 0.4, 1.5, 0.1),
            Setting.toggle("third", "В руках от 3-го лица", true),
            Setting.toggle("ground", "Выброшенные и в рамках", false));

    public static final Module CUSTOM_INV = new Module("custominv", "Custom Inventory", false,
            Setting.toggle("anim", "Анимация открытия", true),
            Setting.toggle("rarity", "Подсветка редкости", true),
            Setting.toggle("accent", "Цвет акцента у курсора", true),
            Setting.toggle("chests", "Сундуки и шалкеры", true),
            Setting.toggle("creative", "Креативный инвентарь", true),
            Setting.toggle("hotbar", "Кастомный хотбар", true));

    public static final Module FPS_BOOST = new Module("fpsboost", "FPS Boost", false,
            Setting.mode("power", "Сила", "Обычная", "Сильная", "Максимальная"),
            Setting.toggle("texanim", "Анимация воды, лавы и огня", true),
            Setting.toggle("unlock", "Снять лимит FPS и VSync", true),
            Setting.toggle("clouds", "Не рисовать облака", true),
            Setting.slider("entities", "Сущности, блоков", 64, 16, 160, 8),
            Setting.slider("items", "Предметы на земле, блоков", 32, 8, 96, 8),
            Setting.toggle("players", "Игроки всегда видны", true),
            Setting.toggle("occlusion", "Не рисовать скрытое за стенами", true),
            Setting.slider("blocks", "Сундуки и таблички, блоков", 48, 16, 128, 8),
            Setting.slider("particles", "Частицы, %", 60, 0, 100, 10),
            Setting.slider("pdist", "Частицы, блоков", 32, 8, 64, 4),
            Setting.toggle("background", "Меньше FPS в фоне", true),
            Setting.slider("bgfps", "FPS в фоне", 15, 5, 60, 5).when(() -> Modules.FPS_BOOST.on("background"))).asMisc();

    public static final Module CLICK_PEARL = new Module("clickpearl", "Click Pearl", false,
            Setting.bind("key", "Клавиша", Setting.mouse(2)),
            Setting.toggle("back", "Вернуть прежний слот", true),
            Setting.toggle("msg", "Сообщение, если жемчуга нет", true)).asMisc();

    public static final Module EMOTES = new Module("emotes", "Emotes", false,
            Setting.mode("mode", "Танец", "Get Griddy", "Rampage", "Floss"),
            Setting.toggle("camera", "Вид от 3-го лица", true),
            Setting.slider("dist", "Отдаление камеры, блоков", 5, 2, 12, 0.5),
            Setting.toggle("kill", "Танец после убийства", false),
            Setting.slider("time", "Танец после убийства, сек", 4, 1, 12, 0.5),
            Setting.slider("volume", "Громкость музыки, %", 60, 0, 100, 5)).asMisc();

    public static final Module POOL = new Module("pool", "Pool", false,
            Setting.slider("volume", "Громкость, %", 80, 0, 100, 5)).asMisc();

    public static final Module ZOOM = new Module("zoom", "Zoom", true,
            Setting.mode("mode", "Клавиша зума (C)", "Удерживать", "Нажать - вкл/выкл"),
            Setting.slider("factor", "Увеличение", 4, 1.5, 10, 0.5),
            Setting.toggle("smooth", "Плавно", true)).asMisc();

    public static final Module TOGGLE_SPRINT = new Module("sprint", "AutoSprint", false).asPlayer();

    public static final Module NAME_PROTECT = new Module("nameprotect", "NameProtect", false,
            Setting.text("name", "Ник вместо вашего", "Player")).asPlayer();

    public static final Module AUTO_EAT = new Module("autoeat", "AutoEat", false,
            Setting.slider("hunger", "Есть, когда сытость ниже", 16, 1, 19, 1),
            Setting.toggle("health", "Есть при низком здоровье", true),
            Setting.slider("hp", "Здоровье ниже", 10, 1, 19, 1).when(() -> Modules.AUTO_EAT.on("health")),
            Setting.toggle("gapple", "Не есть золотые яблоки", true)).asPlayer();

    public static final Module LOCK_SLOT = new Module("lockslot", "LockSlot", false,
            Setting.toggle("all", "Заблокировать все", false),
            Setting.toggle("s1", "1", false), Setting.toggle("s2", "2", false), Setting.toggle("s3", "3", false),
            Setting.toggle("s4", "4", false), Setting.toggle("s5", "5", false), Setting.toggle("s6", "6", false),
            Setting.toggle("s7", "7", false), Setting.toggle("s8", "8", false), Setting.toggle("s9", "9", false)).asPlayer();

    public static final Module COMMAND_FIX = new Module("commandfix", "CommandFix", false,
            Setting.toggle("dot", "Точка в начале = команда", true)).asPlayer();

    public static final Module BETTER_ANIM = new Module("betteranim", "Better Animations", false,
            Setting.toggle("inv", "Открытие инвентаря и сундуков", true),
            Setting.toggle("slots", "Ячейка под курсором увеличивается", true),
            Setting.toggle("pop", "Предмет «впрыгивает» в ячейку", true),
            Setting.toggle("hotbar", "Плавный выбор слота в хотбаре", true),
            Setting.toggle("tab", "Список игроков (Tab) выезжает", true),
            Setting.slider("speed", "Скорость, %", 100, 50, 200, 10));

    public static final Module CUSTOM_TAB = new Module("customtab", "Custom Tab", true,
            Setting.toggle("heads", "Головы игроков", true),
            Setting.toggle("ping", "Пинг в мс", true),
            Setting.toggle("headerfooter", "Хедер и футер сервера", true),
            Setting.slider("rows", "Строк в колонке", 20, 5, 40, 1),
            Setting.slider("y", "Отступ сверху, %", 13, 0, 40, 0.5),
            Setting.slider("size", "Размер", 100, 50, 200, 5),
            Setting.slider("alpha", "Непрозрачность", 85, 20, 100, 5));

    public static final Module CUSTOM_SCOREBOARD = new Module("customscoreboard", "Custom Scoreboard", true, with(place(100, 35),
            Setting.toggle("scores", "Показывать очки", true)));

    public static final Module CROSSHAIR = new Module("crosshair", "Custom Crosshair", true,
            Setting.mode("style", "Вид", "Крест", "Крест с точкой", "Точка", "Круг", "Круг с точкой", "Уголки"),
            Setting.hue("hue", "Цвет", 0), sat(0),
            Setting.slider("len", "Длина", 5, 1, 20, 0.5),
            Setting.slider("gap", "Зазор", 2.5, 0, 12, 0.5),
            Setting.slider("thick", "Толщина", 1.5, 0.5, 5, 0.25),
            Setting.toggle("outline", "Обводка", true),
            Setting.toggle("dynamic", "Расходится при движении и ударе", true),
            Setting.toggle("target", "Красный при наведении на сущность", true),
            Setting.toggle("cooldown", "Индикатор удара вокруг", true));

    public static final Module ITEM_PHYSICS = new Module("itemphysics", "Item Physics", false,
            Setting.slider("spin", "Вращение в полёте, %", 100, 0, 300, 10),
            Setting.toggle("flat", "Ложатся плашмя", true));

    public static final Module CHESS = new Module("chess", "Chess", false,
            Setting.mode("bot", "Сложность бота", "Лёгкий", "Средний", "Сложный"),
            Setting.mode("color", "Играть за", "Белых", "Чёрных", "Случайно"),
            Setting.toggle("hints", "Подсказки ходов", true),
            Setting.slider("volume", "Громкость, %", 80, 0, 100, 5),
            Setting.hue("hue", "Цвет подсветки", 190), sat(70)).asMisc();

    public static final Module COSMETICS = new Module("cosmetics", "Cosmetics", false,
            Setting.text("head", "Голова", "").hide(), Setting.text("body", "Одежда", "").hide(),
            Setting.text("cape", "Плащ", "").hide(), Setting.text("back", "Спина", "").hide(),
            Setting.text("neck", "Ожерелье", "").hide(), Setting.text("wrist", "Часы", "").hide(),
            Setting.text("character", "Персонаж", "").hide(), Setting.text("pet", "Питомец", "").hide(),
            Setting.text("weapon_cos", "Оружие", "").hide(), Setting.text("bow", "Лук", "").hide(),
            Setting.text("elytra", "Элитры", "").hide(), Setting.text("pulsecos", "Косметика Пульса", "").hide(), Setting.text("edits", "Правки моделей", "").hide(),
            Setting.text("skin_axe", "", "").hide(), Setting.text("skin_pickaxe", "", "").hide(), Setting.text("skin_shovel", "", "").hide(),
            Setting.text("skin_hoe", "", "").hide(), Setting.text("skin_mace", "", "").hide(), Setting.text("skin_trident", "", "").hide(),
            Setting.text("skin_shield", "", "").hide(), Setting.text("skin_totem", "", "").hide(), Setting.text("skin_gapple", "", "").hide(),
            Setting.text("skin_egapple", "", "").hide(), Setting.text("skin_crystal", "", "").hide(), Setting.text("skin_anchor", "", "").hide(),
            Setting.text("skin_rod", "", "").hide(), Setting.text("skin_brush", "", "").hide(), Setting.text("skin_shears", "", "").hide(),
            Setting.text("skin_firework", "", "").hide(), Setting.text("skin_bow", "", "").hide(), Setting.text("skin_crossbow", "", "").hide(),
            Setting.mode("weapon", "Нож вместо меча", dev.overvisuals.visual.Weapons.NAMES),
            Setting.button("wardrobe", "Открыть гардероб", () -> net.minecraft.client.MinecraftClient.getInstance()
                    .setScreen(new dev.overvisuals.ui.CosmeticsScreen()))).asMisc().asHidden();

    public static final Module MODEL = new Module("model", "Model", false,
            Setting.mode("file", "Модель", dev.overvisuals.model.BBRender.names()),
            Setting.slider("scale", "Размер, %", 100, 20, 300, 5)).asMisc();

    public static final Module SPIN = new Module("spin", "Spin", false,
            Setting.slider("speed", "Скорость, °/сек", 360, 30, 1440, 30),
            Setting.mode("dir", "Направление", "По часовой", "Против часовой")).asMisc();

    public static final Module SELF_NAMETAG = new Module("selfnametag", "Self Nametag", false,
            Setting.toggle("logo", "Значок OV у игроков с модом", true)).asMisc();


    // ===================== v93 =====================
    public static final Module NAMETAGS = new Module("nametags", "Nametags", false,
            Setting.toggle("health", "Здоровье", true),
            Setting.toggle("armor", "Броня и предметы", true),
            Setting.toggle("ping", "Пинг", true),
            Setting.toggle("dist", "Расстояние", false),
            Setting.toggle("mobs", "У мобов", false),
            Setting.slider("range", "Дальность показа ников, блоков", 64, 8, 256, 4),
            Setting.slider("mobrange", "Дальность для мобов, блоков", 32, 8, 128, 4).when(() -> Modules.NAMETAGS.on("mobs")),
            Setting.slider("scale", "Размер, %", 100, 50, 200, 5),
            Setting.slider("alpha", "Непрозрачность фона, %", 70, 10, 100, 5));

    public static final Module SHADERS = new Module("shaders", "Shaders", false,
            Setting.mode("preset", "Пресет", "Мягкий", "Ультра", "Кино", "Свой"),
            Setting.slider("bloom", "Свечение (Bloom), %", 45, 0, 150, 5).when(() -> Modules.SHADERS.i("preset") == 3),
            Setting.slider("rays", "Лучи солнца, %", 60, 0, 150, 5).when(() -> Modules.SHADERS.i("preset") == 3),
            Setting.slider("ao", "Мягкие тени (AO), %", 60, 0, 150, 5).when(() -> Modules.SHADERS.i("preset") == 3),
            Setting.slider("dof", "Размытие фона (DOF), %", 0, 0, 150, 5).when(() -> Modules.SHADERS.i("preset") == 3),
            Setting.slider("vibrance", "Сочность цвета, %", 25, -50, 100, 5).when(() -> Modules.SHADERS.i("preset") == 3),
            Setting.slider("contrast", "Контраст, %", 10, -50, 60, 5).when(() -> Modules.SHADERS.i("preset") == 3),
            Setting.slider("sharp", "Резкость, %", 30, 0, 100, 5).when(() -> Modules.SHADERS.i("preset") == 3),
            Setting.slider("vignette", "Виньетка, %", 30, 0, 100, 5).when(() -> Modules.SHADERS.i("preset") == 3),
            Setting.slider("chroma", "Хром. аберрация, %", 0, 0, 100, 5).when(() -> Modules.SHADERS.i("preset") == 3),
            Setting.slider("grain", "Зерно плёнки, %", 0, 0, 100, 5).when(() -> Modules.SHADERS.i("preset") == 3),
            Setting.slider("warm", "Тёплый свет, %", 15, -50, 60, 5).when(() -> Modules.SHADERS.i("preset") == 3));

    public static final Module HAND_SHADER = new Module("handshader", "Hand Shader", false,
            Setting.mode("mode", "Стиль неба", "Полярное сияние", "Световые волны", "Каустика", "Облака", "Матрица", "Звёздное поле", "Тьма"),
            Setting.hue("hue", "Цвет", 270), sat(65),
            Setting.slider("power", "Сила, %", 70, 10, 100, 5),
            Setting.slider("speed", "Скорость, %", 100, 0, 300, 10));

    public static final Module TIME_CHANGER = new Module("timechanger", "Time Changer", false,
            Setting.mode("mode", "Время", "Утро", "День", "Закат", "Ночь", "Своё", "Быстрый цикл"),
            Setting.slider("time", "Время (тики)", 6000, 0, 24000, 250).when(() -> Modules.TIME_CHANGER.i("mode") == 4),
            Setting.slider("speed", "Скорость цикла, x", 20, 2, 200, 2).when(() -> Modules.TIME_CHANGER.i("mode") == 5));

    public static final Module BREADCRUMBS = new Module("breadcrumbs", "Breadcrumbs", false,
            Setting.hue("hue", "Цвет", 160), sat(70),
            Setting.slider("length", "Длина, точек", 300, 50, 2000, 50),
            Setting.slider("width", "Толщина", 0.06, 0.02, 0.2, 0.01),
            Setting.toggle("fade", "Затухание к хвосту", true),
            Setting.button("clear", "Очистить след", () -> dev.overvisuals.visual.WorldPlus.clearCrumbs()));

    public static final Module TRAJECTORIES = new Module("trajectories", "Trajectories", false,
            Setting.hue("hue", "Цвет", 45), sat(80),
            Setting.toggle("bow", "Лук и арбалет", true),
            Setting.toggle("pearl", "Эндер-жемчуг", true),
            Setting.toggle("throw", "Снежки, яйца, зелья, трезубец", true),
            Setting.toggle("hit", "Показывать цель попадания", true));

    public static final Module DAMAGE_NUMBERS = new Module("damagenumbers", "Damage Numbers", false,
            Setting.slider("size", "Размер, %", 100, 50, 250, 10),
            Setting.toggle("heal", "Лечение зелёным", true),
            Setting.toggle("crit", "Крит крупнее и жёлтый", true),
            Setting.slider("life", "Длительность, сек", 1.2, 0.5, 3, 0.1));

    public static final Module BLOCK_BREAK = new Module("blockbreak", "Block Break", false,
            Setting.toggle("progress", "Заливка прогресса ломания", true),
            Setting.toggle("shatter", "Блок рассыпается на кусочки", true),
            Setting.slider("pieces", "Кусочков", 14, 4, 40, 1).when(() -> Modules.BLOCK_BREAK.on("shatter")),
            Setting.hue("hue", "Цвет заливки", 0), sat(0));

    public static final Module NOTIFICATIONS = new Module("notifications", "Notifications", true, with(place(99, 80),
            Setting.toggle("modules", "Вкл/выкл функций", true),
            Setting.toggle("totem", "Тотем сработал", true),
            Setting.toggle("lowdura", "Броня ломается", true),
            Setting.slider("time", "Показывать, сек", 2.5, 1, 6, 0.5)));

    public static final Module COOLDOWNS = new Module("cooldowns", "Cooldowns", true, with(place(60, 70),
            Setting.toggle("attack", "Откат удара", true),
            Setting.toggle("items", "Предметы (жемчуг, щит...)", true)));

    public static final Module HOTKEYS = new Module("hotkeys", "Hotkeys", true, with(place(22, 1)));

    public static final Module STAFF = new Module("stafflist", "Staff List", true, with(place(22, 20),
            Setting.slider("max", "Сколько показывать", 8, 1, 20, 1)));

    public static final Module BETTER_NEAR = new Module("betternear", "Better Near", true, with(place(1, 38),
            Setting.slider("range", "Радиус, блоков", 64, 8, 256, 4),
            Setting.slider("max", "Сколько игроков показывать", 5, 1, 12, 1),
            Setting.toggle("health", "Полоска здоровья", true),
            Setting.toggle("arrow", "Стрелка направления", true),
            Setting.toggle("hide", "Прятать, когда никого нет", true)));

    public static final Module RADAR = new Module("radar", "Radar", true, with(place(99, 22),
            Setting.slider("range", "Радиус, блоков", 48, 16, 128, 8),
            Setting.toggle("players", "Игроки", true),
            Setting.toggle("mobs", "Враждебные мобы", true),
            Setting.toggle("animals", "Животные", false),
            Setting.toggle("names", "Ники игроков", true)));

    public static final Module TOTEMS = new Module("totems", "Totem Counter", true, with(place(46, 76),
            Setting.toggle("hide", "Скрывать, если тотемов нет", false)));

    public static final Module DURABILITY = new Module("durability", "Durability Warning", true, with(place(50, 30),
            Setting.slider("percent", "Порог, %", 15, 3, 50, 1),
            Setting.toggle("sound", "Звук предупреждения", true)));

    public static final Module SERVER_INFO = new Module("serverinfo", "Server Info", true, with(place(1, 20),
            Setting.toggle("ip", "Адрес", true),
            Setting.toggle("tps", "TPS", true),
            Setting.toggle("ping", "Пинг", true),
            Setting.toggle("online", "Онлайн", true),
            Setting.toggle("brand", "Ядро сервера", false)));

    public static final Module MUSIC = new Module("musicplayer", "Music Player", true, with(place(1, 80),
            Setting.toggle("cover", "Обложка", true),
            Setting.toggle("bar", "Полоса прогресса", true),
            Setting.toggle("hide", "Скрывать без музыки", true)));

    public static final Module FREELOOK = new Module("freelook", "Freelook", false,
            Setting.bind("key", "Клавиша (удерживать)", org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_ALT),
            Setting.mode("mode", "Режим", "Удерживать", "Нажать - вкл/выкл"),
            Setting.toggle("third", "Камера от 3-го лица", true)).asPlayer();

    public static final Module TOGGLE_SNEAK = new Module("togglesneak", "Toggle Sneak", false,
            Setting.toggle("show", "Надпись «Присед» на экране", true)).asPlayer();

    public static final Module AUTO_RESPAWN = new Module("autorespawn", "Auto Respawn", false,
            Setting.slider("delay", "Задержка, сек", 0.5, 0, 5, 0.1),
            Setting.toggle("coords", "Написать в чат, где умер", true)).asPlayer();

    public static final Module AUTO_GG = new Module("autogg", "Auto GG", false,
            Setting.text("message", "Сообщение", "gg"),
            Setting.slider("delay", "Задержка, сек", 1, 0, 5, 0.5),
            Setting.text("words", "Слова конца игры (через ;)", "победил;выиграл;победа;won the game;winner;game over;игра окончена")).asPlayer();

    public static final Module AUTO_TOOL = new Module("autotool", "Auto Tool", false,
            Setting.toggle("back", "Вернуть прежний слот", true),
            Setting.toggle("sword", "Меч для паутины и бамбука", true)).asPlayer();

    public static final Module CHAT_PLUS = new Module("chatplus", "Chat+", false,
            Setting.toggle("time", "Время у сообщений", true),
            Setting.toggle("stack", "Сворачивать повторы (x2)", true),
            Setting.toggle("history", "Длинная история (1000)", true)).asMisc();

    public static final Module SCREENSHOT = new Module("screenshot", "Screenshot+", false,
            Setting.bind("key", "Клавиша скриншота", 301),
            Setting.toggle("chat", "Сообщение в чате", true),
            Setting.toggle("copy", "Копировать в буфер обмена", true),
            Setting.toggle("preview", "Превью на экране", true)).asMisc();

    public static final Module WAYPOINTS = new Module("waypoints", "Waypoints", false,
            Setting.button("add", "Поставить точку здесь", () -> dev.overvisuals.visual.WorldPlus.addWaypoint(null)),
            Setting.button("clear", "Удалить все точки этого мира", () -> dev.overvisuals.visual.WorldPlus.clearWaypoints()),
            Setting.toggle("beam", "Луч в небо", true),
            Setting.toggle("dist", "Расстояние", true),
            Setting.slider("range", "Дальность показа меток, блоков", 1000, 16, 5000, 16),
            Setting.hue("hue", "Цвет", 120), sat(70),
            Setting.text("list", "Точки", "").hide()).asMisc();

    static {
        SELF_NAMETAG.enabled = true; // включено по умолчанию, пока не выключите
        MENU.enabled = true;
        BETTER_ANIM.enabled = true;
        CUSTOM_TAB.enabled = true;
        CUSTOM_SCOREBOARD.enabled = true;
        CROSSHAIR.enabled = true;
    }

    public static final List<Module> ALL = List.of(WATERMARK, TARGET_HUD, INVENTORY, POTIONS, ARMOR, KEYSTROKES, COORDS,
            ARRAY_LIST, INFO, HITMARKER, CAR, BROWSER, COMBO, STATS, LOW_HP, MENU, TARGET_ESP, GLOW_AURA, KILL_EFFECT, HIT_SOUND, DEATH_POINT, ITEM_HIGHLIGHT, WEATHER,
            BLOCK_OVERLAY, SKYBOX, MOTION_BLUR, ASPECT, TRAILS, PARTICLES, HIT_PARTICLES, FAKE_PLAYER,
            FULLBRIGHT, NO_RENDER, CHINA_HAT, VIEW_MODEL, SWING, ITEMS_3D, CUSTOM_INV, FPS_BOOST, CLICK_PEARL, JUMP_CIRCLES, PET, EMOTES, POOL, CHESS, ZOOM, TOGGLE_SPRINT, COSMETICS, SPIN, SELF_NAMETAG,
            NAME_PROTECT, AUTO_EAT, LOCK_SLOT, COMMAND_FIX, ITEM_PHYSICS, BETTER_ANIM, CUSTOM_TAB, CUSTOM_SCOREBOARD, CROSSHAIR,
            NAMETAGS, SHADERS, HAND_SHADER, TIME_CHANGER, BREADCRUMBS, TRAJECTORIES, DAMAGE_NUMBERS, BLOCK_BREAK,
            NOTIFICATIONS, COOLDOWNS, HOTKEYS, STAFF, BETTER_NEAR, RADAR, TOTEMS, DURABILITY, SERVER_INFO, MUSIC,
            FREELOOK, TOGGLE_SNEAK, AUTO_RESPAWN, AUTO_GG, AUTO_TOOL, CHAT_PLUS, SCREENSHOT, WAYPOINTS);
}
