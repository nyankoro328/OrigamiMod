package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.OrigamiMod;
import com.nyankoro.origamimod.origami.FoldSearch;
import com.nyankoro.origamimod.origami.LayerGroups;
import com.nyankoro.origamimod.origami.OrigamiAppearance;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.List;

final class FoldCompareScreen extends Screen {
    private static final int TOP = 32;
    private static final int BATCH = 32;
    private record Dot(int group, int side, int x, int y) {}
    private final OrigamiSettingsScreen parent;
    private final FoldVariants variants;
    private final byte[] data;
    private final boolean strict;
    private final OrigamiAppearance appearance;
    private final int angle;
    private final List<Dot> dots = new ArrayList<>();
    private LayerGroups groups;
    private FoldSearch.Solution preview;
    private int[] selected;
    private int last = -1;
    private Dot preferred;
    private final java.util.ArrayDeque<int[]> history = new java.util.ArrayDeque<>();
    private int w, h;
    private double zoom = 1, panX, panY;
    private int dragging = -1;
    private List<OrigamiPreviewRasterizer.Span> front, back;
    private OrigamiPreviewRasterizer.TransformContext projection, rearProjection;
    private Button scan;
    private Thread worker;
    private int visibleGroups;
    private boolean initialized, failed, hideDots;

    private static Component tr(String key, Object... args) {
        return Component.translatable("gui.origamimod.compare." + key, args);
    }

    FoldCompareScreen(OrigamiSettingsScreen parent, FoldVariants variants, byte[] data,
                      boolean strict, OrigamiAppearance appearance, int angle) {
        super(tr("title"));
        this.parent = parent;
        this.variants = variants;
        groups = variants.groups();
        selected = variants.selection();
        preview = variants.applied();
        this.data = data;
        this.strict = strict;
        this.appearance = appearance;
        this.angle = angle;
    }

    @Override
    protected void init() {
        w = width/2 - 10;
        h = height - TOP - 58;
        dragging = -1;
        int step = Math.min(85, (width-10)/5);
        int x = (width - step*5)/2;
        int y = height - 25;
        scan = addRenderableWidget(Button.builder(tr("more"), b -> {
            if (worker != null) stop();
            else start();
        }).pos(x,y).size(step-3,20).build());
        addRenderableWidget(Button.builder(tr("markers"), b -> hideDots = !hideDots)
                .pos(x+step,y).size(step-3,20).build());
        addRenderableWidget(Button.builder(tr("reset"), b -> {
            zoom = 1;
            panX = panY = 0;
            rebuild();
        }).pos(x+2*step,y).size(step-3,20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose())
                .pos(x+3*step,y).size(step-3,20).build());
        addRenderableWidget(Button.builder(tr("apply"), b -> {
            parent.choose(selected,preview);
            onClose();
        }).pos(x+4*step,y).size(step-3,20).build());
        rebuild();
        if (!initialized && groups == null) start();
        initialized = true;
        updateButton();
    }

    private void updateButton() {
        scan.active = worker != null || groups == null || groups.more();
        scan.setMessage(tr(worker != null ? "stop" : scan.active ? "more" : limited() ? "limit" : "done"));
    }

    private boolean limited() {
        if (groups != null) for (int i=0; i<groups.size(); i++) if (groups.limited(i)) return true;
        return false;
    }

    private void start() {
        failed = false;
        LayerGroups current = groups;
        worker = Thread.ofVirtual().name("origami-comparison").start(() -> {
            var task = Thread.currentThread();
            try {
                var model = current == null ? DrawingFoldScreen.SEARCH.groups(data, strict) : current;
                if (current == null) screenExecutor.execute(() -> {
                    if (worker != task) return;
                    groups = model;
                    variants.attach(model);
                    selected = variants.selection();
                });
                // 各成分に順に計算時間を割り当て、巨大な成分があっても他を先に表示できる。
                int[] target = new int[model.size()];
                for (int i=0; i<model.size(); i++) target[i] = model.count(i) + BATCH;
                for (int round=0; round<64; round++) {
                    boolean work = false;
                    for (int i=0; i<model.size(); i++) {
                        if (model.complete(i) || model.limited(i) || model.count(i) >= target[i]) continue;
                        work = true;
                        model.advance(i,target[i]);
                    }
                    if (!work) break;
                }
                screenExecutor.execute(() -> {
                    if (worker != task) return;
                    worker = null;
                    locate();
                    updateButton();
                });
            } catch (Exception e) {
                screenExecutor.execute(() -> {
                    if (worker != task) return;
                    failed = true;
                    worker = null;
                    updateButton();
                    OrigamiMod.LOGGER.error("Fold group analysis failed", e);
                });
            }
        });
        updateButton();
    }

