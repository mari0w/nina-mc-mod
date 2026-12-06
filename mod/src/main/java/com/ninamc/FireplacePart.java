package com.ninamc;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

final class FireplacePart extends BlockEntity {
    private Fireplace.Layout layout;

    FireplacePart(BlockPos pos, BlockState state) {
        super(Fireplace.PART_TYPE, pos, state);
    }

    Fireplace.Layout layout() {
        return layout;
    }

    void setLayout(Fireplace.Layout updated) {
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
        layout = input.read("anchor", BlockPos.CODEC).map(anchor -> Fireplace.sized(anchor,
            input.getIntOr("width", Fireplace.DEFAULT_WIDTH),
            input.getIntOr("height", Fireplace.DEFAULT_HEIGHT))).orElse(null);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState oldState) {
        if (level instanceof ServerLevel server && layout != null) {
            Fireplace.removeOtherParts(server, layout, pos, oldState);
        }
    }
}
