package com.nyankoro.origamimod;

import com.nyankoro.origamimod.origami.OrigamiVisualAssetId;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import java.util.UUID;

public final class ProjectorEntity extends BlockEntity {
    // Mode 0 = pattern, 1 = folded, 2..9 = finished photos in archive order.
    public record Projection(UUID work, String asset, int mode, int angle, boolean back) {
        public boolean valid() {
            return OrigamiVisualAssetId.isValidFormat(asset) && mode >= 0 && mode <= 9
                    && angle >= 0 && angle < 360;
        }
    }
    private Projection projection;
    public record Style(int percent, int heightSteps, boolean scan, boolean beam, boolean tint) {
        public static final Style DEFAULT = new Style(100, 6, true, true, true);
        public boolean valid() {
            return percent >= 25 && percent <= 300 && heightSteps >= 0 && heightSteps <= 64;
        }
        public float halfSize() { return .9f * percent / 100f; }
        public float center() { return .375f + heightSteps / 16f + halfSize(); }
    }
    private Style style = Style.DEFAULT;
    public Style style() { return style; }
    public void adjust(Style next) {
        if (!next.valid() || style.equals(next)) return;
        style = next;
        sync();
        if (projection != null) play(SoundEvents.BEACON_POWER_SELECT);
    }
    public ProjectorEntity(BlockPos pos, BlockState state) {
        super(OrigamiMod.PROJECTOR_ENTITY.get(), pos, state);
    }
    public Projection projection() { return projection; }
    public void display(Projection next) {
        if (java.util.Objects.equals(projection, next)) return;
        SoundEvent sound = next == null ? SoundEvents.BEACON_DEACTIVATE
                : projection == null ? SoundEvents.BEACON_ACTIVATE : SoundEvents.BEACON_POWER_SELECT;
        projection = next;
        sync();
        play(sound);
    }
    private void play(SoundEvent sound) {
        if (level != null && !level.isClientSide())
            level.playSound(null, worldPosition, sound, SoundSource.BLOCKS, .55f, 1f);
    }
    private void sync() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }
    @Override protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putInt("percent", style.percent());
        out.putInt("height_steps", style.heightSteps());
        out.putBoolean("scan", style.scan());
        out.putBoolean("beam", style.beam());
        out.putBoolean("tint", style.tint());
        if (projection == null) {
            // An empty update tag may be skipped by the client.
            out.putString("work", "");
            return;
        }
        out.putString("work", projection.work().toString());
        out.putString("asset", projection.asset());
        out.putInt("mode", projection.mode());
        out.putInt("angle", projection.angle());
        out.putBoolean("back", projection.back());
    }
    @Override protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        var saved = new Style(in.getIntOr("percent", 100), in.getIntOr("height_steps", 6),
                in.getBooleanOr("scan", true), in.getBooleanOr("beam", true), in.getBooleanOr("tint", true));
        style = saved.valid() ? saved : Style.DEFAULT;
        projection = null;
        String id = in.getStringOr("work", "");
        if (id.isEmpty()) return;
        try {
            var next = new Projection(UUID.fromString(id), in.getStringOr("asset", ""),
                    in.getIntOr("mode", 0), in.getIntOr("angle", 0), in.getBooleanOr("back", false));
            if (next.valid()) projection = next;
        } catch (IllegalArgumentException ignored) { /* damaged work ID: leave off */ }
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
