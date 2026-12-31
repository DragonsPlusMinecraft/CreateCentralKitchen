/*
 * Copyright (C) 2025  DragonsPlus
 * SPDX-License-Identifier: LGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package plus.dragons.createcentralkitchen.integration.farmersdelight.mechanicalArm;

import com.simibubi.create.content.kinetics.mechanicalArm.ArmBlockEntity;
import com.simibubi.create.content.kinetics.mechanicalArm.ArmInteractionPoint;
import com.simibubi.create.content.kinetics.mechanicalArm.ArmInteractionPointType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import plus.dragons.createcentralkitchen.common.mechanicalarm.StatefulBlockArmInteractionPoint;
import plus.dragons.createcentralkitchen.integration.farmersdelight.registry.FDArmInteractionPointTypes;
import vectorwing.farmersdelight.common.block.FeastBlock;
import vectorwing.farmersdelight.common.block.PieBlock;
import vectorwing.farmersdelight.common.registry.ModSounds;

public class PortionableFoodArmInteractionPoint extends StatefulBlockArmInteractionPoint {
    public PortionableFoodArmInteractionPoint(ArmInteractionPointType type, Level level, BlockPos pos, BlockState state) {
        super(type, level, pos, state);
    }

    @Override
    protected ItemStack simulatePartialInsertion(ArmBlockEntity arm, BlockState state, ItemStack stack) {
        if (!stack.is(state.getBlock().asItem()))
            return stack;
        var single = stack.copyWithCount(1);
        if (planInsertion(state, single) == null || (arm != null && hasLaterExchange(arm, single)))
            return stack;
        // Returning a serving here would tell Create it can pick up the entire supply stack.
        return stack.copyWithCount(stack.getCount() - 1);
    }

    private boolean hasLaterExchange(ArmBlockEntity arm, ItemStack single) {
        // Create sums capacity across outputs. Only the last eligible point should count the replacement
        // during pickup. Once the arm holds one item, Create is free to choose any matching destination.
        var data = new CompoundTag();
        arm.writeInteractionPoints(data);
        var points = data.getList("InteractionPoints", Tag.TAG_COMPOUND);
        var foodType = FDArmInteractionPointTypes.PORTIONABLE_FOOD.getId().toString();
        for (int i = points.size() - 1; i >= 0; i--) {
            var entry = points.getCompound(i);
            if (!foodType.equals(entry.getString("Type")))
                continue;
            var point = ArmInteractionPoint.deserialize(entry, level, arm.getBlockPos());
            if (!(point instanceof PortionableFoodArmInteractionPoint food) || food.getMode() != Mode.DEPOSIT)
                continue;
            if (food.pos.equals(pos))
                break;
            if (food.planInsertion(level.getBlockState(food.pos), single) != null)
                return true;
        }
        return false;
    }

    @Override
    protected @Nullable Insertion planInsertion(BlockState state, ItemStack stack) {
        if (stack.getCount() != 1 || !(stack.getItem() instanceof BlockItem blockItem) || blockItem.getBlock() != state.getBlock())
            return null;
        if (state.getBlock() instanceof FeastBlock feast) {
            var servings = feast.getServingsProperty();
            if (!state.hasProperty(servings) || state.getValue(servings) != 1)
                return null;
            var replacement = copySharedProperties(state, feast.defaultBlockState(), servings);
            if (!replacement.canSurvive(level, pos))
                return null;
            return insertion(feast.getServingItem(state).copy(), replacement, ModSounds.BLOCK_FOOD_TAKE_PORTION.get());
        }
        if (state.getBlock() instanceof PieBlock pie) {
            if (!state.hasProperty(PieBlock.BITES) || state.getValue(PieBlock.BITES) != pie.getMaxBites() - 1)
                return null;
            var replacement = copySharedProperties(state, pie.defaultBlockState(), PieBlock.BITES);
            if (!replacement.canSurvive(level, pos))
                return null;
            return insertion(pie.getPieSliceItem().copy(), replacement, ModSounds.BLOCK_FOOD_SLICE.get());
        }
        return null;
    }

    @Override
    protected @Nullable Extraction planExtraction(BlockState state) {
        if (state.getBlock() instanceof FeastBlock feast) {
            var servings = feast.getServingsProperty();
            if (!state.hasProperty(servings) || state.getValue(servings) <= 1)
                return null;
            return extraction(
                    feast.getServingItem(state).copy(),
                    state.setValue(servings, state.getValue(servings) - 1),
                    ModSounds.BLOCK_FOOD_TAKE_PORTION.get());
        }
        if (state.getBlock() instanceof PieBlock pie) {
            if (!state.hasProperty(PieBlock.BITES) || state.getValue(PieBlock.BITES) >= pie.getMaxBites() - 1)
                return null;
            return extraction(
                    pie.getPieSliceItem().copy(),
                    state.setValue(PieBlock.BITES, state.getValue(PieBlock.BITES) + 1),
                    ModSounds.BLOCK_FOOD_SLICE.get());
        }
        return null;
    }

    public static class Type extends ArmInteractionPointType {
        @Override
        public boolean canCreatePoint(Level level, BlockPos pos, BlockState state) {
            return state.getBlock() instanceof FeastBlock || state.getBlock() instanceof PieBlock;
        }

        @Nullable
        @Override
        public ArmInteractionPoint createPoint(Level level, BlockPos pos, BlockState state) {
            return new PortionableFoodArmInteractionPoint(this, level, pos, state);
        }
    }
}
