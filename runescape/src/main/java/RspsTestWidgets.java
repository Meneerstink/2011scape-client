import com.jagex.game.runetek6.config.objtype.ObjTypeList;
import com.jagex.graphics.FontMetrics;
import com.jagex.graphics.Sprite;
import com.jagex.game.runetek6.config.vartype.TimedVarDomain;

import java.util.Arrays;
import java.util.StringJoiner;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;

/** One frame of the interface tree, collected on the game thread on request. */
public final class RspsTestWidgets {
    private static final AtomicReference<Request> pending = new AtomicReference<>();
    private static Request frame;

    private RspsTestWidgets() {
    }

    public static String see(String filter) throws Exception {
        return byGroup(filter, "zie");
    }

    public static String inspect(String filter) throws Exception {
        if (filter.equals("state")) {
            return request(new Request(-1, "inspect", "state"));
        }
        return byGroup(filter, "inspect");
    }

    private static String byGroup(String filter, String command) throws Exception {
        int group = filter.isEmpty() ? -1 : Integer.parseInt(filter);
        if (!filter.isEmpty() && (group < 0 || group > 65535)) {
            return "err " + command + " [if]";
        }
        return request(new Request(group, command, ""));
    }

    /** Test clients only: the camera zoom back to the default (or to the given value), without saving it as the player's choice. */
    public static String zoom(final String value) {
        final String wanted = value == null ? "" : value.trim();
        CameraZoomController.restoreZoom(wanted.isEmpty() ? CameraZoomController.DEFAULT_ZOOM : Integer.parseInt(wanted));
        return "ok zoom " + CameraZoomController.getZoom();
    }

    public static String targets(String selector) throws Exception {
        return request(new Request(-1, "targets", selector));
    }

    public static String menu(String selector) throws Exception {
        return request(new Request(-1, "testmenu", selector));
    }

