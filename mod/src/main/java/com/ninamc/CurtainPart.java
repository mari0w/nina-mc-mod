package com.ninamc;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

final class CurtainPart extends BlockEntity {
    private Curtain.Layout layout;

    CurtainPart(BlockPos pos, BlockState state) {
        super(Curtain.PART_TYPE, pos, state);
    }

    Curtain.Layout layout() {
        return layout;
    }

    void setLayout(Curtain.Layout updated) {
        if (!updated.equals(layout)) {
            layout = updated;
            setChanged();
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (layout != null) {
            output.store("anchor", BlockPos.CODEC, layout.anchor());
            output.putInt("width", layout.width());
            output.putInt("height", layout.height());
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        layout = input.read("anchor", BlockPos.CODEC).map(anchor -> new Curtain.Layout(anchor,
            Curtain.savedSize(input.getIntOr("width", Curtain.DEFAULT_SIZE)),
            Curtain.savedSize(input.getIntOr("height", Curtain.DEFAULT_SIZE)))).orElse(null);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState oldState) {
        if (level instanceof ServerLevel server && layout != null) {
            Curtain.removeOtherParts(server, layout, pos, oldState);
        }
    }
}
