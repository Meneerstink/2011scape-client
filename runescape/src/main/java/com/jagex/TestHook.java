package com.jagex;

import com.jagex.game.runetek6.client.GameShell;
import com.jagex.graphics.Toolkit;
import com.jagex.graphics.awt.DesktopDisplay;

import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import java.awt.Canvas;
import java.awt.Component;
import java.awt.EventQueue;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.Dialog;
import java.awt.Frame;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Agent team 2026-10-14 (owner: "ik wil mijn computer kunnen gebruiken, youtube enzo"): a test client started with
 * {@code -Drsps.testHook=<port>} (tools\live\RestartClient.ps1) takes clicks, keys and screenshots over a local socket
 * instead of the real mouse, keyboard and screen. Input is dispatched straight to the AWT components, screenshots are read
 * back from the toolkit's own frame, so the window may sit behind the owner's other windows. Only the agent's test client
 * passes the property; the owner's and the players' clients never open the port.
 *
 * <p>One command per line, coordinates in the window's client area (the same ones tools\live\ClientDriver.ps1 Click-At
 * always used): {@code ping | move x y | click x y [left|right|middle] | press x y [b] | release x y [b] | wheel x y n |
 * keys <SendKeys text> | keydown vk|name | keyup vk|name | state | shot <png path>}. Every answer is one line, {@code ok ...} or {@code err ...}.
 */
public final class TestHook {

    /**
     * The test client plays no sound through the speakers (owner 2026-10-14: "ik hoor runescape geluiden"); the mixer, the
     * sound queue and [avtrace] run unchanged, only the finished samples are zeroed. {@code -Drsps.testSound=true} = audible.
     */
    public static final boolean SILENT = System.getProperty("rsps.testHook") != null && !Boolean.getBoolean("rsps.testSound");

    /**
     * Owner 2026-12-12 ("zo moeten ze altijd openen he op low en zonder bewegende achtergrond tenzij t echt anders moet"): every
     * test client, however it was started, opens on Min with the still login painting. {@code -Drsps.testDetail=keep} = the
     * graphics and background saved in its preferences, for items about what a player sees.
     */
    public static final boolean START_LOW = startsLow(System.getProperty("rsps.testHook"), System.getProperty("rsps.testDetail"));

    static boolean startsLow(String hook, String detail) {
        return hook != null && !hook.isEmpty() && (detail == null || detail.isEmpty() || detail.equals("min"));
    }

    private static volatile CompletableFuture<int[]> frameRequest;
    private static volatile boolean linearStretchForTest;
    private static boolean presentedFrame;

    /** "detail min|mid" waiting for the game thread ({@link #processPending}). */
    private static final java.util.concurrent.atomic.AtomicReference<CompletableFuture<String>> detailRequest =
        new java.util.concurrent.atomic.AtomicReference<>();

    private static volatile String detailWanted;

    /** Set by the hook command 'answer': the answer of the next client-side dialog (null = open the real window). */
    public static volatile String dialogAnswer;

    private static int frameWidth;

    private static int frameHeight;

    private TestHook() {
    }

    public static void start() {
        final String value = System.getProperty("rsps.testHook");
        if (value == null || value.isEmpty()) {
            return;
        }
        final int port;
        try {
            port = Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            System.out.println("[testhook] bad port " + value);
            return;
        }
        if (START_LOW) {
            detailWanted = "min";
            detailRequest.set(new CompletableFuture<>());
            System.out.println("[testhook] opens on low (rsps.testDetail=keep = saved graphics)");
        }
        if (IDLE_MINUTES > 0) {
            final Thread idle = new Thread(TestHook::closeWhenIdle, "rsps-testhook-idle");
            idle.setDaemon(true);
            idle.start();
        }
        final Thread thread = new Thread(() -> serve(port), "rsps-testhook");
        thread.setDaemon(true);
        thread.start();
    }

    /**
     * Owner 2026-12-12 (a test client stood open for nothing and slowed his laptop): a test client that gets no hook command for
     * this many minutes closes itself, whichever agent started it. {@code -Drsps.testIdleMinutes=<n>}, 0 = never. The view-only
     * window the owner watches has its own time ({@link #viewUntil}) and stays open until that has passed.
     */
    private static final int IDLE_MINUTES = Integer.getInteger("rsps.testIdleMinutes", 5);

    private static volatile long lastCommand = System.nanoTime();

    static boolean idleTooLong(long now, long last, int minutes, boolean watched) {
        return minutes > 0 && !watched && now - last > minutes * 60_000_000_000L;
    }

    private static void closeWhenIdle() {
        while (true) {
            try {
                Thread.sleep(10_000L);
            } catch (InterruptedException e) {
                return;
            }
            final boolean watched = viewOnly && System.currentTimeMillis() <= viewUntil;
            if (idleTooLong(System.nanoTime(), lastCommand, IDLE_MINUTES, watched)) {
                System.out.println("[testhook] no command for " + IDLE_MINUTES + " minutes - closing this test client");
                System.out.flush();
                Runtime.getRuntime().halt(0);
            }
        }
    }

    private static void serve(int port) {
        try (ServerSocket server = new ServerSocket(port, 4, InetAddress.getLoopbackAddress())) {
            System.out.println("[testhook] listening on 127.0.0.1:" + port);
            while (true) {
                try (Socket socket = server.accept();
                     BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                     PrintWriter out = new PrintWriter(socket.getOutputStream(), true)) {
                    String line;
                    while ((line = in.readLine()) != null) {
                        String answer;
                        lastCommand = System.nanoTime();
                        try {
                            answer = handle(line.trim());
                        } catch (Exception e) {
                            answer = "err " + e;
                        }
                        lastCommand = System.nanoTime();
                        out.println(answer);
                    }
                } catch (Exception e) {
                    System.out.println("[testhook] connection: " + e);
                }
            }
        } catch (Exception e) {
            System.out.println("[testhook] cannot listen on " + port + ": " + e);
        }
    }