    private static String request(Request request) throws Exception {
        if (!pending.compareAndSet(null, request)) {
            return "err " + request.command + ": er loopt al een aanvraag";
        }
        try {
            return request.result.get(5, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            return "err " + request.command + ": geen getekend interfaceframe binnen 5 seconden";
        } finally {
            pending.compareAndSet(request, null);
            request.result.cancel(false);
        }
    }

    static void begin(int originX, int originY) {
        frame = pending.getAndSet(null);
        if (frame != null) {
            frame.originX = originX;
            frame.originY = originY;
        }
    }

    static void end() {
        Request completed = frame;
        frame = null;
        if (completed != null && !completed.result.isDone()) {
            if (completed.command.equals("testmenu")) {
                completed.result.complete(RspsTestTargets.menu(completed.selector));
            } else if (completed.command.equals("targets") && MiniMenu.open) {
                completed.result.complete("err doel kan bedekt zijn: sluit eerst het open menu");
            } else {
                if (completed.selector.equals("state") && completed.command.equals("inspect")) {
                    StringBuilder state = new StringBuilder("{\"kind\":\"state\",\"player\":");
                    quote(state, PlayerEntity.self == null ? null : PlayerEntity.self.getNameUnfiltered());
                    state.append(",\"vars\":");
                    state.append(TimedVarDomain.instance == null ? 0 : Arrays.hashCode(TimedVarDomain.instance.varValues));
                    completed.widgets.add(state.append('}'));
                }
                completed.result.complete("ok " + completed.command + " " + completed.widgets);
            }
        }
    }

    static void scene(int x, int y, int width, int height) {
        Request request = frame;
        if (request != null && request.command.equals("targets") && !request.result.isDone()
                && !request.selector.isEmpty()) {
            RspsTestTargets.scene(request.widgets, request.selector, x, y, width, height,
                    request.originX, request.originY);
        }
    }

    static void drawn(Component child, int x, int y, int left, int top, int right, int bottom,
                      int parentLeft, int parentTop, int parentRight, int parentBottom) {
        Request request = frame;
        if (request == null || request.result.isDone() || request.command.equals("testmenu")
                || child.slot == -1 || child.width <= 0 || child.height <= 0) {
            return;
        }
        boolean clipped = left > x || top > y || right < x + child.width || bottom < y + child.height;
        boolean inspect = request.command.equals("inspect");
        if (!inspect && (right <= left || bottom <= top || clipped && request.command.equals("zie"))) {
            return;
        }
        int group = child.slot >>> 16;
        if (request.group != -1 && request.group != group) {
            return;
        }
        StringBuilder row = new StringBuilder("{\"if\":").append(group)
                .append(",\"comp\":").append(child.slot & 65535)
                .append(",\"slot\":").append(child.id)
                .append(",\"type\":").append(child.type)
                .append(",\"x\":").append(x - request.originX)
                .append(",\"y\":").append(y - request.originY)
                .append(",\"w\":").append(child.width)
                .append(",\"h\":").append(child.height)
                .append(",\"item\":").append(child.invObject)
                .append(",\"itemName\":");
        quote(row, child.invObject < 0 || ObjTypeList.instance == null
                ? null : ObjTypeList.instance.list(child.invObject).name);
        row.append(",\"text\":");
        quote(row, child.text);
        row.append(",\"opBase\":");
        quote(row, child.opBase);
        row.append(",\"ops\":[");
        StringJoiner options = new StringJoiner(",");
        if (child.ops != null) {
            for (int op = 0; op < child.ops.length; op++) {
                String label = InterfaceManager.getOp(child, op);
                if (label != null) {
                    options.add(quote(new StringBuilder(), label));
                }
            }
        }
        row.append(options).append(']');
        if (request.command.equals("targets") || inspect) {
            row.append(",\"clip\":");
            box(row, request, left, top, right, bottom)
                    .append(",\"clipped\":").append(clipped)
                    .append(",\"click\":").append(child.onClick != null || options.length() != 0
                            || child.invObject >= 0 || InterfaceManager.serverActiveProperties(child).isPauseButton())
                    .append(",\"layer\":").append(child.layer)
                    .append(",\"intercept\":").append(child.noClickThrough)
                    .append(",\"block\":").append(child.noClickThrough
                            || child.type == Component.TYPE_RECTANGLE && child.filled && child.transparency == 0);
        }
        if (inspect) {
            row.append(",\"host\":");
            box(row, request, parentLeft, parentTop, parentRight, parentBottom);
            if (request.selector.equals("state")) {
                row.append(",\"visual\":[").append(child.graphic).append(',').append(child.obj)
                        .append(',').append(child.colour).append(',').append(child.transparency)
                        .append(',').append(child.scrollX).append(',').append(child.scrollY)
                        .append(',').append(child.invCount).append(']');
            }
        }
        row.append('}');
        request.widgets.add(row);
    }

    private static StringBuilder box(StringBuilder out, Request request, int left, int top, int right, int bottom) {
        return out.append('[').append(left - request.originX).append(',').append(top - request.originY)
                .append(',').append(right - request.originX).append(',').append(bottom - request.originY).append(']');
    }

    static void text(Component child, int x, int y, FontMetrics metrics, Sprite[] icons, String text) {
        Request request = frame;
        int group = child.slot >>> 16;
        if (request == null || !request.command.equals("inspect") || request.result.isDone()
                || (request.group != -1 && request.group != group) || text == null || text.isEmpty()) {
            return;
        }
        int padding = metrics.paddingBottom + metrics.paddingTop;
        int spacing = child.textHeight == 0 ? metrics.verticalSpacing : child.textHeight;
        boolean wraps = child.height >= spacing + padding || child.height >= 2 * spacing;
        int total = metrics.splitLines(request.textLines, wraps ? new int[]{child.width} : null, icons, text);
        int max = child.maxLines == -1 ? Math.max(1, child.height / Math.max(1, spacing)) : child.maxLines;
        int lines = max > 0 ? Math.min(max, total) : total;
        int neededHeight = lines == 0 ? 0 : padding + spacing * (total - 1);
        int slack = child.height - padding - spacing * (lines - 1);
        int top = y;
        if (child.textAlignY == 1 || child.textAlignY == 3 && lines == 1) {
            top += slack / 2;
        } else if (child.textAlignY == 2) {
            top += slack;
        } else if (child.textAlignY == 3) {
            int gap = Math.max(0, slack / (lines + 1));
            top += gap;
            spacing += gap;
        }
        int widest = 0;
        StringJoiner boxes = new StringJoiner(",", "[", "]");
        for (int line = 0; line < total; line++) {
            int width = metrics.stringWidth(icons, request.textLines[line]);
            widest = Math.max(width, widest);
            if (line >= lines || width == 0) {
                continue;
            }
            int left = x;
            if (child.textAlignX == 1) {
                left += (child.width - width) / 2;
            } else if (child.textAlignX == 2) {
                left += child.width - width;
            } else if (child.textAlignX == 3 && line < lines - 1) {
                width = child.width;
            }
            int lineY = top + spacing * line;
            boxes.add(box(new StringBuilder(), request, left, lineY, left + width, lineY + padding));
        }
        StringBuilder row = new StringBuilder("{\"kind\":\"text\",\"if\":").append(group)
                .append(",\"comp\":").append(child.slot & 65535).append(",\"slot\":").append(child.id)
                .append(",\"needed\":[").append(widest).append(',').append(neededHeight).append(']')
                .append(",\"actualLines\":").append(total).append(",\"fitsLines\":").append(lines)
                .append(",\"text\":");
        quote(row, text).append(",\"lines\":").append(boxes).append('}');
        request.widgets.add(row);
    }

    static StringBuilder quote(StringBuilder out, String value) {
        out.append('"');
        if (value != null) {
            for (int index = 0; index < value.length(); index++) {
                char character = value.charAt(index);
                if (character == '"' || character == '\\') {
                    out.append('\\').append(character);
                } else if (character < 32) {
                    out.append("\\u00");
                    out.append(Character.forDigit(character >> 4, 16));
                    out.append(Character.forDigit(character & 15, 16));
                } else {
                    out.append(character);
                }
            }
        }
        return out.append('"');
    }

    private static final class Request {
        final int group;
        final String command;
        final String selector;
        final CompletableFuture<String> result = new CompletableFuture<>();
        final StringJoiner widgets = new StringJoiner(",", "[", "]");
        final String[] textLines = new String[100];
        int originX;
        int originY;

        Request(int group, String command, String selector) {
            this.group = group;
            this.command = command;
            this.selector = selector;
        }
    }
}
