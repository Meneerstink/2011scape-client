import java.util.ArrayList;
import java.util.List;

/**
 * SPELER-20261212-5: one effect on a tile, built from a {@link RspsBeamRecipe} plus the two user colours. Port of Loot Beams Deluxe's
 * DeluxeBeam (BSD-2, copyright notice in RspsBeamRecipe): a second copy half a cycle behind, passes that overlap, a skipped dead
 * stretch, and one-shot effects that report when they are over. Runs on client ticks ({@link #tick}).
 */
final class RspsDeluxeBeam {

    /** "When [clip] reaches [frame], do [action]" - the donor polls for this every client tick too. */
    private static final class Watch {
        final RspsBeamObject.Clip clip;
        final int frame;
        final Runnable action;

        Watch(RspsBeamObject.Clip clip, int frame, Runnable action) {
            this.clip = clip;
            this.frame = frame;
            this.action = action;
        }
    }

    final RspsBeamRecipe recipe;
    final int primary;
    final int secondary;
    final int level;
    final int tileX;
    final int tileZ;
    private final int sequence;
    private final RspsBeamObject main;
    /** Second copy, only for a half-cycle overlay or overlapping passes. */
    private RspsBeamObject overlay;
    private final List<Watch> watches = new ArrayList<Watch>();
    private boolean started;
    /** A one-shot effect that has played (the fanfare is over). */
    boolean finished;

    RspsDeluxeBeam(RspsBeamRecipe recipe, int primary, int secondary, int level, int tileX, int tileZ) {
        this.recipe = recipe;
        this.primary = primary & 0xFFFFFF;
        this.secondary = secondary & 0xFFFFFF;
        this.level = level;
        this.tileX = tileX;
        this.tileZ = tileZ;
        this.sequence = recipe.sequence();
        this.main = this.copy();
    }

    private RspsBeamObject copy() {
        int virtualLevel = this.level < 3 && Static441.isBridgeAt(this.tileZ, this.tileX) ? this.level + 1 : this.level;
        return new RspsBeamObject(this.recipe, this.primary, this.secondary, this.level, virtualLevel, this.tileX, this.tileZ);
    }

    boolean same(RspsBeamRecipe recipe, int primary, int secondary) {
        return this.recipe == recipe && this.primary == (primary & 0xFFFFFF) && this.secondary == (secondary & 0xFFFFFF);
    }

    private void start() {
        this.started = true;
        RspsBeamObject.Clip clip = new RspsBeamObject.Clip(this.recipe, this.sequence);
        boolean overlapping = this.recipe.loopOverlapMs > 0;
        clip.seek(this.recipe.startPercent);
        this.armSkip(clip);
        if (!this.recipe.loop && this.recipe.endPercent < 100) {
            this.watches.add(new Watch(clip, clip.frameAt(this.recipe.endPercent), new Runnable() {
                @Override
                public void run() {
                    RspsDeluxeBeam.this.finished = true;
                }
            }));
        }
        this.main.clip = clip;
        this.main.active = true;
        if (overlapping) {
            // Sits hidden until the main copy hands over to it.
            this.overlay = this.copy();
            this.handOverNearEnd(clip, this.overlay, this.main);
        } else if (this.recipe.halfCycleOverlay) {
            this.overlay = this.copy();
            RspsBeamObject.Clip behind = new RspsBeamObject.Clip(this.recipe, this.sequence);
            behind.seek(this.recipe.startPercent + 50);
            this.armSkip(behind);
            this.overlay.clip = behind;
            this.overlay.active = true;
        }
    }

    private void armSkip(final RspsBeamObject.Clip clip) {
        if (this.recipe.skipToPercent <= 0) {
            return;
        }
        final int skipTo = clip.frameAt(this.recipe.skipToPercent);
        this.watches.add(new Watch(clip, clip.frameAt(this.recipe.skipFromPercent), new Runnable() {
            @Override
            public void run() {
                if (clip.frame < skipTo) {
                    clip.setFrame(skipTo);
                }
            }
        }));
    }

    private void startPass(RspsBeamObject copy, RspsBeamObject other) {
        RspsBeamObject.Clip clip = new RspsBeamObject.Clip(this.recipe, this.sequence);
        clip.seek(this.recipe.loopPercent);
        this.armSkip(clip);
        copy.clip = clip;
        copy.active = true;
        this.handOverNearEnd(clip, other, copy);
    }

    private void handOverNearEnd(RspsBeamObject.Clip clip, final RspsBeamObject next, final RspsBeamObject current) {
        int[] durations = clip.durations();
        if (durations == null) {
            return;
        }
        // The last frame that still has loopOverlapMs of animation left from its start.
        int handoff = 0;
        int remaining = 0;
        for (int frame = durations.length - 1; frame > 0; frame--) {
            remaining += durations[frame] * 20 * 100 / this.recipe.speedPercent;
            if (remaining >= this.recipe.loopOverlapMs) {
                handoff = frame;
                break;
            }
        }
        this.watches.add(new Watch(clip, handoff, new Runnable() {
            @Override
            public void run() {
                RspsDeluxeBeam.this.startPass(next, current);
            }
        }));
    }

    /** [ticks] client ticks since the last frame; afterwards {@link #objects} are the models to put in the scene. */
    void tick(int ticks) {
        if (!this.started) {
            if (this.sequence < 0) {
                this.finished = true;
                return;
            }
            this.start();
        } else {
            this.advance(this.main, ticks);
            this.advance(this.overlay, ticks);
        }
        for (int i = 0; i < this.watches.size(); i++) {
            Watch watch = this.watches.get(i);
            if (watch.clip.frame >= watch.frame) {
                this.watches.remove(i--);
                watch.action.run();
            } else if (watch.clip != this.main.clip && (this.overlay == null || watch.clip != this.overlay.clip)) {
                this.watches.remove(i--);
            }
        }
    }

    private void advance(RspsBeamObject object, int ticks) {
        if (object == null || !object.active || object.clip == null || !object.clip.tick(ticks)) {
            return;
        }
        if (this.recipe.loopOverlapMs > 0) {
            object.active = false;
        } else if (this.recipe.loop) {
            object.clip.setFrame(0);
            object.clip.seek(this.recipe.loopPercent);
            this.armSkip(object.clip);
        } else {
            this.finished = true;
            object.active = false;
        }
    }

    RspsBeamObject[] objects() {
        return this.overlay == null ? new RspsBeamObject[]{this.main} : new RspsBeamObject[]{this.main, this.overlay};
    }
}