    private static String handle(String line) throws Exception {
        if (line.isEmpty()) {
            return "err empty";
        }
        final String[] a = line.split(" ", 2);
        final String cmd = a[0].toLowerCase();
        final String rest = a.length > 1 ? a[1] : "";
        final String[] p = rest.isEmpty() ? new String[0] : rest.trim().split("\\s+");
        final Canvas canvas = GameShell.canvas;
        if (canvas == null || !canvas.isShowing()) {
            return "err canvas not showing (window minimised?)";
        }
        // The game only draws the console caret and sends focus to the server when it thinks it has focus.
        GameShell.focus_in = true;
        // N620 view-only: every hook command keeps the 'alleen kijken' window alive for another viewMinutes.
        if (viewOnly) {
            viewUntil = System.currentTimeMillis() + viewMinutes * 60_000L;
        }
        switch (cmd) {
            case "view": {
                // N620 (owner 14-11 23:58: a click in the bedekte client walked teamtest1 out of the Porazdir fight): 'view on [min]'
                // drops the REAL mouse and keyboard on this window while a test script runs (hook input still works, it does not go
                // through the event queue); the title says so. Off again with 'view off', or by itself after [min] (default 30)
                // without any hook command - a crashed script never leaves the client deaf.
                final String v = p.length > 0 ? p[0].toLowerCase() : "";
                if (v.equals("on")) {
                    viewMinutes = p.length > 1 ? Math.max(1, Integer.parseInt(p[1])) : 30;
                    setView(true);
                } else if (v.equals("off")) {
                    setView(false);
                } else if (!v.isEmpty()) {
                    return "err view on [minutes] | off";
                }
                return "ok view " + (viewOnly ? "on (" + viewMinutes + " min)" : "off");
            }
            case "answer": {
                // RUNELITE-PLUGINS-12/16: the next client-side dialog (Ground Markers Label / Color / Import / Clear) takes this
                // answer instead of opening a window the hook cannot type in ('answer -' = cancel, 'answer off' = windows again).
                dialogAnswer = rest.equalsIgnoreCase("off") ? null : rest;
                return "ok answer " + (dialogAnswer == null ? "off" : "'" + dialogAnswer + "'");
            }
            case "xpcanvas": {
                // RUNELITE-PLUGINS-12/21: the XP Tracker panel's "Add to canvas" / "Remove from canvas" for skill <n> (the Swing
                // popup menu is outside the game canvas the hook clicks in).
                final int skill = Integer.parseInt(rest.trim());
                final Class<?> tracker = Class.forName("RspsXpTracker"); // default package: only by reflection from here
                final java.lang.reflect.Method toggle = tracker.getDeclaredMethod("toggleCanvas", int.class);
                final java.lang.reflect.Method onCanvas = tracker.getDeclaredMethod("onCanvas", int.class);
                toggle.setAccessible(true); // package-private in the default package
                onCanvas.setAccessible(true);
                toggle.invoke(null, skill);
                final boolean on = (Boolean) onCanvas.invoke(null, skill);
                return "ok xpcanvas " + skill + " " + (on ? "on" : "off");
            }
            case "titlebar": {
                // CLIENT-VENSTER-OSRS (11-12): 'titlebar <tooltip>' = click the RuneLite title-bar button with that tooltip
                // (Screenshot / Close sidebar / Open sidebar) on the event thread; the hook cannot click the window chrome.
                final String tip = rest;
                final java.util.concurrent.atomic.AtomicReference<String> clicked = new java.util.concurrent.atomic.AtomicReference<>();
                EventQueue.invokeAndWait(() -> {
                    for (java.awt.Frame f : java.awt.Frame.getFrames()) {
                        if (f instanceof javax.swing.JFrame && ((javax.swing.JFrame) f).getJMenuBar() != null) {
                            javax.swing.AbstractButton b = titleButton(((javax.swing.JFrame) f).getJMenuBar(), tip);
                            if (b != null) {
                                clicked.set(b.getToolTipText());
                                SwingUtilities.invokeLater(b::doClick);
                                return;
                            }
                        }
                    }
                });
                return clicked.get() == null ? "err no title-bar button " + tip : "ok titlebar " + clicked.get();
            }
            case "sidebar": {
                // SPELER-20261205-1 (P0 'tile indicator kleur kiezen crasht de client'): drive the Swing sidebar the hook cannot click.
                // 'sidebar open <pluginId>' = its config page; 'sidebar click <componentName>' = doClick later on the event thread
                // (a modal dialog then runs there); 'sidebar windows' = every open window (title, visible, bounds, modal);
                // 'sidebar closedialogs' = dispose every open Dialog.
                final String sub = p.length > 0 ? p[0].toLowerCase() : "";
                final Class<?> sidebar = Class.forName("RspsSidebar");
                switch (sub) {
                    case "open": {
                        final java.lang.reflect.Method open = sidebar.getDeclaredMethod("openLater", String.class);
                        open.setAccessible(true);
                        open.invoke(null, p[1]);
                        return "ok sidebar open " + p[1];
                    }
                    case "stretched": {
                        if (p.length != 6) {
                            return "err sidebar stretched <enabled> <aspect> <integer> <fast> <percent>";
                        }
                        final Class<?> config = Class.forName("RspsHudConfig");
                        final java.lang.reflect.Method put = config.getDeclaredMethod("put", String.class, String.class);
                        put.setAccessible(true);
                        final String[] keys = {"enabled", "keepAspectRatio", "integerScaling", "increasedPerformance", "scalingFactor"};
                        EventQueue.invokeAndWait(() -> {
                            try {
                                for (int n = 0; n < keys.length; n++) {
                                    put.invoke(null, "stretchedmode." + keys[n], p[n + 1]);
                                }
                            } catch (ReflectiveOperationException e) {
                                throw new IllegalStateException(e);
                            }
                        });
                        return "ok sidebar " + rest;
                    }
                    case "click": {
                        final java.lang.reflect.Field inst = sidebar.getDeclaredField("instance");
                        inst.setAccessible(true);
                        final Object bar = inst.get(null);
                        if (bar == null) return "err no sidebar";
                        final java.lang.reflect.Method find = sidebar.getDeclaredMethod("find", String.class);
                        find.setAccessible(true);
                        final java.util.concurrent.atomic.AtomicReference<String> found = new java.util.concurrent.atomic.AtomicReference<>();
                        EventQueue.invokeAndWait(() -> {
                            try {
                                final Object c = find.invoke(bar, p[1]);
                                found.set(c == null ? null : c.getClass().getSimpleName());
                                if (c instanceof javax.swing.AbstractButton) {
                                    final javax.swing.AbstractButton b = (javax.swing.AbstractButton) c;
                                    SwingUtilities.invokeLater(b::doClick);
                                }
                            } catch (Exception e) {
                                found.set("error " + e);
                            }
                        });
                        return found.get() == null ? "err no component " + p[1] : "ok sidebar click " + p[1] + " (" + found.get() + ")";
                    }
                    case "text": {
                        // RUNELITE-GELIJK-1212/14: 'sidebar text <componentName> [text...]' = fill a text box and leave it (that saves it).
                        final java.lang.reflect.Field inst = sidebar.getDeclaredField("instance");
                        inst.setAccessible(true);
                        final Object bar = inst.get(null);
                        if (bar == null) return "err no sidebar";
                        final java.lang.reflect.Method find = sidebar.getDeclaredMethod("find", String.class);
                        find.setAccessible(true);
                        final String text = String.join(" ", java.util.Arrays.copyOfRange(p, 2, p.length));
                        final java.util.concurrent.atomic.AtomicReference<String> res = new java.util.concurrent.atomic.AtomicReference<>();
                        EventQueue.invokeAndWait(() -> {
                            try {
                                final Object c = find.invoke(bar, p[1]);
                                if (!(c instanceof javax.swing.text.JTextComponent)) {
                                    res.set("err no text box " + p[1]);
                                    return;
                                }
                                final javax.swing.text.JTextComponent box = (javax.swing.text.JTextComponent) c;
                                box.setText(text);
                                final java.awt.event.FocusEvent left = new java.awt.event.FocusEvent(box, java.awt.event.FocusEvent.FOCUS_LOST);
                                for (java.awt.event.FocusListener listener : box.getFocusListeners()) {
                                    listener.focusLost(left);
                                }
                                res.set("ok sidebar text " + p[1] + " = '" + box.getText() + "'");
                            } catch (Exception e) {
                                res.set("err " + e);
                            }
                        });
                        return res.get();
                    }
                    case "popup": {
                        // RUNELITE-PLUGINS-12/59: 'sidebar popup <componentName> [item text...]' = show that component's right-click menu
                        // (for a photo), or click the item with that text in it.
                        final java.lang.reflect.Field inst = sidebar.getDeclaredField("instance");
                        inst.setAccessible(true);
                        final Object bar = inst.get(null);
                        if (bar == null) return "err no sidebar";
                        final java.lang.reflect.Method find = sidebar.getDeclaredMethod("find", String.class);
                        find.setAccessible(true);
                        final String item = p.length > 2 ? String.join(" ", java.util.Arrays.copyOfRange(p, 2, p.length)) : null;
                        final java.util.concurrent.atomic.AtomicReference<String> res = new java.util.concurrent.atomic.AtomicReference<>();
                        EventQueue.invokeAndWait(() -> {
                            try {
                                final Object c = find.invoke(bar, p[1]);
                                final javax.swing.JPopupMenu menu = c instanceof javax.swing.JComponent ? ((javax.swing.JComponent) c).getComponentPopupMenu() : null;
                                if (menu == null) {
                                    res.set("err no popup on " + p[1]);
                                    return;
                                }
                                final StringBuilder items = new StringBuilder();
                                javax.swing.JMenuItem hit = null;
                                for (java.awt.Component mc : menu.getComponents()) {
                                    if (mc instanceof javax.swing.JMenuItem) {
                                        final String t = ((javax.swing.JMenuItem) mc).getText();
                                        items.append(" | ").append(t);
                                        if (item != null && t.equalsIgnoreCase(item)) hit = (javax.swing.JMenuItem) mc;
                                    }
                                }
                                if (item == null) {
                                    menu.show((java.awt.Component) c, 30, 20);
                                    res.set("ok popup shown" + items);
                                } else if (hit == null) {
                                    res.set("err no item '" + item + "'" + items);
                                } else {
                                    menu.setVisible(false);
                                    SwingUtilities.invokeLater(hit::doClick);
                                    res.set("ok popup click " + item);
                                }
                            } catch (Exception e) {
                                res.set("error " + e);
                            }
                        });
                        return res.get();
                    }
                    case "windows": {
                        final StringBuilder sb = new StringBuilder("ok windows");
                        for (Window w : Window.getWindows()) {
                            if (!w.isDisplayable()) continue;
                            final String title = w instanceof Dialog ? ((Dialog) w).getTitle() : w instanceof Frame ? ((Frame) w).getTitle() : "";
                            sb.append(" | ").append(w.getClass().getSimpleName()).append(" '").append(title).append("' vis=").append(w.isVisible())
                                .append(" showing=").append(w.isShowing()).append(" ").append(w.getBounds().x).append(",").append(w.getBounds().y)
                                .append(" ").append(w.getWidth()).append("x").append(w.getHeight())
                                .append(w instanceof Dialog ? " modal=" + ((Dialog) w).isModal() : "")
                                .append(" focused=").append(w.isFocused()).append(" top=").append(w.isAlwaysOnTop());
                        }
                        return sb.toString();
                    }
                    case "pick": {
                        // 'sidebar pick rrggbb': the open colour chooser gets that colour and its OK button is pressed.
                        final java.awt.Color colour = new java.awt.Color(Integer.parseInt(p[1], 16));
                        final java.util.concurrent.atomic.AtomicReference<String> res = new java.util.concurrent.atomic.AtomicReference<>("err no chooser");
                        EventQueue.invokeAndWait(() -> {
                            for (Window w : Window.getWindows()) {
                                if (!(w instanceof Dialog) || !w.isShowing()) continue;
                                final javax.swing.JColorChooser cc = findType(w, javax.swing.JColorChooser.class);
                                final javax.swing.JButton ok = findButton(w, "OK");
                                if (cc == null || ok == null) continue;
                                cc.setColor(colour);
                                SwingUtilities.invokeLater(ok::doClick);
                                res.set("ok picked " + p[1]);
                            }
                        });
                        return res.get();
                    }
                    case "exercise": {
                        // NACHTRUN 06-12 blok 4: every setting of one plugin worked and put back (RspsSidebar.exercise).
                        final java.lang.reflect.Field inst2 = sidebar.getDeclaredField("instance");
                        inst2.setAccessible(true);
                        final Object bar2 = inst2.get(null);
                        if (bar2 == null) return "err no sidebar";
                        final java.lang.reflect.Method ex = sidebar.getDeclaredMethod("exercise", String.class);
                        ex.setAccessible(true);
                        final java.util.concurrent.atomic.AtomicReference<String> out = new java.util.concurrent.atomic.AtomicReference<>("err exercise");
                        EventQueue.invokeAndWait(() -> {
                            try {
                                out.set((String) ex.invoke(bar2, p[1]));
                            } catch (Exception e) {
                                out.set("err exercise " + e);
                            }
                        });
                        return out.get();
                    }
                    case "closedialogs": {
                        int n = 0;
                        for (Window w : Window.getWindows()) {
                            if (w instanceof Dialog && w.isShowing()) {
                                final Window d = w;
                                SwingUtilities.invokeLater(d::dispose);
                                n++;
                            }
                        }
                        return "ok closed " + n;
                    }
                    default:
                        return "err sidebar open <plugin> | click <name> | windows | closedialogs";
                }
            }
            case "ping": {
                final Point o = canvasOffset(canvas);
                final Window w = SwingUtilities.getWindowAncestor(canvas);
                final Insets in = w.getInsets();
                return "ok canvas " + canvas.getWidth() + "x" + canvas.getHeight() + " at " + o.x + "," + o.y + " client "
                    + (w.getWidth() - in.left - in.right) + "x" + (w.getHeight() - in.top - in.bottom);
            }
            case "window": {
                if (GameShell.fsframe != null || p.length != 2) {
                    return "err window <game width> <game height> requires windowed mode";
                }
                DesktopDisplay.restoreWindowSize(i(p, 0), i(p, 1));
                EventQueue.invokeAndWait(() -> {});
                return "ok window " + GameShell.loaderApplet.getWidth() + "x" + GameShell.loaderApplet.getHeight();
            }
            case "stretchlayout":
                return "ok layout window=" + GameShell.frameWid + "x" + GameShell.frameHei
                    + " logical=" + StretchedMode.realWidth() + "x" + StretchedMode.realHeight()
                    + " drawn=" + StretchedMode.stretchedWidth() + "x" + StretchedMode.stretchedHeight()
                    + " offset=" + StretchedMode.drawX() + "," + StretchedMode.drawY()
                    + " renderer=" + (Toolkit.active == null ? "none" : Toolkit.active.getClass().getSimpleName());
            case "stretchfilter":
                if (!rest.equals("linear") && !rest.equals("hybrid")) {
                    return "err stretchfilter linear|hybrid";
                }
                linearStretchForTest = rest.equals("linear");
                return "ok stretchfilter " + rest;
            case "move":
                mouse(MouseEvent.MOUSE_MOVED, i(p, 0), i(p, 1), 0, 0);
                return "ok";
            case "click": {
                final int button = button(p, 2);
                final int x = i(p, 0);
                final int y = i(p, 1);
                mouse(MouseEvent.MOUSE_MOVED, x, y, 0, 0);
                Thread.sleep(40);
                mouse(MouseEvent.MOUSE_PRESSED, x, y, button, 1);
                Thread.sleep(60);
                mouse(MouseEvent.MOUSE_RELEASED, x, y, button, 1);
                mouse(MouseEvent.MOUSE_CLICKED, x, y, button, 1);
                return "ok";
            }
            case "zie":
                return (String) Class.forName("RspsTestWidgets").getMethod("see", String.class).invoke(null, rest);
            case "inspect":
                return (String) Class.forName("RspsTestWidgets").getMethod("inspect", String.class).invoke(null, rest);
            case "targets":
                return (String) Class.forName("RspsTestWidgets").getMethod("targets", String.class).invoke(null, rest);
            case "zoom":
                return (String) Class.forName("RspsTestWidgets").getMethod("zoom", String.class).invoke(null, rest);
            case "testmenu":
                return (String) Class.forName("RspsTestWidgets").getMethod("menu", String.class).invoke(null, rest);
            case "canvaspoint": {
                Point origin = canvasOffset(GameShell.canvas);
                int x = i(p, 0), y = i(p, 1);
                if (StretchedMode.active() || StretchedMode.windowCanvas()) {
                    int width = StretchedMode.windowCanvas() ? StretchedMode.stretchedWidth() : StretchedMode.drawnWidth();
                    int height = StretchedMode.windowCanvas() ? StretchedMode.stretchedHeight() : StretchedMode.drawnHeight();
                    x = StretchedMode.drawX() + (int) ((x + 0.5) * width / StretchedMode.realWidth());
                    y = StretchedMode.drawY() + (int) ((y + 0.5) * height / StretchedMode.realHeight());
                }
                if (x < 0 || y < 0 || x >= GameShell.canvas.getWidth() || y >= GameShell.canvas.getHeight()) {
                    return "err doel buiten canvas";
                }
                return "ok canvaspoint " + (origin.x + x) + " " + (origin.y + y);
            }
            case "menufind": {
                // 05-12: where the open menu line with <text> is drawn, in GAME coordinates (765x503 fixed surface) - NOT canvas
                // coordinates: the fixed game sits offset in a bigger canvas, so lib/tl.py converts (game_xy) and clicks itself.
                return (String) Class.forName("RspsMenuHook").getDeclaredMethod("find", String.class).invoke(null, rest);
            }
            case "menu": {
                // NOTE 05-12: x,y below are game coordinates; this only hits when the game is drawn at canvas 0,0 (fixed, no
                // margin). lib/tl.py uses 'menufind' + its own conversion instead.
                // TESTHOOK-MENU-TEKST (nachtrun 05-12): 'menu <text>' = left-click the open right-click menu line containing <text>
                // (RspsMenuHook works out where that line is drawn now), so a script picks 'Label' by name instead of a fixed pixel.
                if (rest.trim().isEmpty()) {
                    return "err menu <text>";
                }
                final String found = (String) Class.forName("RspsMenuHook").getDeclaredMethod("find", String.class).invoke(null, rest);
                if (found.startsWith("err")) {
                    return found;
                }
                final String[] f = found.split(" ", 3);
                final int x = Integer.parseInt(f[0]);
                final int y = Integer.parseInt(f[1]);
                mouse(MouseEvent.MOUSE_MOVED, x, y, 0, 0);
                Thread.sleep(40);
                mouse(MouseEvent.MOUSE_PRESSED, x, y, MouseEvent.BUTTON1, 1);
                Thread.sleep(60);
                mouse(MouseEvent.MOUSE_RELEASED, x, y, MouseEvent.BUTTON1, 1);
                mouse(MouseEvent.MOUSE_CLICKED, x, y, MouseEvent.BUTTON1, 1);
                return "ok menu '" + (f.length > 2 ? f[2] : "") + "' at " + x + "," + y;
            }
            case "press":
                mouse(MouseEvent.MOUSE_PRESSED, i(p, 0), i(p, 1), button(p, 2), 1);
                return "ok";
            case "release":
                mouse(MouseEvent.MOUSE_RELEASED, i(p, 0), i(p, 1), button(p, 2), 1);
                return "ok";
            case "drag":
                mouse(MouseEvent.MOUSE_DRAGGED, i(p, 0), i(p, 1), button(p, 2), 0);
                return "ok";
            case "wheel":
                wheel(i(p, 0), i(p, 1), i(p, 2));
                return "ok";
            case "keys":
                keys(rest);
                return "ok";
            case "keydown":
                key(KeyEvent.KEY_PRESSED, vk(p, 0), KeyEvent.CHAR_UNDEFINED, 0);
                return "ok";
            case "keyup":
                key(KeyEvent.KEY_RELEASED, vk(p, 0), KeyEvent.CHAR_UNDEFINED, 0);
                return "ok";
            case "postclick": {
                // N620 proof of 'view on': a click POSTED to the system event queue = the same road as a real OS mouse click (the
                // normal hook 'click' dispatches straight to the component and is never filtered).
                final Object[] t = target(i(p, 0), i(p, 1));
                final Component c = (Component) t[0];
                final Point at = (Point) t[1];
                final EventQueue q = java.awt.Toolkit.getDefaultToolkit().getSystemEventQueue();
                final long now = System.currentTimeMillis();
                q.postEvent(new MouseEvent(c, MouseEvent.MOUSE_MOVED, now, 0, at.x, at.y, 0, false, 0));
                q.postEvent(new MouseEvent(c, MouseEvent.MOUSE_PRESSED, now + 40, InputEvent.BUTTON1_DOWN_MASK, at.x, at.y, 1, false, MouseEvent.BUTTON1));
                q.postEvent(new MouseEvent(c, MouseEvent.MOUSE_RELEASED, now + 100, 0, at.x, at.y, 1, false, MouseEvent.BUTTON1));
                q.postEvent(new MouseEvent(c, MouseEvent.MOUSE_CLICKED, now + 100, 0, at.x, at.y, 1, false, MouseEvent.BUTTON1));
                return "ok posted" + (viewOnly ? " (view on: should be dropped)" : "");
            }
            case "state":
                // N620 (15-11): where the client is, so a script waits for 'step=11 GAME_SCREEN' instead of guessing (after a cache
                // change the client loads ~6 min while the hook port is already open; login1 typing too early made a NEW account).
                return "ok state " + step() + " fps " + com.jagex.game.runetek6.client.GameShell.currentFps
                    + " canvas " + canvas.getWidth() + "x" + canvas.getHeight() + animState();
            case "detail": {
                // Owner 2026-10-14 ("trage laptop"): the test client plays on Min (the Graphics Options "Min" button, CPU
                // usage lowest) unless an item is about what players see; "mid" = the 78 default profile every player starts on.
                final String level = rest.trim().toLowerCase();
                if (!level.equals("min") && !level.equals("mid") && !level.equals("gl") && !level.equals("java")
                    && !level.equals("dx") && !level.equals("sse") && !level.equals("deco")
                    && !level.equals("wm1") && !level.equals("wm2")
                    && !level.equals("contouroff") && !level.equals("contouron")) {
                    // DMM-HUD-OSRS 05-12: wm1 = fixed, wm2 = resizable (debugconsole ::wm1 / ::wm2) for per-window-mode photos.
                    return "err detail min|mid|gl|java|dx|sse|deco|wm1|wm2|contouroff|contouron";
                }
                final CompletableFuture<String> done = new CompletableFuture<>();
                detailWanted = level;
                detailRequest.set(done);
                return done.get(15, TimeUnit.SECONDS);
            }
            case "shot":
                return shot(rest.trim());
            case "icons": {
                // N537 item audit stap 1: 'icons <idfile> <outdir>' = every id in idfile as <outdir>/<id>.png with the game's own
                // inventory-icon renderer (RspsLootTracker, game thread, 24 per frame); 'icons status' = how far it is.
                final java.lang.reflect.Method m = p.length >= 2
                    ? Class.forName("RspsLootTracker").getDeclaredMethod("dumpIcons", String.class, String.class)
                    : Class.forName("RspsLootTracker").getDeclaredMethod("dumpStatus");
                m.setAccessible(true);
                return (String) (p.length >= 2 ? m.invoke(null, p[0], p[1]) : m.invoke(null));
            }
            case "worn": {
                // N537 item audit stap 2: 'worn <file> <outdir>' = a player per line wearing items, front/side/back/side as
                // <outdir>/<name>.png (WornDump); 'worn status' = how far it is.
                final java.lang.reflect.Method m = p.length >= 2
                    ? Class.forName("WornDump").getDeclaredMethod("start", String.class, String.class)
                    : Class.forName("WornDump").getDeclaredMethod("status");
                m.setAccessible(true);
                return (String) (p.length >= 2 ? m.invoke(null, p[0], p[1]) : m.invoke(null));
            }
            case "iconprio": {
                // N537: switch the item-icon priority rule (JavaModel.iconPriority) to compare old/new icons.
                final java.lang.reflect.Field f = Class.forName("JavaModel").getField("iconPriority");
                if (p.length > 0) {
                    f.setBoolean(null, p[0].equalsIgnoreCase("on"));
                }
                return "ok iconprio " + (f.getBoolean(null) ? "on" : "off");
            }
            case "iconlight": {
                // N537 experiment: the item-icon light (ObjType.sprite xa/ZA) to compare with OSRS icons.
                if (p.length >= 3) {
                    com.jagex.game.runetek6.config.objtype.ObjType.iconAmbient = Float.parseFloat(p[0]);
                    com.jagex.game.runetek6.config.objtype.ObjType.iconSun = Float.parseFloat(p[1]);
                    com.jagex.game.runetek6.config.objtype.ObjType.iconReverseSun = Float.parseFloat(p[2]);
                }
                return "ok iconlight " + com.jagex.game.runetek6.config.objtype.ObjType.iconAmbient + " "
                    + com.jagex.game.runetek6.config.objtype.ObjType.iconSun + " " + com.jagex.game.runetek6.config.objtype.ObjType.iconReverseSun;
            }
            case "fps":
                // N462 skeletal performance check: the client's own frame counter (the same number 'displayfps' shows).
                return "ok fps " + com.jagex.game.runetek6.client.GameShell.currentFps;
            case "skeletal": {
                // N462 skeletal proof: switch the real skeletal player on/off to compare it with the baked classic frames.
                final String v = rest.trim().toLowerCase();
                if (v.equals("on") || v.equals("off")) {
                    com.jagex.graphics.skeletal.SkeletalAnimation.enabled = v.equals("on");
                }
                return "ok skeletal " + (com.jagex.graphics.skeletal.SkeletalAnimation.enabled ? "on" : "off");
            }
            default:
                return "err unknown command " + cmd;
        }
    }

