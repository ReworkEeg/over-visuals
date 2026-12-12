package dev.overvisuals.ui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Простой браузер внутри игры (/browser [адрес]). Показывает текст, заголовки, ссылки, списки и картинки страниц.
 * JavaScript не выполняется, поэтому сложные сайты могут выглядеть пусто; поиск идёт через DuckDuckGo.
 */
public class BrowserScreen extends Screen {
    private static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(10)).build();
    private static final String AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36";
    private static final String HOME = "about:home";
    private static final Deque<String> BACK = new ArrayDeque<>(), FORWARD = new ArrayDeque<>();
    private static String current = HOME;
    private static final Map<String, Identifier> IMAGES = new HashMap<>();
    private static final Map<String, int[]> IMAGE_SIZE = new HashMap<>();
    private static int imageCounter;

    private TextFieldWidget address;
    private String status = "";
    private String title = "";
    private List<Node> nodes = new ArrayList<>();
    private final List<Seg> segs = new ArrayList<>();
    private final List<Img> imgs = new ArrayList<>();
    private int laidWidth = -1;
    private double scroll;
    private int contentHeight;
    private CompletableFuture<?> loading;
    private int loadId;
    private final String start;

    public BrowserScreen(String url) {
        super(Text.literal("Браузер"));
        this.start = url == null || url.isBlank() ? current : url;
    }

    // ---------------- модель страницы ----------------
    /** Кусок текста со стилем или картинка/перенос/линия. */
    private record Node(String text, int style, String link, int heading, String img, int imgW, int imgH, int kind) {}

    private static final int TEXT = 0, BREAK = 1, PARA = 2, IMAGE = 3, RULE = 4, BULLET = 5;
    private static final int BOLD = 1, ITALIC = 2, PRE = 4, QUOTE = 8;

    private record Seg(int x, int y, String text, int color, boolean bold, boolean italic, String link, float scale, int width) {}

    private record Img(int x, int y, int w, int h, String src, String link) {}

    // ---------------- экран ----------------
    @Override
    protected void init() {
        int top = 6;
        addDrawableChild(ButtonWidget.builder(Text.literal("<"), b -> back()).dimensions(6, top, 20, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal(">"), b -> forward()).dimensions(28, top, 20, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("R"), b -> open(current, false)).dimensions(50, top, 20, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("H"), b -> open(HOME, true)).dimensions(72, top, 20, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("X"), b -> close()).dimensions(width - 26, top, 20, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Открыть в браузере"), b -> external(current))
                .dimensions(width - 26 - 118, top, 114, 20).build());
        address = new TextFieldWidget(textRenderer, 98, top, width - 98 - 32 - 118, 20, Text.literal("Адрес"));
        address.setMaxLength(2048);
        address.setText(current.equals(HOME) ? "" : current);
        address.setPlaceholder(Text.literal("Адрес сайта или поисковый запрос"));
        addDrawableChild(address);
        if (nodes.isEmpty()) open(start, !start.equals(current));
        laidWidth = -1;
    }

    @Override
    public boolean shouldPause() { return false; }

    private int contentLeft() { return Math.max(12, (width - 640) / 2); }

    private int contentWidth() { return Math.min(640, width - 24); }

    private int contentTop() { return 34; }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, width, height, 0xFF111114);
        ctx.fill(0, 0, width, 32, 0xFF1B1B20);
        super.render(ctx, mouseX, mouseY, delta);
        if (laidWidth != contentWidth()) layout();
        int top = contentTop();
        int maxScroll = Math.max(0, contentHeight - (height - top - 16));
        scroll = Math.max(0, Math.min(maxScroll, scroll));
        ctx.enableScissor(0, top, width, height - 14);
        int left = contentLeft(), oy = top + 8 - (int) scroll;
        String hover = null;
        for (Img im : imgs) {
            int y = oy + im.y();
            if (y + im.h() < top || y > height) continue;
            Identifier id = image(im.src());
            if (id != null) {
                int[] sz = IMAGE_SIZE.get(im.src());
                dev.overvisuals.Compat.texture(ctx, id, left + im.x(), y, 0, 0, im.w(), im.h(), sz[0], sz[1], sz[0], sz[1]);
            } else ctx.fill(left + im.x(), y, left + im.x() + im.w(), y + im.h(), 0xFF26262C);
            if (im.link() != null && mouseX >= left + im.x() && mouseX < left + im.x() + im.w() && mouseY >= y && mouseY < y + im.h())
                hover = im.link();
        }
        for (Seg s : segs) {
            int y = oy + s.y();
            if (y + 12 * s.scale() < top || y > height) continue;
            boolean over = s.link() != null && mouseX >= left + s.x() && mouseX < left + s.x() + s.width()
                    && mouseY >= y && mouseY < y + 9 * s.scale() + 1;
            if (over) hover = s.link();
            Text t = Text.literal(s.text()).styled(st -> st.withBold(s.bold()).withItalic(s.italic()).withUnderline(over));
            if (s.scale() != 1f) {
                ctx.getMatrices().pushMatrix();
                ctx.getMatrices().translate(left + s.x(), y);
                ctx.getMatrices().scale(s.scale(), s.scale());
                ctx.drawText(textRenderer, t, 0, 0, s.color(), false);
                ctx.getMatrices().popMatrix();
            } else ctx.drawText(textRenderer, t, left + s.x(), y, s.color(), false);
        }
        ctx.disableScissor();
        // полоса прокрутки
        if (maxScroll > 0) {
            int track = height - top - 16, bar = Math.max(20, track * track / (contentHeight + 1));
            int by = top + (int) ((track - bar) * (scroll / maxScroll));
            ctx.fill(width - 5, by, width - 2, by + bar, 0x88FFFFFF);
        }
        // строка состояния
        ctx.fill(0, height - 14, width, height, 0xFF1B1B20);
        String line = hover != null ? hover : loading != null && !loading.isDone() ? "Загрузка…" : status;
        ctx.drawText(textRenderer, textRenderer.trimToWidth(line, width - 12), 6, height - 11, 0xFF9A9AA2, false);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        scroll -= v * 30;
        return true;
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click$, boolean doubled$) {
        double mx = click$.x(), my = click$.y();
        int button = click$.button();
        if (super.mouseClicked(click$, doubled$)) return true;
        if (my < contentTop()) return false;
        int left = contentLeft(), oy = contentTop() + 8 - (int) scroll;
        for (Seg s : segs) {
            int y = oy + s.y();
            if (s.link() != null && mx >= left + s.x() && mx < left + s.x() + s.width() && my >= y && my < y + 9 * s.scale() + 1) {
                follow(s.link());
                return true;
            }
        }
        for (Img im : imgs) {
            int y = oy + im.y();
            if (im.link() != null && mx >= left + im.x() && mx < left + im.x() + im.w() && my >= y && my < y + im.h()) {
                follow(im.link());
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyInput input$) {
        int key = input$.key(), scan = input$.scancode(), mods = input$.modifiers();
        if (address.isFocused() && (key == 257 || key == 335)) { // Enter
            open(typed(address.getText()), true);
            address.setFocused(false);
            return true;
        }
        if (!address.isFocused()) {
            if (key == 264) scroll += 30; // вниз
            if (key == 265) scroll -= 30;
            if (key == 267) scroll += height - 60; // Page Down
            if (key == 266) scroll -= height - 60;
            if (key == 259 && !BACK.isEmpty()) back();
        }
        return super.keyPressed(input$);
    }

    /** Текст из адресной строки: адрес или поисковый запрос. */
    private static String typed(String s) {
        s = s.trim();
        if (s.isEmpty()) return HOME;
        if (s.matches("(?i)^(https?://|about:).*")) return s;
        if (!s.contains(" ") && s.matches("^[\\w.-]+\\.[a-zA-Z]{2,}(/.*)?$")) return "https://" + s;
        return "https://html.duckduckgo.com/html/?q=" + URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private void follow(String link) {
        // ссылки поиска DuckDuckGo ведут через переадресацию: сразу берём настоящий адрес
        Matcher m = Pattern.compile("[?&]uddg=([^&]+)").matcher(link);
        if (link.contains("duckduckgo.com/l/") && m.find()) link = URLDecoder.decode(m.group(1), StandardCharsets.UTF_8);
        if (link.startsWith("javascript:") || link.startsWith("mailto:")) return;
        open(link, true);
    }

    private void back() {
        if (BACK.isEmpty()) return;
        FORWARD.push(current);
        open(BACK.pop(), false);
    }

    private void forward() {
        if (FORWARD.isEmpty()) return;
        BACK.push(current);
        open(FORWARD.pop(), false);
    }

    private void open(String url, boolean remember) {
        if (remember && !url.equals(current)) {
            BACK.push(current);
            FORWARD.clear();
        }
        current = url;
        if (address != null) address.setText(url.equals(HOME) ? "" : url);
        scroll = 0;
        if (url.equals(HOME)) {
            title = "Главная";
            loadId++;
            nodes = parse(HOME_PAGE, URI.create("https://duckduckgo.com/"));
            status = "Введите адрес или запрос в строке сверху";
            laidWidth = -1;
            return;
        }
        if (heavy(url)) {
            external(url);
            title = "Открыто в браузере";
            loadId++;
            nodes = parse(EXTERNAL_PAGE.replace("%URL%", url.replace("<", "&lt;")), URI.create("https://duckduckgo.com/"));
            status = "Сайт открыт в вашем обычном браузере";
            laidWidth = -1;
            return;
        }
        status = "Загрузка " + url;
        final String target = url;
        final int id = ++loadId;
        loading = CompletableFuture.supplyAsync(() -> {
            try {
                HttpRequest req = HttpRequest.newBuilder(URI.create(target)).timeout(Duration.ofSeconds(20))
                        .header("User-Agent", AGENT).header("Accept-Language", "ru,en;q=0.8").GET().build();
                HttpResponse<byte[]> res = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
                String type = res.headers().firstValue("content-type").orElse("text/html");
                URI base = res.uri();
                if (type.startsWith("image/")) {
                    return parse("<img src=\"" + base + "\">", base);
                }
                Charset cs = charset(type, res.body());
                String html = new String(res.body(), cs);
                if (!type.contains("html") && !html.trim().startsWith("<")) html = "<pre>" + escape(html) + "</pre>";
                List<Node> out = parse(html, base);
                MinecraftClient.getInstance().execute(() -> {
                    if (id != loadId) return;
                    current = base.toString();
                    if (address != null && !address.isFocused()) address.setText(current);
                });
                return out;
            } catch (Exception e) {
                return parse("<h2>Страница не открылась</h2><p>" + escape(String.valueOf(e.getMessage() == null ? e : e.getMessage()))
                        + "</p><p>Проверьте адрес и подключение к интернету.</p>", URI.create("https://duckduckgo.com/"));
            }
        }).thenAccept(list -> MinecraftClient.getInstance().execute(() -> {
            if (id != loadId) return;
            nodes = list;
            laidWidth = -1;
            status = title.isEmpty() ? target : title;
        }));
    }

    private static Charset charset(String type, byte[] body) {
        Matcher m = Pattern.compile("charset=([\\w-]+)", Pattern.CASE_INSENSITIVE).matcher(type);
        String name = m.find() ? m.group(1) : null;
        if (name == null) {
            String head = new String(body, 0, Math.min(body.length, 2048), StandardCharsets.ISO_8859_1);
            Matcher mm = Pattern.compile("charset=[\"']?([\\w-]+)", Pattern.CASE_INSENSITIVE).matcher(head);
            if (mm.find()) name = mm.group(1);
        }
        try {
            return name == null ? StandardCharsets.UTF_8 : Charset.forName(name);
        } catch (Exception e) {
            return StandardCharsets.UTF_8;
        }
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    // ---------------- разбор HTML ----------------
    private static final Pattern ATTR = Pattern.compile("([\\w:-]+)\\s*=\\s*(\"([^\"]*)\"|'([^']*)'|([^\\s>]+))");
    private static final java.util.Set<String> SKIP = java.util.Set.of("script", "style", "noscript", "svg", "template", "iframe",
            "select", "head", "canvas", "math", "object");
    private static final java.util.Set<String> BLOCK = java.util.Set.of("p", "div", "section", "article", "header", "footer", "nav",
            "main", "aside", "ul", "ol", "table", "tr", "form", "figure", "figcaption", "dl", "dt", "dd", "center", "address", "details", "summary");

    private List<Node> parse(String html, URI base) {
        List<Node> out = new ArrayList<>();
        int style = 0, heading = 0, skip = 0;
        Deque<String> links = new ArrayDeque<>();
        String pageTitle = "";
        int i = 0, n = html.length();
        StringBuilder text = new StringBuilder();
        boolean inTitle = false;
        while (i < n) {
            char c = html.charAt(i);
            if (c != '<') {
                int j = html.indexOf('<', i);
                if (j < 0) j = n;
                String raw = html.substring(i, j);
                i = j;
                if (inTitle) {
                    pageTitle += decode(raw);
                    continue;
                }
                if (skip > 0) continue;
                String t = decode(raw);
                if ((style & PRE) == 0) t = t.replaceAll("[\\s\\u00a0]+", " ");
                if (!t.isEmpty()) out.add(new Node(t, style, links.peek(), heading, null, 0, 0, TEXT));
                continue;
            }
            if (html.startsWith("<!--", i)) {
                int j = html.indexOf("-->", i);
                i = j < 0 ? n : j + 3;
                continue;
            }
            int j = html.indexOf('>', i);
            if (j < 0) break;
            String tag = html.substring(i + 1, j).trim();
            i = j + 1;
            if (tag.isEmpty() || tag.startsWith("!") || tag.startsWith("?")) continue;
            boolean close = tag.startsWith("/");
            if (close) tag = tag.substring(1);
            String name = tag.split("[\\s/]", 2)[0].toLowerCase(Locale.ROOT);
            if (name.equals("title")) {
                inTitle = !close;
                continue;
            }
            if (name.equals("script") || name.equals("style")) {
                if (!close) { // содержимое скрипта пропускаем целиком
                    int e = html.toLowerCase(Locale.ROOT).indexOf("</" + name, i);
                    i = e < 0 ? n : e;
                }
                continue;
            }
            if (SKIP.contains(name)) {
                if (tag.endsWith("/")) continue;
                skip = Math.max(0, skip + (close ? -1 : 1));
                continue;
            }
            if (skip > 0) continue;
            Map<String, String> attrs = close ? Map.of() : attrs(tag);
            switch (name) {
                case "br" -> out.add(new Node(null, 0, null, 0, null, 0, 0, BREAK));
                case "hr" -> out.add(new Node(null, 0, null, 0, null, 0, 0, RULE));
                case "b", "strong" -> style = close ? style & ~BOLD : style | BOLD;
                case "i", "em" -> style = close ? style & ~ITALIC : style | ITALIC;
                case "pre", "code" -> {
                    if (name.equals("pre")) out.add(new Node(null, 0, null, 0, null, 0, 0, PARA));
                    style = close ? style & ~PRE : style | PRE;
                }
                case "blockquote" -> {
                    out.add(new Node(null, 0, null, 0, null, 0, 0, PARA));
                    style = close ? style & ~QUOTE : style | QUOTE;
                }
                case "h1", "h2", "h3", "h4", "h5", "h6" -> {
                    out.add(new Node(null, 0, null, 0, null, 0, 0, PARA));
                    heading = close ? 0 : name.charAt(1) - '0';
                }
                case "li" -> {
                    if (!close) out.add(new Node(null, 0, null, 0, null, 0, 0, BULLET));
                }
                case "a" -> {
                    if (close) {
                        if (!links.isEmpty()) links.pop();
                    } else {
                        String href = attrs.get("href");
                        links.push(href == null ? (links.isEmpty() ? "" : links.peek()) : resolve(base, href));
                    }
                }
                case "img" -> {
                    String src = attrs.getOrDefault("src", attrs.get("data-src"));
                    if (src != null && !src.startsWith("data:")) {
                        int w = num(attrs.get("width")), h = num(attrs.get("height"));
                        String alt = attrs.getOrDefault("alt", "");
                        out.add(new Node(alt, style, links.peek(), 0, resolve(base, src), w, h, IMAGE));
                    }
                }
                case "td", "th" -> {
                    if (!close) out.add(new Node("  ", style, null, 0, null, 0, 0, TEXT));
                }
                case "input" -> {
                    String v = attrs.getOrDefault("value", attrs.get("placeholder"));
                    String type = attrs.getOrDefault("type", "text");
                    if (v != null && !type.equals("hidden")) out.add(new Node("[" + decode(v) + "]", style, null, 0, null, 0, 0, TEXT));
                }
                default -> {
                    if (BLOCK.contains(name)) out.add(new Node(null, 0, null, 0, null, 0, 0, PARA));
                }
            }
        }
        String t = pageTitle.trim().replaceAll("\\s+", " ");
        MinecraftClient.getInstance().execute(() -> title = t);
        if (out.stream().noneMatch(x -> x.kind() == TEXT && !x.text().isBlank()))
            out.add(new Node("На странице нет текста, который можно показать (вероятно, она работает только на JavaScript).", 0, null, 0, null, 0, 0, TEXT));
        return out;
    }

    private static int num(String s) {
        if (s == null) return 0;
        try {
            return Integer.parseInt(s.replaceAll("[^0-9]", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static Map<String, String> attrs(String tag) {
        Map<String, String> m = new HashMap<>();
        Matcher a = ATTR.matcher(tag);
        while (a.find()) {
            String v = a.group(3) != null ? a.group(3) : a.group(4) != null ? a.group(4) : a.group(5);
            m.put(a.group(1).toLowerCase(Locale.ROOT), decode(v));
        }
        return m;
    }

    private static String resolve(URI base, String href) {
        try {
            href = href.trim().replace(" ", "%20");
            if (href.startsWith("//")) return base.getScheme() + ":" + href;
            return base.resolve(href).toString();
        } catch (Exception e) {
            return href;
        }
    }

    private static final Map<String, String> ENT = Map.of("amp", "&", "lt", "<", "gt", ">", "quot", "\"", "apos", "'", "nbsp", " ",
            "mdash", "—", "ndash", "–", "laquo", "«", "raquo", "»");

    private static String decode(String s) {
        if (s.indexOf('&') < 0) return s;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            int semi = c == '&' ? s.indexOf(';', i) : -1;
            if (semi > i && semi - i < 10) {
                String e = s.substring(i + 1, semi);
                String r = null;
                try {
                    if (e.startsWith("#x") || e.startsWith("#X")) r = new String(Character.toChars(Integer.parseInt(e.substring(2), 16)));
                    else if (e.startsWith("#")) r = new String(Character.toChars(Integer.parseInt(e.substring(1))));
                    else r = ENT.get(e);
                } catch (Exception ignored) {
                }
                if (r != null) {
                    b.append(r);
                    i = semi;
                    continue;
                }
            }
            b.append(c);
        }
        return b.toString();
    }

    // ---------------- раскладка ----------------
    private void layout() {
        laidWidth = contentWidth();
        segs.clear();
        imgs.clear();
        TextRenderer tr = textRenderer;
        int maxW = laidWidth;
        int x = 0, y = 0, lineH = 11, indent = 0;
        boolean lineEmpty = true;
        for (Node nd : nodes) {
            switch (nd.kind()) {
                case BREAK -> {
                    y += lineH;
                    x = indent;
                    lineH = 11;
                    lineEmpty = true;
                }
                case PARA, BULLET -> {
                    if (!lineEmpty) {
                        y += lineH;
                        lineEmpty = true;
                    }
                    if (nd.kind() == PARA && y > 0) y += 4;
                    lineH = 11;
                    indent = 0;
                    x = 0;
                    if (nd.kind() == BULLET) {
                        segs.add(new Seg(4, y, "•", 0xFF9A9AA2, false, false, null, 1f, 6));
                        indent = 14;
                        x = indent;
                    }
                }
                case RULE -> {
                    if (!lineEmpty) y += lineH;
                    segs.add(new Seg(0, y + 4, "─".repeat(Math.max(1, maxW / tr.getWidth("─"))), 0xFF3A3A40, false, false, null, 1f, maxW));
                    y += 12;
                    x = indent;
                    lineEmpty = true;
                }
                case IMAGE -> {
                    int[] sz = IMAGE_SIZE.get(nd.img());
                    int w = nd.imgW() > 0 ? nd.imgW() : sz != null ? sz[0] : 120;
                    int h = nd.imgH() > 0 ? nd.imgH() : sz != null ? sz[1] : 80;
                    if (nd.imgW() > 0 && nd.imgH() <= 0 && sz != null) h = w * sz[1] / Math.max(1, sz[0]);
                    float k = Math.min(1f, Math.min((maxW - indent) / (float) Math.max(1, w), 320f / Math.max(1, h)));
                    w = Math.max(8, (int) (w * k));
                    h = Math.max(8, (int) (h * k));
                    if (w <= 4 || h <= 4) break;
                    image(nd.img()); // начать загрузку
                    if (x + w > maxW && !lineEmpty) {
                        y += lineH;
                        x = indent;
                        lineH = 11;
                    }
                    imgs.add(new Img(x, y, w, h, nd.img(), nd.link()));
                    x += w + 4;
                    lineH = Math.max(lineH, h + 2);
                    lineEmpty = false;
                }
                default -> {
                    float sc = switch (nd.heading()) {
                        case 1 -> 2f;
                        case 2 -> 1.6f;
                        case 3 -> 1.3f;
                        default -> 1f;
                    };
                    boolean bold = (nd.style() & BOLD) != 0 || nd.heading() > 0;
                    boolean italic = (nd.style() & ITALIC) != 0;
                    int color = nd.link() != null && !nd.link().isEmpty() ? 0xFF7FB2FF : (nd.style() & QUOTE) != 0 ? 0xFFB0B0B8
                            : nd.heading() > 0 ? 0xFFFFFFFF : 0xFFDCDCE0;
                    String link = nd.link() == null || nd.link().isEmpty() ? null : nd.link();
                    int h = (int) Math.ceil(11 * sc);
                    if ((nd.style() & PRE) != 0) {
                        String[] lines = nd.text().split("\n", -1);
                        for (int li = 0; li < lines.length; li++) {
                            if (li > 0) {
                                y += lineH;
                                x = indent;
                                lineH = 11;
                            }
                            String ln = lines[li].replace("\t", "    ");
                            if (!ln.isEmpty()) {
                                String cut = tr.trimToWidth(ln, maxW - x);
                                segs.add(new Seg(x, y, cut, 0xFFC8E1B0, false, false, link, 1f, tr.getWidth(cut)));
                                x += tr.getWidth(cut);
                                lineEmpty = false;
                            }
                        }
                        break;
                    }
                    String[] words = nd.text().split("(?<= )");
                    for (String w : words) {
                        if (w.isEmpty()) continue;
                        if (lineEmpty && w.isBlank()) continue;
                        Text styled = Text.literal(w).styled(st -> st.withBold(bold));
                        int ww = (int) Math.ceil(tr.getWidth(styled) * sc);
                        if (x + ww > maxW && !lineEmpty) {
                            y += lineH;
                            x = indent;
                            lineH = 11;
                            lineEmpty = true;
                            if (w.isBlank()) continue;
                        }
                        // слишком длинное слово режем
                        while (ww > maxW - x && w.length() > 1) {
                            String part = tr.trimToWidth(w, (int) ((maxW - x) / sc));
                            if (part.isEmpty()) break;
                            segs.add(new Seg(x, y, part, color, bold, italic, link, sc, (int) (tr.getWidth(part) * sc)));
                            y += Math.max(lineH, h);
                            x = indent;
                            w = w.substring(part.length());
                            ww = (int) Math.ceil(tr.getWidth(w) * sc);
                        }
                        segs.add(new Seg(x, y, w, color, bold, italic, link, sc, ww));
                        x += ww;
                        lineH = Math.max(lineH, h);
                        lineEmpty = false;
                    }
                }
            }
        }
        contentHeight = y + lineH + 20;
    }

    // ---------------- картинки ----------------
    private Identifier image(String src) {
        if (IMAGES.containsKey(src)) return IMAGES.get(src);
        if (IMAGES.size() > 300) return null;
        IMAGES.put(src, null);
        CompletableFuture.runAsync(() -> {
            try {
                HttpRequest req = HttpRequest.newBuilder(URI.create(src)).timeout(Duration.ofSeconds(20)).header("User-Agent", AGENT).GET().build();
                byte[] data = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray()).body();
                BufferedImage bi = ImageIO.read(new ByteArrayInputStream(data));
                if (bi == null) return;
                // большие картинки уменьшаем, чтобы не занимать память
                int w = bi.getWidth(), h = bi.getHeight();
                float k = Math.min(1f, 1024f / Math.max(w, h));
                int tw = Math.max(1, (int) (w * k)), th = Math.max(1, (int) (h * k));
                NativeImage img = new NativeImage(tw, th, false);
                for (int y = 0; y < th; y++)
                    for (int x = 0; x < tw; x++) img.setColorArgb(x, y, bi.getRGB(Math.min(w - 1, (int) (x / k)), Math.min(h - 1, (int) (y / k))));
                MinecraftClient.getInstance().execute(() -> {
                    Identifier id = Identifier.of("overvisuals", "browser/img" + (imageCounter++));
                    MinecraftClient.getInstance().getTextureManager().registerTexture(id, dev.overvisuals.Compat.texture(img));
                    IMAGES.put(src, id);
                    IMAGE_SIZE.put(src, new int[]{tw, th});
                    if (MinecraftClient.getInstance().currentScreen instanceof BrowserScreen b) b.laidWidth = -1;
                });
            } catch (Exception ignored) {
            }
        }, Util.getIoWorkerExecutor());
        return null;
    }

    /** Сайты, которым нужен настоящий браузер (видео, JavaScript). */
    private static boolean heavy(String url) {
        String u = url.toLowerCase();
        return u.contains("youtube.com") || u.contains("youtu.be") || u.contains("twitch.tv")
                || u.contains("vk.com/video") || u.contains("rutube.ru") || u.contains("tiktok.com")
                || u.contains("music.yandex") || u.contains("open.spotify.com") || u.contains("discord.com");
    }

    /** Открыть ссылку в системном браузере (Chrome, Edge, Firefox...). */
    private static void external(String url) {
        if (url == null || url.equals(HOME) || !url.startsWith("http")) return;
        try {
            Util.getOperatingSystem().open(URI.create(url));
        } catch (Exception ignored) {
        }
    }

    private static final String EXTERNAL_PAGE = """
            <title>Открыто в браузере</title>
            <h1>Сайт открыт в настоящем браузере</h1>
            <p>Этот сайт (видео, музыка, стримы) работает только в полноценном браузере, поэтому он открыт в вашем обычном браузере на компьютере.</p>
            <p><a href="%URL%">%URL%</a></p>
            <p><i>Сверните игру (Alt+Tab), чтобы увидеть его. Кнопка «Открыть в браузере» сверху открывает любую страницу так же.</i></p>
            """;

    private static final String HOME_PAGE = """
            <title>Главная</title>
            <h1>Браузер Over Visuals</h1>
            <p>Напишите адрес сайта или поисковый запрос в строке сверху и нажмите Enter. Колесо мыши - прокрутка, Backspace - назад.</p>
            <p><i>Скрипты (JavaScript) не выполняются: тяжёлые сайты могут показываться без части содержимого.</i></p>
            <h3>Быстрые ссылки</h3>
            <ul>
            <li><a href="https://html.duckduckgo.com/html/">Поиск DuckDuckGo</a></li>
            <li><a href="https://www.youtube.com/">YouTube (откроется в браузере)</a></li>
            <li><a href="https://ru.wikipedia.org/wiki/Minecraft">Википедия: Minecraft</a></li>
            <li><a href="https://minecraft.wiki/">Minecraft Wiki</a></li>
            <li><a href="https://modrinth.com/mods">Modrinth: моды</a></li>
            <li><a href="https://news.ycombinator.com/">Hacker News</a></li>
            </ul>
            """;
}
