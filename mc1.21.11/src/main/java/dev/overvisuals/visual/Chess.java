package dev.overvisuals.visual;

import dev.overvisuals.core.Modules;
import dev.overvisuals.net.OvNetwork;
import dev.overvisuals.net.OvUsers;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;

/**
 * 3D-шахматы, как бильярд: стол с доской появляется перед вами. У дальнего края висят голограммы-кнопки:
 * "Играть с ботом" и "Выбрать игрока" (игрок тоже должен быть с Over Visuals). Фигуры выбираются взглядом и ЛКМ.
 * Ходы между игроками идут через сервер с модом, а если его нет - скрытыми личными сообщениями (/msg).
 */
public final class Chess {
    private enum State { MENU, PICK, INVITING, PLAY, OVER }

    /** Размеры в блоках: клетка, рамка, высота столешницы. */
    private static final double S = 0.2, HALF = 4 * S, FRAME = 0.11, H = 0.8;
    private static final String TAG = "ovchess:";

    private static State state = State.MENU;
    private static Vec3d origin, fwd, right;
    private static final Vec3d UP = new Vec3d(0, 1, 0);

    private static ChessRules game = new ChessRules();
    private static int myColor = 1;
    private static boolean vsBot;
    private static int selected = -1, hoverSq = -1, lastFrom = -1, lastTo = -1;
    private static List<Integer> legal = List.of();
    private static String hoverBtn;
    private static boolean wasPressed;
    private static String result = "";
    private static float clock, stateTime, noticeUntil;
    private static String notice = "";
    private static long last = System.nanoTime();
    private static final Random RND = new Random();

    // онлайн
    private static UUID oppId;
    private static String oppName = "";
    private static String sid = "";
    private static float oppMissing;
    private record Invite(UUID from, String name, String sid, int inviterColor, float time) {}
    private static Invite invite;

    // бот
    private static volatile int botMove = -1, botGen;
    private static volatile boolean botBusy;
    private static float botStart;

    // анимация хода
    private record Anim(int piece, int from, int to, int captured, int capSq, float start, int rookFrom, int rookTo) {}
    private static Anim anim;
    private static final float ANIM = 0.38f;

    private Chess() {}

    public static void reset() {
        origin = null;
        state = State.MENU;
        anim = null;
        selected = -1;
        botBusy = false;
        botMove = -1;
        invite = null;
    }

    /** Пока вы смотрите на доску или кнопку, ЛКМ не уходит в игру. */
    public static boolean blocking() {
        return Modules.CHESS.enabled && origin != null && (hoverBtn != null || hoverSq >= 0);
    }

    private static float volume() { return Modules.CHESS.f("volume") / 100f; }

    // ================= размещение и координаты =================
    private static void place(MinecraftClient mc) {
        Vec3d look = mc.player.getRotationVector();
        Vec3d f = new Vec3d(look.x, 0, look.z);
        fwd = f.lengthSquared() < 1e-4 ? new Vec3d(0, 0, 1) : f.normalize();
        right = fwd.crossProduct(UP).normalize();
        origin = mc.player.getEntityPos().add(fwd.multiply(HALF + FRAME + 0.95));
    }

    private static Vec3d world(double x, double y, double z) {
        return origin.add(right.multiply(x)).add(0, y, 0).add(fwd.multiply(z));
    }

    /** Центр клетки (вид со своей стороны: свои фигуры ближе). */
    private static Vec3d square(int sq, double y) {
        int f = sq & 7, r = sq >> 3;
        double x = myColor > 0 ? (f - 3.5) * S : (3.5 - f) * S, z = myColor > 0 ? (r - 3.5) * S : (3.5 - r) * S;
        return world(x, y, z);
    }

    private static int squareAt(double x, double z) {
        int f = (int) Math.floor(x / S + 4), r = (int) Math.floor(z / S + 4);
        if (f < 0 || f > 7 || r < 0 || r > 7) return -1;
        if (myColor < 0) {
            f = 7 - f;
            r = 7 - r;
        }
        return r * 8 + f;
    }

    // ================= кнопки-голограммы =================
    private record Btn(String id, String text, double x, double y, double w, double h, int color, boolean click) {}

    private static final int CYAN = 0xFF5FE3FF, GREEN = 0xFF6BFFB0, RED = 0xFFFF6A7A, GOLD = 0xFFFFD27A;