    private static volatile boolean viewOnly;
    private static volatile long viewUntil;
    private static volatile int viewMinutes = 30;
    private static String viewTitle;
    private static boolean viewQueuePushed;

    /** Drops real (OS) mouse/keyboard events while [viewOnly]; hook events are dispatched directly and never pass here. */
    private static final class ViewOnlyQueue extends EventQueue {
        @Override
        protected void dispatchEvent(java.awt.AWTEvent event) {
            if (viewOnly && event instanceof InputEvent) {
                if (System.currentTimeMillis() > viewUntil) {
                    setView(false);
                } else {
                    ((InputEvent) event).consume();
                    return;
                }
            }
            super.dispatchEvent(event);
        }
    }

    /** The title-bar button (anywhere under [c]) whose tooltip is [tip], ignoring case. */
    private static javax.swing.AbstractButton titleButton(java.awt.Component c, String tip) {
        if (c instanceof javax.swing.AbstractButton && tip.equalsIgnoreCase(((javax.swing.AbstractButton) c).getToolTipText())) {
            return (javax.swing.AbstractButton) c;
        }
        if (c instanceof java.awt.Container) {
            for (java.awt.Component child : ((java.awt.Container) c).getComponents()) {
                javax.swing.AbstractButton b = titleButton(child, tip);
                if (b != null) {
                    return b;
                }
            }
        }
        return null;
    }

