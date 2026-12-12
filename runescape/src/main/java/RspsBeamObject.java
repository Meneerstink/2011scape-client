import com.jagex.Entity;
import com.jagex.PickableEntity;
import com.jagex.game.Animator;
import com.jagex.graphics.BoundingCylinder;
import com.jagex.graphics.Matrix;
import com.jagex.graphics.Mesh;
import com.jagex.graphics.Model;
import com.jagex.graphics.Toolkit;
import com.jagex.game.runetek6.config.spotanimationtype.SpotAnimationTypeList;

/**
 * SPELER-20261212-5: one animated model of a loot beam in the scene (RuneLite's RuneLiteObject + AnimationController, with the recipe
 * extras of Loot Beams Deluxe's DeluxeBeam: playback speed, unsmoothed frames and a resize after the pose). It takes no clicks, blocks
 * nothing and plays no frame sounds. {@link RspsDeluxeBeam} decides when it shows and what happens at the end of its animation.
 */
final class RspsBeamObject extends PositionEntity {

    /** A sequence whose frames are set from outside; the base class only poses the model. Silent: newFrame does nothing. */
    private static final class Frames extends Animator {
        Frames() {
            super(false);
        }
    }

    /** RuneLite AnimationController: one pass over the sequence; {@link #finished} is true when a tick ran past the last frame. */
    static final class Clip {
        private final Frames frames = new Frames();
        private final RspsBeamRecipe recipe;
        private int elapsed;
        private int leftover;
        int frame;

        Clip(RspsBeamRecipe recipe, int sequence) {
            this.recipe = recipe;
            if (sequence >= 0) {
                this.frames.update(0, sequence);
            }
        }

        int count() {
            return this.frames.animation == null ? 0 : this.frames.animation.frames.length;
        }

        int[] durations() {
            return this.frames.animation == null ? null : this.frames.animation.frameDurations;
        }

        int frameAt(int percent) {
            return this.count() * percent / 100;
        }

        void seek(int percent) {
            if (percent > 0 && this.count() > 0) {
                this.setFrame(this.count() * percent / 100 % this.count());
            }
        }

        void setFrame(int frame) {
            this.frame = frame;
            this.sync();
        }

        /** Advances [ticks] client ticks; true when the last frame is over (the caller loops, hands over or stops). */
        boolean tick(int ticks) {
            int[] durations = this.durations();
            if (durations == null) {
                return false;
            }
            int scaled = ticks * this.recipe.speedPercent + this.leftover;
            this.leftover = scaled % 100;
            this.elapsed += scaled / 100;
            boolean over = false;
            while (this.elapsed > durations[this.frame]) {
                this.elapsed -= durations[this.frame];
                if (this.frame + 1 >= durations.length) {
                    over = true;
                    break;
                }
                this.frame++;
            }
            this.sync();
            return over;
        }

        private void sync() {
            if (this.frames.animation == null) {
                return;
            }
            boolean changed = this.frames.currentFrame != this.frame;
            this.frames.currentFrame = this.frame;
            this.frames.frameOffset = Math.min(this.elapsed, this.frames.animation.frameDurations[this.frame]);
            // Snap frames play unsmoothed: no next frame to tween towards.
            int next = this.frame + 1 < this.count() && !this.recipe.isSnapFrame(this.frame) ? this.frame + 1 : -1;
            if (changed || this.frames.nextFrame != next) {
                this.frames.nextFrame = next;
                this.frames.resetSequences();
            }
        }
    }

    private final RspsBeamRecipe recipe;
    private final int primary;
    private final int secondary;
    boolean active;
    Clip clip;

    private Model base;
    private Toolkit baseToolkit;
    private boolean transparent = true;
    private int minY;
    private int sphereRadius;

    RspsBeamObject(RspsBeamRecipe recipe, int primary, int secondary, int level, int virtualLevel, int tileX, int tileZ) {
        super(level, virtualLevel, (tileX << 9) + 256, Static102.averageHeight(level, (tileX << 9) + 256, (tileZ << 9) + 256), (tileZ << 9) + 256,
            tileX, tileX, tileZ, tileZ, false, (byte) 0);
        this.recipe = recipe;
        this.primary = primary;
        this.secondary = secondary;
    }

    /** The posed model, or null while the mesh or a frame is still on its way (a rest pose would show for a moment). */
    private Model model(Toolkit toolkit, int functionMask) {
        if (this.clip == null || !this.clip.frames.method9111()) {
            return null;
        }
        int mask = functionMask | this.clip.frames.functionMask();
        if (this.recipe.resize != 128) {
            mask |= 0x7;
        }
        if (this.base == null || this.baseToolkit != toolkit || toolkit.compareFunctionMasks(this.base.ua(), mask) != 0) {
            int baseMask = this.base != null && this.baseToolkit == toolkit ? toolkit.combineFunctionMasks(mask, this.base.ua()) : mask;
            Mesh mesh = this.recipe.mesh(this.primary, this.secondary);
            if (mesh == null) {
                return null;
            }
            this.base = toolkit.createModel(mesh, baseMask, SpotAnimationTypeList.instance.featureMask,
                RspsBeamRecipe.DEFAULT_AMBIENT + this.recipe.ambientAdd, RspsBeamRecipe.DEFAULT_CONTRAST + this.recipe.contrastAdd);
            this.base.s(baseMask);
            // The same translucent draw order as imported OSRS spell effects (SpotAnimationType opcode 242).
            this.base.rspsKeep667AlphaOrder = true;
            this.base.rspsOsrsSpotAlphaOrder = true;
            this.baseToolkit = toolkit;
        }
        Model posed = this.base.copy((byte) 2, mask, true);
        this.clip.frames.animate(posed, 0);
        if (this.recipe.resize != 128) {
            posed.O(this.recipe.resize, this.recipe.resize, this.recipe.resize);
        }
        posed.s(functionMask);
        return posed;
    }

    @Override
    public PickableEntity render(Toolkit toolkit) {
        Model model = this.model(toolkit, 0x800);
        if (model == null) {
            return null;
        }
        Matrix matrix = toolkit.scratchMatrix();
        matrix.applyTranslation(super.x, super.y, super.z);
        PickableEntity entity = Static642.method8441(false, 1);
        if (OrthoMode.enabled) {
            model.renderOrtho(matrix, entity.pickingCylinders[0], OrthoMode.renderZoom, 0);
        } else {
            model.render(matrix, entity.pickingCylinders[0], 0);
        }
        this.transparent = model.F();
        this.minY = model.fa();
        this.sphereRadius = model.ma();
        return entity;
    }

    @Override
    public void method9289(Toolkit toolkit, int arg1) {
    }

    @Override
    public boolean method9290(int arg0) {
        return false;
    }

    @Override
    public void stopSharingLight(int arg0) {
        throw new IllegalStateException();
    }

    @Override
    public void shareLight(int arg0, boolean arg1, Toolkit arg2, int arg3, byte arg4, int arg5, Entity arg6) {
        throw new IllegalStateException();
    }

    @Override
    public int getMinY(int arg0) {
        return this.minY;
    }

    @Override
    public int getSphereRadius(byte arg0) {
        return this.sphereRadius;
    }

    @Override
    public boolean isTransparent(int arg0) {
        return this.transparent;
    }

    @Override
    public boolean picked(int x, int y, boolean arg2, Toolkit toolkit) {
        return false;
    }

    @Override
    public BoundingCylinder getCylinder(Toolkit toolkit, int arg1) {
        return null;
    }

    @Override
    public boolean isStationary() {
        return false;
    }
}