    private static List<Btn> buttons(MinecraftClient mc) {
        List<Btn> b = new ArrayList<>();
        double y0 = H + 0.62;
        switch (state) {
            case MENU -> {
                if (invite != null) {
                    b.add(new Btn("", invite.name() + " зовёт сыграть", 0, y0 + 0.36, 1.5, 0.2, GOLD, false));
                    b.add(new Btn("accept", "Принять", -0.48, y0, 0.86, 0.26, GREEN, true));
                    b.add(new Btn("decline", "Отклонить", 0.48, y0, 0.86, 0.26, RED, true));
                } else {
                    b.add(new Btn("", "Шахматы", 0, y0 + 0.36, 0.9, 0.2, 0xFFFFFFFF, false));
                    b.add(new Btn("bot", "Играть с ботом", -0.5, y0, 0.9, 0.28, CYAN, true));
                    b.add(new Btn("pick", "Выбрать игрока", 0.5, y0, 0.9, 0.28, GREEN, true));
                }
            }
            case PICK -> {
                List<String[]> list = candidates(mc);
                b.add(new Btn("", list.isEmpty() ? "Рядом нет игроков с Over Visuals" : "Выберите игрока", 0, y0 + 0.5,
                        list.isEmpty() ? 1.9 : 1.2, 0.2, 0xFFFFFFFF, false));
                for (int i = 0; i < list.size(); i++) {
                    double x = list.size() == 1 ? 0 : (i % 2 == 0 ? -0.45 : 0.45);
                    b.add(new Btn("p:" + list.get(i)[0], list.get(i)[1], x, y0 + 0.2 - (i / 2) * 0.27, 0.82, 0.22, GREEN, true));
                }
                b.add(new Btn("back", "Назад", 0, y0 + 0.2 - ((list.size() + 1) / 2) * 0.27 - 0.05, 0.6, 0.2, 0xFFB8C0D0, true));
            }
            case INVITING -> {
                b.add(new Btn("", "Ждём ответа: " + oppName, 0, y0 + 0.3, 1.5, 0.22, GOLD, false));
                b.add(new Btn("cancel", "Отмена", 0, y0, 0.7, 0.24, RED, true));
            }
            case PLAY -> {
                String text;
                int color = 0xFFFFFFFF;
                if (anim != null) text = " ";
                else if (game.side == myColor) {
                    text = game.inCheck(myColor) ? "Шах! Ваш ход" : "Ваш ход";
                    color = game.inCheck(myColor) ? RED : GREEN;
                } else text = vsBot ? "Бот думает..." : "Ходит " + oppName;
                b.add(new Btn("", text, 0, H + 0.42, 1.2, 0.18, color, false));
                b.add(new Btn("resign", "Сдаться", HALF + FRAME + 0.42, H + 0.3, 0.55, 0.18, RED, true));
            }
            case OVER -> {
                b.add(new Btn("", result, 0, y0 + 0.36, 1.7, 0.22, GOLD, false));
                b.add(new Btn("again", "Ещё раз", -0.45, y0, 0.8, 0.26, CYAN, true));
                b.add(new Btn("menu", "Меню", 0.45, y0, 0.8, 0.26, 0xFFB8C0D0, true));
            }
        }
        return b;
    }

    /** Центр кнопки: над дальним краем доски (кнопка "Сдаться" - сбоку). */
    private static Vec3d btnCenter(Btn b) {
        double z = b.id().equals("resign") ? 0 : HALF + FRAME + 0.25;
        double bob = Math.sin(clock * 1.6 + b.x() * 3) * 0.015;
        return world(b.x(), b.y() + bob, z);
    }

    /** Игроки с модом: рядом в мире и в списке игроков сервера. Возвращает пары {uuid, ник}. */
    private static List<String[]> candidates(MinecraftClient mc) {
        List<String[]> out = new ArrayList<>();
        List<UUID> seen = new ArrayList<>();
        if (mc.world != null) {
            for (PlayerEntity p : mc.world.getPlayers()) {
                if (p == mc.player || !OvUsers.has(p)) continue;
                seen.add(p.getUuid());
                out.add(new String[]{p.getUuid().toString(), p.getName().getString()});
            }
        }
        if (mc.getNetworkHandler() != null) {
            for (PlayerListEntry e : mc.getNetworkHandler().getPlayerList()) {
                UUID id = e.getProfile().id();
                if (id.equals(mc.player.getUuid()) || seen.contains(id) || !OvUsers.has(id)) continue;
                out.add(new String[]{id.toString(), e.getProfile().name()});
            }
        }
        return out.size() > 6 ? out.subList(0, 6) : out;
    }