    private static synchronized void setView(boolean on) {
        if (on && !viewQueuePushed) {
            java.awt.Toolkit.getDefaultToolkit().getSystemEventQueue().push(new ViewOnlyQueue());
            viewQueuePushed = true;
        }
        viewUntil = System.currentTimeMillis() + viewMinutes * 60_000L;
        viewOnly = on;
        final Canvas canvas = GameShell.canvas;
        final Window w = canvas == null ? null : SwingUtilities.getWindowAncestor(canvas);
        if (w instanceof java.awt.Frame) {
            final java.awt.Frame f = (java.awt.Frame) w;
            EventQueue.invokeLater(() -> {
                if (on) {
                    if (viewTitle == null) {
                        viewTitle = f.getTitle();
                    }
                    f.setTitle("TESTSCRIPT LOOPT - niet klikken (alleen kijken) - " + viewTitle);
                } else if (viewTitle != null) {
                    f.setTitle(viewTitle);
                    viewTitle = null;
                }
            });
        }
    }

    /** A key code: a number (37) or a name (LEFT, F1, ENTER, A ... = KeyEvent.VK_<name>); 15-11 'keydown LEFT' was refused. */
    private static int vk(String[] p, int index) {
        if (index >= p.length) {
            throw new IllegalArgumentException("missing key");
        }
        final String k = p[index];
        if (k.chars().allMatch(Character::isDigit)) {
            return Integer.parseInt(k);
        }
        try {
            return KeyEvent.class.getField("VK_" + k.toUpperCase()).getInt(null);
        } catch (NoSuchFieldException | IllegalAccessException e) {
            throw new IllegalArgumentException("unknown key " + k + " (number or KeyEvent name: LEFT, F1, ENTER ...)");
        }
    }

