import com.jagex.game.runetek6.config.objtype.ObjTypeList;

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
        int group = filter.isEmpty() ? -1 : Integer.parseInt(filter);
        if (!filter.isEmpty() && (group < 0 || group > 65535)) {
            return "err zie [if]";
        }
        Request request = new Request(group);
        if (!pending.compareAndSet(null, request)) {
            return "err zie: er loopt al een aanvraag";
        }
        try {
            return request.result.get(5, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            return "err zie: geen getekend interfaceframe binnen 5 seconden";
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
        if (completed != null) {
            completed.result.complete("ok zie " + completed.widgets);
        }
    }

    static void drawn(Component child, int x, int y, int left, int top, int right, int bottom) {
        Request request = frame;
        if (request == null || request.result.isDone() || child.slot == -1
                || child.width <= 0 || child.height <= 0
                || left > x || top > y || right < x + child.width || bottom < y + child.height) {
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
        row.append(options).append("]}");
        request.widgets.add(row);
    }

    private static StringBuilder quote(StringBuilder out, String value) {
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
        final CompletableFuture<String> result = new CompletableFuture<>();
        final StringJoiner widgets = new StringJoiner(",", "[", "]");
        int originX;
        int originY;

        Request(int group) {
            this.group = group;
        }
    }
}