    // ================= главный цикл =================
    public static void render(MinecraftClient mc) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        if (!Modules.CHESS.enabled || mc.player == null) {
            if (origin != null) {
                if (state == State.PLAY && !vsBot || state == State.INVITING) send("BYE", "-");
                reset();
            }
            hoverBtn = null;
            hoverSq = -1;
            return;
        }
        clock += dt;
        stateTime += dt;
        if (origin == null) place(mc);
        if (mc.player.getEntityPos().squaredDistanceTo(origin) > 64 * 64) {
            hoverBtn = null;
            hoverSq = -1;
            return;
        }
        logic(mc, dt);
        input(mc);
        draw(mc);
    }

    private static void logic(MinecraftClient mc, float dt) {
        if (anim != null && clock - anim.start() > ANIM) anim = null;
        if (invite != null && clock - invite.time() > 60) invite = null;
        if (state == State.INVITING && stateTime > 60) {
            setState(State.MENU);
            say(oppName + " не ответил");
        }
        if (state != State.PLAY) return;
        // бот
        if (vsBot && game.side != myColor && anim == null) {
            if (!botBusy && botMove < 0) {
                botBusy = true;
                botStart = clock;
                ChessRules copy = game.copy();
                int level = Modules.CHESS.i("bot"), gen = botGen;
                Thread t = new Thread(() -> {
                    int m = copy.best(level, new Random());
                    if (gen == botGen) botMove = m;
                    botBusy = false;
                }, "OverVisuals chess bot");
                t.setDaemon(true);
                t.start();
            } else if (!botBusy && botMove >= 0 && clock - botStart > 0.7f) {
                int m = botMove;
                botMove = -1;
                if (game.legal().contains(m)) doMove(m, false);
            }
        }
        // соперник вышел с сервера
        if (!vsBot && mc.getNetworkHandler() != null) {
            boolean online = mc.getNetworkHandler().getPlayerListEntry(oppId) != null;
            oppMissing = online ? 0 : oppMissing + dt;
            if (oppMissing > 5) finish("Соперник вышел", false);
        }
    }

    private static void setState(State s) {
        state = s;
        stateTime = 0;
        selected = -1;
    }

    private static void say(String text) {
        notice = text;
        noticeUntil = clock + 3.5f;
    }

    // ================= ввод =================
    private static void input(MinecraftClient mc) {
        Vec3d eye = mc.player.getCameraPosVec(1f), dir = mc.player.getRotationVec(1f);
        hoverBtn = null;
        hoverSq = -1;
        boolean near = eye.distanceTo(origin.add(0, H, 0)) < 6 && mc.currentScreen == null;
        if (near) {
            double best = 9;
            for (Btn b : buttons(mc)) {
                if (!b.click()) continue;
                Vec3d c = btnCenter(b);
                double den = dir.dotProduct(fwd);
                if (Math.abs(den) < 1e-4) continue;
                double t = c.subtract(eye).dotProduct(fwd) / den;
                if (t <= 0 || t > best) continue;
                Vec3d p = eye.add(dir.multiply(t)).subtract(c);
                if (Math.abs(p.dotProduct(right)) < b.w() / 2 && Math.abs(p.y) < b.h() / 2) {
                    best = t;
                    hoverBtn = b.id();
                }
            }
            if (hoverBtn == null && state == State.PLAY && Math.abs(dir.y) > 1e-4) {
                double t = (origin.y + H + 0.017 - eye.y) / dir.y;
                if (t > 0 && t < 8) {
                    Vec3d p = eye.add(dir.multiply(t)).subtract(origin);
                    hoverSq = squareAt(p.dotProduct(right), p.dotProduct(fwd));
                }
            }
        }
        boolean pressed = mc.options.attackKey.isPressed();
        if (pressed && !wasPressed) {
            if (hoverBtn != null) click(mc, hoverBtn);
            else if (hoverSq >= 0) clickSquare(hoverSq);
        }
        wasPressed = pressed;
    }

    private static void click(MinecraftClient mc, String id) {
        Sounds.play("click", volume() * 0.6f);
        switch (id) {
            case "bot" -> startGame(true, pickColor());
            case "pick" -> setState(State.PICK);
            case "back", "menu" -> setState(State.MENU);
            case "cancel" -> {
                send("BYE", "-");
                setState(State.MENU);
            }
            case "accept" -> {
                Invite inv = invite;
                invite = null;
                if (inv == null) return;
                oppId = inv.from();
                oppName = inv.name();
                sid = inv.sid();
                send("ACC", "-");
                startGame(false, -inv.inviterColor());
            }
            case "decline" -> {
                Invite inv = invite;
                invite = null;
                if (inv != null) sendTo(inv.from(), inv.name(), inv.sid(), "DEC", "-");
            }
            case "resign" -> {
                if (!vsBot) send("RES", "-");
                finish("Вы сдались", false);
            }
            case "again" -> {
                if (vsBot) startGame(true, pickColor());
                else inviteTo(oppId, oppName);
            }
            default -> {
                if (id.startsWith("p:")) {
                    UUID u = UUID.fromString(id.substring(2));
                    for (String[] c : candidates(mc)) if (c[0].equals(id.substring(2))) inviteTo(u, c[1]);
                }
            }
        }
    }

    private static int pickColor() {
        int c = Modules.CHESS.i("color");
        return c == 0 ? 1 : c == 1 ? -1 : (RND.nextBoolean() ? 1 : -1);
    }

    private static void inviteTo(UUID id, String name) {
        oppId = id;
        oppName = name;
        sid = Integer.toString(RND.nextInt(1 << 30), 36);
        myColor = pickColor();
        send("INV", myColor > 0 ? "w" : "b");
        setState(State.INVITING);
    }

    private static void startGame(boolean bot, int color) {
        vsBot = bot;
        myColor = color;
        game = new ChessRules();
        lastFrom = lastTo = -1;
        anim = null;
        botGen++;
        botMove = -1;
        oppMissing = 0;
        setState(State.PLAY);
        Sounds.play("chime", volume() * 0.5f);
    }

    private static void clickSquare(int sq) {
        if (state != State.PLAY || anim != null || game.side != myColor) return;
        int p = game.board[sq];
        if (selected >= 0) {
            for (int m : legal) {
                if (ChessRules.from(m) == selected && ChessRules.to(m) == sq && (ChessRules.promo(m) == 0 || ChessRules.promo(m) == 5)) {
                    doMove(m, true);
                    return;
                }
            }
        }
        if (p != 0 && Integer.signum(p) == myColor) {
            selected = sq == selected ? -1 : sq;
            legal = game.legal();
            Sounds.play("click", volume() * 0.3f);
        } else selected = -1;
    }

    private static void doMove(int m, boolean mine) {
        int f = ChessRules.from(m), t = ChessRules.to(m), piece = game.board[f];
        int capSq = t, captured = game.board[t];
        if (Math.abs(piece) == 1 && t == game.ep) {
            capSq = t - 8 * game.side;
            captured = game.board[capSq];
        }
        int rookFrom = -1, rookTo = -1;
        if (Math.abs(piece) == 6 && Math.abs(t - f) == 2) {
            rookFrom = t > f ? t + 1 : t - 2;
            rookTo = t > f ? t - 1 : t + 1;
        }
        game.apply(m);
        anim = new Anim(ChessRules.promo(m) != 0 ? ChessRules.promo(m) * Integer.signum(piece) : piece, f, t, captured, capSq, clock,
                rookFrom, rookTo);
        lastFrom = f;
        lastTo = t;
        selected = -1;
        legal = List.of();
        Sounds.play(captured != 0 ? "pocket" : "click", volume());
        if (mine && !vsBot) send("MV", ChessRules.name(m));
        int r = game.result();
        if (r == 1) {
            boolean iWon = game.side != myColor;
            finish(iWon ? "Мат! Вы победили" : "Мат. Вы проиграли", iWon);
        } else if (r == 2) finish("Пат - ничья", false);
        else if (r == 3) finish("Ничья", false);
        else if (game.inCheck(game.side)) Sounds.play("pop", volume() * 0.5f);
    }

    private static void finish(String text, boolean win) {
        result = text;
        setState(State.OVER);
        if (win) Sounds.play("chime", volume());
    }

    // ================= сеть =================
    private static void send(String type, String arg) {
        if (oppId != null) sendTo(oppId, oppName, sid, type, arg);
    }

    private static void sendTo(UUID to, String name, String session, String type, String arg) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.getNetworkHandler() == null) return;
        String data = session + "|" + type + "|" + arg;
        if (ClientPlayNetworking.canSend(OvNetwork.ChessMsg.ID)) {
            ClientPlayNetworking.send(new OvNetwork.ChessMsg(to, mc.player.getUuid(), data));
        } else {
            // сервер без мода: скрытое личное сообщение, мод у соперника его спрячет и прочитает
            mc.getNetworkHandler().sendChatCommand("msg " + name + " " + TAG + mc.player.getName().getString() + "|" + data);
        }
    }

    /** Пакет от сервера с модом. */
    public static void receive(UUID from, String data) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.getNetworkHandler() == null) return;
        PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(from);
        handle(from, e == null ? "?" : e.getProfile().name(), data);
    }

    /** Сообщение из чата. Возвращает true, если это шахматы (тогда сообщение надо скрыть). */
    public static boolean receiveChat(String text) {
        int i = text.indexOf(TAG);
        if (i < 0) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        String body = text.substring(i + TAG.length()).trim().split("\\s")[0];
        String[] p = body.split("\\|");
        if (p.length < 4 || mc.player == null || mc.getNetworkHandler() == null) return true;
        if (p[0].equalsIgnoreCase(mc.player.getName().getString())) return true; // эхо своего сообщения
        PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(p[0]);
        if (e == null) return true;
        handle(e.getProfile().id(), p[0], p[1] + "|" + p[2] + "|" + p[3]);
        return true;
    }

    private static void handle(UUID from, String name, String data) {
        String[] p = data.split("\\|");
        if (p.length < 3) return;
        String session = p[0], type = p[1], arg = p[2];
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean ours = session.equals(sid) && from.equals(oppId);
        switch (type) {
            case "INV" -> {
                if (state == State.PLAY && !vsBot || state == State.INVITING) {
                    sendTo(from, name, session, "DEC", "busy");
                    return;
                }
                invite = new Invite(from, name, session, arg.equals("b") ? -1 : 1, clock);
                if (!Modules.CHESS.enabled) {
                    if (mc.player != null) mc.player.sendMessage(Text.literal("§6" + name
                            + " §fзовёт сыграть в шахматы. Включите §bChess§f в меню Over Visuals (Misc), чтобы ответить."), false);
                    return;
                }
                Sounds.play("chime", volume() * 0.7f);
                // во время партии с ботом приглашение ждёт, пока вы не вернётесь в меню
                if (state == State.PLAY) say(name + " зовёт сыграть - откройте меню");
                else setState(State.MENU);
            }
            case "ACC" -> {
                if (state == State.INVITING && ours) startGame(false, myColor);
            }
            case "DEC" -> {
                if (state == State.INVITING && ours) {
                    setState(State.MENU);
                    say(arg.equals("busy") ? name + " сейчас занят" : name + " отказался");
                }
            }
            case "MV" -> {
                if (state != State.PLAY || vsBot || !ours || game.side == myColor) return;
                int m = game.parse(arg);
                if (m >= 0) doMove(m, false);
            }
            case "RES" -> {
                if (state == State.PLAY && ours) finish("Соперник сдался - победа!", true);
            }
            case "BYE" -> {
                if (invite != null && invite.sid().equals(session)) invite = null;
                if (ours && state == State.PLAY && !vsBot) finish("Соперник вышел", false);
                if (ours && state == State.INVITING) setState(State.MENU);
            }
            default -> {
            }
        }
    }

    // ================= отрисовка =================
    private static final int LIGHT = 0xFFEBD9B4, DARK = 0xFF9A6A44, FRAME_C = 0xFF4A2B16, TABLE = 0xFF5E3518,
            IVORY = 0xFFEFE7D4, EBONY = 0xFF2B2522;

    private static void draw(MinecraftClient mc) {
        Mesh.cached(TABLE_CACHE, java.util.List.of(origin, fwd), Chess::drawTable);
        drawBoard(mc);
    }

    private static final Mesh.Cache TABLE_CACHE = new Mesh.Cache(), PIECES_CACHE = new Mesh.Cache();

    private static void drawTable() {
        Quaternionf rot = Shapes.look(fwd);
        // стол: столешница и ножки
        double tw = HALF + FRAME + 0.06;
        Shapes.rbox(origin, rot, -tw, H - 0.09, -tw, tw, H - 0.02, tw, 0.02, TABLE);
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                Shapes.box(origin, rot, sx * (tw - 0.12) - 0.05, 0, sz * (tw - 0.12) - 0.05, sx * (tw - 0.12) + 0.05, H - 0.09,
                        sz * (tw - 0.12) + 0.05, 0xFF4A2A14);
            }
        }
        // рамка доски и клетки
        Shapes.rbox(origin, rot, -HALF - FRAME, H - 0.02, -HALF - FRAME, HALF + FRAME, H + 0.01, HALF + FRAME, 0.015, FRAME_C);
    }

    private static void drawBoard(MinecraftClient mc) {
        Mesh.gloss = 0.35f;
        boolean check = state == State.PLAY && game.inCheck(game.side);
        for (int sq = 0; sq < 64; sq++) {
            Vec3d c = square(sq, H + 0.017);
            boolean light = ((sq & 7) + (sq >> 3)) % 2 == 1;
            int col = light ? LIGHT : DARK;
            if (sq == lastFrom || sq == lastTo) col = Shapes.blend(col, 0xFFE8D24A, 0.45);
            if (check && game.board[sq] == 6 * game.side) col = Shapes.blend(col, 0xFFE0302A, 0.6);
            Vec3d a = c.add(right.multiply(-S / 2)).add(fwd.multiply(-S / 2)), b = c.add(right.multiply(S / 2)).add(fwd.multiply(-S / 2));
            Vec3d d = c.add(right.multiply(-S / 2)).add(fwd.multiply(S / 2)), e = c.add(right.multiply(S / 2)).add(fwd.multiply(S / 2));
            Mesh.shaded(a, b, e, d, col, c.add(0, -1, 0));
        }
        Mesh.gloss = 0f;
        // буквы и цифры по краю
        for (int i = 0; i < 8; i++) {
            int sqFile = myColor > 0 ? i : 7 - i, sqRank = myColor > 0 ? i : 7 - i;
            Vec3d fileAt = square(sqFile, H + 0.013).add(fwd.multiply(-(S / 2 + FRAME / 2)));
            WorldText.add(String.valueOf((char) ('a' + sqFile)), fileAt, right, fwd, 0.06, 0xFFE9D9B8);
            Vec3d rankAt = square(sqRank * 8, H + 0.013).add(right.multiply(-(S / 2 + FRAME / 2)));
            WorldText.add(String.valueOf((char) ('1' + sqRank)), rankAt, right, fwd, 0.06, 0xFFE9D9B8);
        }
        // подсветка: клетка под взглядом, выбранная фигура, возможные ходы
        if (hoverSq >= 0) cell(hoverSq, 0xFFFFFFFF, 0.18f);
        if (selected >= 0) {
            cell(selected, Modules.CHESS.color(), 0.45f);
            if (Modules.CHESS.on("hints")) {
                for (int m : legal) {
                    if (ChessRules.from(m) != selected || ChessRules.promo(m) > 0 && ChessRules.promo(m) != 5) continue;
                    int t = ChessRules.to(m);
                    Vec3d c = square(t, H + 0.021);
                    if (game.board[t] != 0) Mesh.glowRing(c, S * 0.42, 0.02, Modules.CHESS.color(), 0.9f);
                    else disc(c, S * 0.13, Mesh.alpha(0xFF1A1A1A, 0.45f));
                }
            }
        }
        // фигуры
        final int skipA = anim != null ? anim.to() : -1, skipB = anim != null ? anim.rookTo() : -1, sel = selected;
        Mesh.cached(PIECES_CACHE, java.util.List.of(origin, fwd, myColor, java.util.Arrays.toString(game.board), skipA, skipB, sel), () -> {
            for (int sq = 0; sq < 64; sq++) {
                int p = game.board[sq];
                if (p == 0 || sq == skipA || sq == skipB || sq == sel) continue;
                piece(p, square(sq, H + 0.017));
            }
        });
        if (selected >= 0 && game.board[selected] != 0)
            piece(game.board[selected], square(selected, H + 0.017 + 0.04 + Math.sin(clock * 5) * 0.01));
        if (anim != null) drawAnim();
        // голограммы
        for (Btn b : buttons(mc)) hologram(b, b.id().equals(hoverBtn));
        if (clock < noticeUntil) {
            float a = Math.min(1f, (noticeUntil - clock) / 0.5f);
            WorldText.add(notice, world(0, H + 1.25, HALF + FRAME + 0.25), right, UP, 0.08,
                    Mesh.alpha(0xFFFFD27A, a));
        }
    }

    private static void cell(int sq, int color, float a) {
        Vec3d c = square(sq, H + 0.02);
        Vec3d r = right.multiply(S / 2), f = fwd.multiply(S / 2);
        Mesh.solid(c.subtract(r).subtract(f), c.add(r).subtract(f), c.add(r).add(f), c.subtract(r).add(f), Mesh.alpha(color, a));
    }

    private static void disc(Vec3d c, double r, int color) {
        int n = 14;
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n, b = Math.PI * 2 * (i + 1) / n;
            Mesh.solid(c, c.add(right.multiply(Math.cos(a) * r)).add(fwd.multiply(Math.sin(a) * r)),
                    c.add(right.multiply(Math.cos(b) * r)).add(fwd.multiply(Math.sin(b) * r)), c, color);
        }
    }

    private static void drawAnim() {
        float k = Math.min(1f, (clock - anim.start()) / ANIM);
        float e = k < 0.5f ? 2 * k * k : 1 - (float) Math.pow(-2 * k + 2, 2) / 2;
        Vec3d a = square(anim.from(), H + 0.017), b = square(anim.to(), H + 0.017);
        double hop = Math.abs(anim.piece()) == 2 ? 0.16 : 0.05;
        // взятая фигура уходит в доску
        if (anim.captured() != 0 && k < 0.85f) piece(anim.captured(), square(anim.capSq(), H + 0.017 - Math.max(0, k - 0.4f) * 0.45));
        piece(anim.piece(), a.add(b.subtract(a).multiply(e)).add(0, Math.sin(k * Math.PI) * hop, 0));
        if (anim.rookFrom() >= 0) {
            int rook = 4 * Integer.signum(anim.piece());
            Vec3d ra = square(anim.rookFrom(), H + 0.017), rb = square(anim.rookTo(), H + 0.017);
            piece(rook, ra.add(rb.subtract(ra).multiply(e)).add(0, Math.sin(k * Math.PI) * 0.08, 0));
        }
    }

    /** Фигура: тело вращения из колец, у коня - голова из брусков, у короля - крест. */
    private static void piece(int p, Vec3d at) {
        int col = p > 0 ? IVORY : EBONY;
        double k = S;
        Quaternionf up = new Quaternionf().rotationX((float) (-Math.PI / 2));
        // конь смотрит в сторону противника
        Vec3d face = fwd.multiply(Integer.signum(p) == myColor ? 1 : -1);
        Quaternionf look = Shapes.look(face);
        Mesh.gloss = p > 0 ? 0.45f : 0.7f;
        double[] bz = {0, 0.07, 0.11, 0.16}, br = {0.33, 0.33, 0.27, 0.24};
        lathe(at, up, bz, br, k, col);
        switch (Math.abs(p)) {
            case 1 -> {
                lathe(at, up, new double[]{0.16, 0.48, 0.5, 0.53, 0.56}, new double[]{0.21, 0.09, 0.15, 0.15, 0.09}, k, col);
                Shapes.ball(at.add(0, 0.67 * k, 0), 0.15 * k, 12, col);
            }
            case 2 -> {
                lathe(at, up, new double[]{0.16, 0.36}, new double[]{0.25, 0.2}, k, col);
                Shapes.box(at, look, -0.1 * k, 0.34 * k, -0.17 * k, 0.1 * k, 0.78 * k, 0.07 * k, col);
                Shapes.box(at, look, -0.09 * k, 0.62 * k, -0.05 * k, 0.09 * k, 0.84 * k, 0.32 * k, col);
                Shapes.box(at, look, -0.075 * k, 0.6 * k, 0.12 * k, 0.075 * k, 0.68 * k, 0.33 * k, col);
                Shapes.box(at, look, -0.03 * k, 0.4 * k, -0.22 * k, 0.03 * k, 0.86 * k, -0.12 * k, p > 0 ? 0xFFCFC3AA : 0xFF1A1614);
                for (int s = -1; s <= 1; s += 2) {
                    Shapes.box(at, look, (s * 0.07 - 0.025) * k, 0.84 * k, -0.02 * k, (s * 0.07 + 0.025) * k, 0.94 * k, 0.04 * k, col);
                    Shapes.box(at, look, s * 0.092 * k - 0.006, 0.74 * k, 0.17 * k, s * 0.092 * k + 0.006, 0.78 * k, 0.21 * k, 0xFF111111);
                }
            }
            case 3 -> {
                lathe(at, up, new double[]{0.16, 0.6, 0.63, 0.66, 0.69, 0.8, 0.95, 1.02, 1.05},
                        new double[]{0.22, 0.1, 0.17, 0.17, 0.1, 0.15, 0.12, 0.05, 0}, k, col);
                Shapes.ball(at.add(0, 1.08 * k, 0), 0.045 * k, 8, col);
            }
            case 4 -> lathe(at, up, new double[]{0.16, 0.66, 0.7, 0.76, 0.9, 0.9, 0.8},
                    new double[]{0.24, 0.19, 0.25, 0.25, 0.25, 0.17, 0.17}, k, col);
            case 5 -> {
                lathe(at, up, new double[]{0.16, 0.76, 0.8, 0.84, 1.0, 1.07, 1.09},
                        new double[]{0.25, 0.11, 0.2, 0.13, 0.21, 0.17, 0}, k, col);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI * 2 * i / 8;
                    Shapes.ball(at.add(Math.cos(a) * 0.2 * k, 1.03 * k, Math.sin(a) * 0.2 * k), 0.035 * k, 6, col);
                }
                Shapes.ball(at.add(0, 1.15 * k, 0), 0.065 * k, 10, col);
            }
            default -> {
                lathe(at, up, new double[]{0.16, 0.84, 0.88, 0.92, 1.1, 1.14},
                        new double[]{0.26, 0.12, 0.21, 0.14, 0.2, 0}, k, col);
                Shapes.box(at, look, -0.03 * k, 1.12 * k, -0.03 * k, 0.03 * k, 1.38 * k, 0.03 * k, col);
                Shapes.box(at, look, -0.11 * k, 1.22 * k, -0.03 * k, 0.11 * k, 1.28 * k, 0.03 * k, col);
            }
        }
        Mesh.gloss = 0f;
    }

    private static void lathe(Vec3d at, Quaternionf up, double[] z, double[] r, double k, int col) {
        double[] zz = new double[z.length], rr = new double[r.length];
        for (int i = 0; i < z.length; i++) {
            zz[i] = z[i] * k;
            rr[i] = r[i] * k;
        }
        Shapes.lathe(at, up, zz, rr, 16, col);
    }

    /** Голограмма: светящаяся рамка, полупрозрачное поле с бегущими строками и текст. */
    private static void hologram(Btn b, boolean hover) {
        Vec3d c = btnCenter(b);
        double w = b.w() * (hover ? 1.05 : 1), h = b.h() * (hover ? 1.05 : 1);
        Vec3d r = right.multiply(w / 2), u = UP.multiply(h / 2);
        // текст и поле смотрят на игрока
        Vec3d toward = fwd.multiply(-1);
        int col = b.color();
        float base = b.click() ? (hover ? 0.42f : 0.26f) : 0.14f;
        Vec3d p1 = c.subtract(r).subtract(u), p2 = c.add(r).subtract(u), p3 = c.add(r).add(u), p4 = c.subtract(r).add(u);
        Mesh.solid(p1, p2, p3, p4, Mesh.alpha(Shapes.blend(0xFF0A1420, col, 0.25), base), Mesh.alpha(Shapes.blend(0xFF0A1420, col, 0.25), base),
                Mesh.alpha(Shapes.blend(0xFF0A1420, col, 0.45), base * 0.7f), Mesh.alpha(Shapes.blend(0xFF0A1420, col, 0.45), base * 0.7f));
        if (b.click()) {
            float edge = hover ? 1f : 0.65f;
            Mesh.line(p1, p2, 0.012, Mesh.alpha(col, edge), true);
            Mesh.line(p2, p3, 0.012, Mesh.alpha(col, edge), true);
            Mesh.line(p3, p4, 0.012, Mesh.alpha(col, edge), true);
            Mesh.line(p4, p1, 0.012, Mesh.alpha(col, edge), true);
            // бегущая строка развёртки
            double scan = ((clock * 0.6 + b.x()) % 1.0) * h - h / 2;
            Mesh.line(c.subtract(r).add(0, scan, 0).add(toward.multiply(0.002)), c.add(r).add(0, scan, 0).add(toward.multiply(0.002)),
                    0.006, Mesh.alpha(col, 0.35f), true);
            // луч проектора от доски
            Mesh.softLine(c.subtract(u).add(0, -0.25, 0), c.subtract(u), 0.02, w * 0.6, Mesh.alpha(col, 0f), Mesh.alpha(col, hover ? 0.25f : 0.12f));
        }
        WorldText.add(b.text(), c.add(toward.multiply(0.006)), right, UP, h * 0.42,
                Mesh.alpha(Fx.white(col, hover ? 0.75f : 0.5f), 1f));
    }
}