    /** LOGINSCHERM-PRE-EOC 01: ' anim <animateBackgroundDefault>/<animateBackground>' (ClientOptions, default package). */
    private static String animState() {
        try {
            final Object o = Class.forName("ClientOptions").getField("instance").get(null);
            if (o == null) return " anim -";
            final Object d = o.getClass().getField("animateBackgroundDefault").get(o);
            final Object a = o.getClass().getField("animateBackground").get(o);
            final java.lang.reflect.Method v = d.getClass().getMethod("getValue");
            return " anim " + v.invoke(d) + "/" + v.invoke(a);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return " anim ?";
        }
    }

    /** MainLogicManager.step (default package, so by reflection) with its MainLogicStep name. */
    private static String step() {
        try {
            final int step = Class.forName("MainLogicManager").getField("step").getInt(null);
            for (java.lang.reflect.Field f : com.jagex.core.constants.MainLogicStep.class.getFields()) {
                if (f.getType() == int.class && f.getInt(null) == step) {
                    return "step=" + step + " " + f.getName().replace("STEP_", "");
                }
            }
            return "step=" + step;
        } catch (Exception e) {
            return "step=? (" + e + ")";
        }
    }

    private static int i(String[] p, int index) {
        if (index >= p.length) {
            throw new IllegalArgumentException("missing argument " + (index + 1));
        }
        return Integer.parseInt(p[index]);
    }