    @Override
    public void tick() {
        super.tick();
        if (groups != null) {
            int found = 0;
            for (int i=0; i<groups.size(); i++) if (groups.count(i)>1) found++;
            if (found != visibleGroups) locate();
        }
    }

    private void stop() {
        if (worker != null) worker.interrupt();
        worker = null;
        updateButton();
    }

    @Override public void removed() { stop(); }
    @Override public void onClose() { minecraft.gui.setScreen(parent); }

    private int left(int side) { return 7 + side*(w+6); }

    private int sideAt(double x, double y) {
        if (y < TOP || y >= TOP+h) return -1;
        for (int side = 0; side < 2; side++)
            if (x >= left(side) && x < left(side)+w) return side;
        return -1;
    }

    private void rebuild() {
        var pair = preview;
        projection = OrigamiPreviewRasterizer.projection(pair.front(), w,h,zoom,angle,panX,panY);
        front = OrigamiPreviewRasterizer.render(pair.front(), appearance, projection);
        // 裏は左右反転後の画面で設定角度を適用。移動量も同じ紙上の位置に合わせる。
        double radians = Math.toRadians(-2.0*angle);
        rearProjection = OrigamiPreviewRasterizer.projection(pair.back(), w,h,zoom,-angle,
                panX*Math.cos(radians)-panY*Math.sin(radians),panX*Math.sin(radians)+panY*Math.cos(radians));
        back = OrigamiPreviewRasterizer.render(pair.back(), appearance, rearProjection);
        locate();
    }

    private void locate() {
        preferred = null;
        dots.clear();
        visibleGroups = 0;
        if (groups == null) return;
        for (int i=0; i<groups.size(); i++) {
            if (groups.count(i) < 2) continue;
            visibleGroups++;
            for (int side=0; side<2; side++) {
                var p = OrigamiPreviewRasterizer.project(groups.marker(i), side == 0 ? projection : rearProjection);
                int x = left(side) + (int)Math.round(side == 0 ? p.x() : w-p.x());
                int y = TOP + (int)Math.round(p.y());
                if (sideAt(x,y) == side) dots.add(new Dot(i,side,x,y));
            }
        }
    }

    private boolean show(int[] selection) {
        try {
            preview = groups.render(selection);
            selected = selection;
            rebuild();
            return true;
        } catch (Exception e) {
            failed = true;
            OrigamiMod.LOGGER.error("Cannot display layer selection", e);
            return false;
        }
    }

    private Dot hit(double x, double y) {
        if (hideDots) return null;
        int side = sideAt(x,y);
        Dot nearest = null;
        double distance = Double.POSITIVE_INFINITY;
        for (var dot : dots) {
            if (dot.side != side) continue;
            double d = Math.hypot(dot.x-x,dot.y-y);
            if (d > radius(dot)+1) continue;
            if (dot == preferred) return dot;
            if (d < distance) {
                nearest = dot;
                distance = d;
            }
        }
        return nearest;
    }

    private int radius(Dot dot) {
        return Math.max(7,font.width(Integer.toString(dot.group+1))/2+3);
    }