    private static int button(String[] p, int index) {
        final String b = index < p.length ? p[index].toLowerCase() : "left";
        switch (b) {
            case "right":
                return MouseEvent.BUTTON3;
            case "middle":
                return MouseEvent.BUTTON2;
            case "left":
                return MouseEvent.BUTTON1;
            default:
                // N620/06: a typo ('rigth') used to click left and answer ok - refuse it like an unknown key.
                throw new IllegalArgumentException("unknown mouse button " + p[index] + " (left, right or middle)");
        }
    }

    /** Where the game canvas sits inside the window's client area. */
    private static <T> T findType(Component c, Class<T> type) {
        if (type.isInstance(c)) return type.cast(c);
        if (c instanceof java.awt.Container) {
            for (Component child : ((java.awt.Container) c).getComponents()) {
                final T t = findType(child, type);
                if (t != null) return t;
            }
        }
        return null;
    }

    private static javax.swing.JButton findButton(Component c, String text) {
        if (c instanceof javax.swing.JButton && text.equals(((javax.swing.JButton) c).getText())) return (javax.swing.JButton) c;
        if (c instanceof java.awt.Container) {
            for (Component child : ((java.awt.Container) c).getComponents()) {
                final javax.swing.JButton b = findButton(child, text);
                if (b != null) return b;
            }
        }
        return null;
    }

    private static Point canvasOffset(Canvas canvas) {
        final Window w = SwingUtilities.getWindowAncestor(canvas);
        // Use the same component coordinates as target() and the Swing screenshot.
        // The heavyweight Canvas can report stale screen coordinates after a resize.
        final Point c = SwingUtilities.convertPoint(canvas, 0, 0, w);
        final Insets in = w.getInsets();
        return new Point(c.x - in.left, c.y - in.top);
    }

    /** The component under client-area point x,y (the game canvas or a sidebar control) and the point in its own space. */
    private static Object[] target(int x, int y) {
        final Canvas canvas = GameShell.canvas;
        final Window w = SwingUtilities.getWindowAncestor(canvas);
        final Insets in = w.getInsets();
        final int wx = x + in.left;
        final int wy = y + in.top;
        Component target = SwingUtilities.getDeepestComponentAt(w, wx, wy);
        if (target == null) {
            target = canvas;
        }
        final Point local = SwingUtilities.convertPoint(w, wx, wy, target);
        return new Object[] {target, local};
    }

    private static void mouse(int id, int x, int y, int button, int clicks) throws Exception {
        final Object[] t = target(x, y);
        final Component c = (Component) t[0];
        final Point at = (Point) t[1];
        int mods = 0;
        if (button == MouseEvent.BUTTON1) {
            mods = InputEvent.BUTTON1_DOWN_MASK;
        } else if (button == MouseEvent.BUTTON2) {
            mods = InputEvent.BUTTON2_DOWN_MASK;
        } else if (button == MouseEvent.BUTTON3) {
            mods = InputEvent.BUTTON3_DOWN_MASK;
        }
        if (id == MouseEvent.MOUSE_MOVED || id == MouseEvent.MOUSE_RELEASED || id == MouseEvent.MOUSE_CLICKED) {
            mods = 0;
        }
        final MouseEvent e = new MouseEvent(c, id, System.currentTimeMillis(), mods, at.x, at.y, clicks,
            id == MouseEvent.MOUSE_PRESSED && button == MouseEvent.BUTTON3, button);
        EventQueue.invokeAndWait(() -> c.dispatchEvent(e));
    }

    private static void wheel(int x, int y, int notches) throws Exception {
        final Object[] t = target(x, y);
        final Component c = (Component) t[0];
        final Point at = (Point) t[1];
        final MouseWheelEvent e = new MouseWheelEvent(c, MouseEvent.MOUSE_WHEEL, System.currentTimeMillis(), 0, at.x, at.y,
            0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, notches);
        EventQueue.invokeAndWait(() -> c.dispatchEvent(e));
    }

    private static void key(int id, int code, char ch, int mods) throws Exception {
        final Canvas c = GameShell.canvas;
        final KeyEvent e = new KeyEvent(c, id, System.currentTimeMillis(), mods, id == KeyEvent.KEY_TYPED ? KeyEvent.VK_UNDEFINED : code, ch);
        EventQueue.invokeAndWait(() -> c.dispatchEvent(e));
    }

    private static void stroke(int code, char ch, int mods) throws Exception {
        key(KeyEvent.KEY_PRESSED, code, ch, mods);
        if (ch != KeyEvent.CHAR_UNDEFINED) {
            key(KeyEvent.KEY_TYPED, code, ch, mods);
        }
        Thread.sleep(25);
        key(KeyEvent.KEY_RELEASED, code, ch, mods);
        Thread.sleep(25);
    }

    /** The subset of System.Windows.Forms.SendKeys the tools\live scripts use: text, ~, {ENTER}, {BACKSPACE 40}, + ^ %. */
    private static void keys(String text) throws Exception {
        int mods = 0;
        for (int k = 0; k < text.length(); k++) {
            final char ch = text.charAt(k);
            if (ch == '+' || ch == '^' || ch == '%') {
                mods |= ch == '+' ? InputEvent.SHIFT_DOWN_MASK : ch == '^' ? InputEvent.CTRL_DOWN_MASK : InputEvent.ALT_DOWN_MASK;
                continue;
            }
            if (ch == '~') {
                stroke(KeyEvent.VK_ENTER, '\n', mods);
            } else if (ch == '{') {
                // "{}}" is a literal brace, so the closing brace is searched from the second character on
                final int end = text.indexOf('}', k + 2);
                if (end < 0) {
                    throw new IllegalArgumentException("unclosed { in keys");
                }
                final String[] token = text.substring(k + 1, end).split(" ");
                final int times = token.length > 1 ? Integer.parseInt(token[1]) : 1;
                for (int n = 0; n < times; n++) {
                    special(token[0], mods);
                }
                k = end;
            } else {
                typeChar(ch, mods);
            }
            mods = 0;
        }
    }

    private static void special(String name, int mods) throws Exception {
        switch (name.toUpperCase()) {
            case "ENTER":
                stroke(KeyEvent.VK_ENTER, '\n', mods);
                return;
            case "ESC":
            case "ESCAPE":
                stroke(KeyEvent.VK_ESCAPE, (char) 27, mods);
                return;
            case "TAB":
                stroke(KeyEvent.VK_TAB, '\t', mods);
                return;
            case "BACKSPACE":
            case "BS":
            case "BKSP":
                stroke(KeyEvent.VK_BACK_SPACE, '\b', mods);
                return;
            case "DELETE":
            case "DEL":
                stroke(KeyEvent.VK_DELETE, (char) 127, mods);
                return;
            case "UP":
                stroke(KeyEvent.VK_UP, KeyEvent.CHAR_UNDEFINED, mods);
                return;
            case "DOWN":
                stroke(KeyEvent.VK_DOWN, KeyEvent.CHAR_UNDEFINED, mods);
                return;
            case "LEFT":
                stroke(KeyEvent.VK_LEFT, KeyEvent.CHAR_UNDEFINED, mods);
                return;
            case "RIGHT":
                stroke(KeyEvent.VK_RIGHT, KeyEvent.CHAR_UNDEFINED, mods);
                return;
            case "HOME":
                stroke(KeyEvent.VK_HOME, KeyEvent.CHAR_UNDEFINED, mods);
                return;
            case "END":
                stroke(KeyEvent.VK_END, KeyEvent.CHAR_UNDEFINED, mods);
                return;
            case "PGUP":
                stroke(KeyEvent.VK_PAGE_UP, KeyEvent.CHAR_UNDEFINED, mods);
                return;
            case "PGDN":
                stroke(KeyEvent.VK_PAGE_DOWN, KeyEvent.CHAR_UNDEFINED, mods);
                return;
            default:
                if (name.length() == 1) {
                    typeChar(name.charAt(0), mods);
                    return;
                }
                if (name.toUpperCase().matches("F([1-9]|1[0-2])")) {
                    stroke(KeyEvent.VK_F1 + Integer.parseInt(name.substring(1)) - 1, KeyEvent.CHAR_UNDEFINED, mods);
                    return;
                }
                throw new IllegalArgumentException("unknown key {" + name + "}");
        }
    }

    private static final String SHIFTED = "~!@#$%^&*()_+{}|:\"<>?";