    // 同じ座標に複数の独立グループがある場合も、位置をずらさず選べるようにする。
    private Dot overlapping(Dot current, double x, double y) {
        if (current == null) return null;
        int start = dots.indexOf(current);
        for (int i=1; i<dots.size(); i++) {
            var dot = dots.get((start+i)%dots.size());
            if (dot.side == current.side && Math.hypot(dot.x-x,dot.y-y) <= radius(dot)+1) return dot;
        }
        return null;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        int side = sideAt(event.x(),event.y());
        if (side >= 0 && event.button() == 1) {
            preferred = overlapping(hit(event.x(),event.y()),event.x(),event.y());
            return true;
        }
        if (side >= 0 && (event.button() == 0 || event.button() == 2)) {
            var dot = hit(event.x(),event.y());
            if (dot != null && event.button() == 0) {
                int[] old = selected;
                int[] next = selected.clone();
                next[dot.group] = (next[dot.group]+1) % groups.count(dot.group);
                if (show(next)) {
                    if (history.size() >= 100) history.removeLast();
                    history.push(old);
                    last = dot.group;
                    for (var candidate : dots) if (candidate.equals(dot)) preferred = candidate;
                }
            } else dragging = side;
            return true;
        }
        return super.mouseClicked(event,twice);
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if (event.hasControlDown() && event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_Z && !history.isEmpty()) {
            if (show(history.peek())) history.pop();
            last = -1;
            return true;
        }
        return super.keyPressed(event);
    }

    private void shift(int side, double x, double y) {
        if (side == 0) {
            panX += x;
            panY += y;
        } else {
            double r = Math.toRadians(2.0*angle);
            panX += -x*Math.cos(r)-y*Math.sin(r);
            panY += -x*Math.sin(r)+y*Math.cos(r);
        }
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragging = -1;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging < 0) return super.mouseDragged(event,dx,dy);
        shift(dragging, dx, dy);
        rebuild();
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        int side = sideAt(x,y);
        if (side < 0) return super.mouseScrolled(x,y,sx,sy);
        double next = Math.clamp(zoom*Math.pow(1.25,sy),0.5,32);
        double ratio = next/zoom;
        panX *= ratio;
        panY *= ratio;
        shift(side, (x-left(side)-w/2.0)*(1-ratio), (y-TOP-h/2.0)*(1-ratio));
        zoom = next;
        rebuild();
        return true;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float tick) {
        super.extractBackground(g,mx,my,tick);
        var hover = hit(mx,my);
        int finished = 0;
        if (groups != null) for (int i=0; i<groups.size(); i++) if (groups.complete(i)) finished++;
        Component status = groups == null ? tr("preparing") : tr("status",finished,groups.size(),Math.round(zoom*100));
        int focused = hover == null ? last : hover.group;
        if (hover != null) status = tr("choice",focused+1,selected[focused]+1,
                groups.count(focused)+(groups.complete(focused) ? "" : "+"),Math.round(zoom*100));
        g.centeredText(font,status,width/2,5,0xFFFFFFFF);
        for (int side = 0; side < 2; side++) {
            int x = left(side);
            g.centeredText(font,tr(side == 0 ? "front" : "back"),x+w/2,19,0xFFFFFFFF);
            g.enableScissor(x,TOP,x+w,TOP+h);
            g.fill(x,TOP,x+w,TOP+h,0xFFF4F4F4);
            for (var span : side == 0 ? front : back) {
                int a = side == 0 ? span.xStart() : w-1-span.xEnd();
                int b = side == 0 ? span.xEnd()+1 : w-span.xStart();
                g.fill(x+a,TOP+span.y(),x+b,TOP+span.y()+1,span.color());
            }
            if (!hideDots) for (int pass=0; pass<2; pass++) for (var dot : dots) {
                if ((focused == dot.group) != (pass == 1)) continue;
                if (dot.side != side) continue;
                String number = Integer.toString(dot.group+1);
                int radius = radius(dot);
                int color = focused == dot.group ? 0xEE008054 : 0xC0187447;
                for (int i = -radius; i <= radius; i++) {
                    int k = (int)Math.sqrt(radius*radius-i*i);
                    g.fill(dot.x-k,dot.y+i,dot.x+k+1,dot.y+i+1,color);
                }
                g.centeredText(font,Component.literal(number),dot.x,dot.y-4,0xFFFFFFFF);
            }
            g.disableScissor();
        }
        g.centeredText(font,tr(failed ? "error" : overlapping(hover,mx,my) != null ? "overlap" : worker != null ? "busy" : limited() ? "capped" : visibleGroups == 0
                ? "same" : hideDots ? "hidden" : "hint"),width/2,height-53,failed ? 0xFFFF9999 : 0xFFFFFFFF);
        g.centeredText(font,tr("tools"),width/2,height-40,0xFFCCCCCC);
    }
}