    private static void typeChar(char ch, int mods) throws Exception {
        int code = KeyEvent.getExtendedKeyCodeForChar(ch);
        if (Character.isUpperCase(ch) || SHIFTED.indexOf(ch) >= 0) {
            mods |= InputEvent.SHIFT_DOWN_MASK;
        }
        if (ch == ' ') {
            code = KeyEvent.VK_SPACE;
        }
        stroke(code, ch, mods);
    }

    /** The detail level waiting for the game thread (RspsTestDetail.process), or null. */
    public static String pendingDetail() {
        return detailRequest.get() == null ? null : detailWanted;
    }

    public static void detailDone(String answer) {
        final CompletableFuture<String> done = detailRequest.getAndSet(null);
        if (done != null) {
            done.complete(answer);
        }
    }

    /**
     * Called by client.mainredraw on the render thread just before the frame is flipped: hands a waiting screenshot request
     * the finished frame straight from the toolkit (also OpenGL), so nothing on top of the window ends up in it.
     */
    public static void beforeFlip() {
        final CompletableFuture<int[]> request = frameRequest;
        if (request == null || request.isDone() || (StretchedMode.active()
            && (StretchedMode.glOwnsFrame() || StretchedMode.d3dOwnsFrame()))) {
            return;
        }
        try {
            final Toolkit toolkit = Toolkit.active;
            final int w = StretchedMode.active() ? StretchedMode.realWidth() : GameShell.canvasWid;
            final int h = StretchedMode.active() ? StretchedMode.realHeight() : GameShell.canvasHei;
            frameWidth = w;
            frameHeight = h;
            presentedFrame = false;
            request.complete(toolkit.na(0, 0, w, h));
        } catch (Throwable t) {
            request.completeExceptionally(t);
        }
    }

    static boolean linearStretchForTest() {
        return linearStretchForTest;
    }

    /** Read the actual stretched Direct3D back buffer after placement, just before the swap. */
    public static void afterD3dPresent(Toolkit toolkit, int width, int height) {
        final CompletableFuture<int[]> request = frameRequest;
        if (request == null || request.isDone() || !StretchedMode.active()) {
            return;
        }
        try {
            int[] pixels = toolkit.na(0, 0, width, height);
            if (pixels == null) {
                throw new IllegalStateException("Direct3D back buffer readback failed");
            }
            frameWidth = width;
            frameHeight = height;
            presentedFrame = true;
            request.complete(pixels);
        } catch (RuntimeException | LinkageError error) {
            request.completeExceptionally(error);
        }
    }

    /** Read the scaled drawable before swapping, including the letterbox and the GPU's actual filter. */
    public static void afterGlPresent(int width, int height) {
        final CompletableFuture<int[]> request = frameRequest;
        if (request == null || request.isDone() || !StretchedMode.active() || !StretchedMode.glOwnsFrame()
            || width <= 0 || height <= 0) {
            return;
        }
        final int readFramebuffer = 0x8CA8;
        try {
            jaggl.OpenGL.glBindFramebufferEXT(readFramebuffer, 0);
            int[] pixels = new int[width * height];
            jaggl.OpenGL.glReadPixelsi(0, 0, width, height, jaggl.OpenGL.GL_BGRA,
                0x8367, pixels, 0); // GL_UNSIGNED_INT_8_8_8_8_REV
            int[] row = new int[width];
            for (int y = 0; y < height / 2; y++) {
                int bottom = (height - 1 - y) * width;
                System.arraycopy(pixels, y * width, row, 0, width);
                System.arraycopy(pixels, bottom, pixels, y * width, width);
                System.arraycopy(row, 0, pixels, bottom, width);
            }
            frameWidth = width;
            frameHeight = height;
            presentedFrame = true;
            request.complete(pixels);
        } catch (RuntimeException | LinkageError error) {
            request.completeExceptionally(error);
        } finally {
            jaggl.OpenGL.glBindFramebufferEXT(readFramebuffer, StretchedMode.glWindow());
        }
    }

    private static String shot(String path) throws Exception {
        if (path.isEmpty()) {
            throw new IllegalArgumentException("shot needs a png path");
        }
        final CompletableFuture<int[]> request = new CompletableFuture<>();
        frameRequest = request;
        final int[] pixels;
        try {
            pixels = request.get(5, TimeUnit.SECONDS);
        } finally {
            frameRequest = null;
        }
        final Canvas canvas = GameShell.canvas;
        final Window w = SwingUtilities.getWindowAncestor(canvas);
        final Insets in = w.getInsets();
        final int cw = w.getWidth() - in.left - in.right;
        final int ch = w.getHeight() - in.top - in.bottom;

        final BufferedImage frame = new BufferedImage(frameWidth, frameHeight, BufferedImage.TYPE_INT_RGB);
        frame.setRGB(0, 0, frameWidth, frameHeight, pixels, 0, frameWidth);

        // The whole client area, as the old screen capture took it: the window's Swing parts (78 Plugins sidebar) painted
        // by Swing, the game frame drawn over the canvas at the canvas's size (stretched like on screen).
        final BufferedImage image = new BufferedImage(Math.max(1, cw), Math.max(1, ch), BufferedImage.TYPE_INT_RGB);
        final Graphics2D g = image.createGraphics();
        EventQueue.invokeAndWait(() -> {
            g.translate(-in.left, -in.top);
            w.printAll(g);
            g.translate(in.left, in.top);
        });
        final Point o = canvasOffset(canvas);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, StretchedMode.fast()
            ? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR : RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        if (presentedFrame) {
            g.drawImage(frame, o.x, o.y, null);
        } else if (StretchedMode.windowCanvas()) {
            // A2 round 8: the canvas fills the window; the game frame sits in its drawn rectangle, the rest is black.
            g.setColor(java.awt.Color.BLACK);
            g.fillRect(o.x, o.y, canvas.getWidth(), canvas.getHeight());
            g.drawImage(frame, o.x + StretchedMode.drawX(), o.y + StretchedMode.drawY(), StretchedMode.stretchedWidth(), StretchedMode.stretchedHeight(), null);
        } else {
            g.drawImage(frame, o.x, o.y, canvas.getWidth(), canvas.getHeight(), null);
        }
        g.dispose();

        final File out = new File(path);
        if (out.getParentFile() != null) {
            out.getParentFile().mkdirs();
        }
        ImageIO.write(image, "png", out);
        return "ok " + out.getAbsolutePath() + " " + image.getWidth() + "x" + image.getHeight();
    }
}
