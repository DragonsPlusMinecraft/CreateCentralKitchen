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

package plus.dragons.createcentralkitchen.integration.farmersdelight;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.Create;
import com.simibubi.create.api.boiler.BoilerHeater;
import com.simibubi.create.content.kinetics.deployer.BeltDeployerCallbacks;
import com.simibubi.create.content.kinetics.mechanicalArm.ArmBlockEntity;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.logistics.funnel.FunnelBlock;
import com.simibubi.create.content.logistics.funnel.FunnelBlockEntity;
import com.simibubi.create.content.logistics.packager.PackagerBlock;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.filtering.FilteringBehaviour;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import plus.dragons.createcentralkitchen.common.CCKCommon;
import plus.dragons.createcentralkitchen.integration.farmersdelight.mechanicalArm.PortionableFoodArmInteractionPoint;
import plus.dragons.createcentralkitchen.integration.farmersdelight.recipe.CuttingBoardDeployerRecipe;
import plus.dragons.createcentralkitchen.integration.farmersdelight.recipe.CuttingBoardRecipeConverters;
import plus.dragons.createcentralkitchen.integration.farmersdelight.registry.FDArmInteractionPointTypes;
import vectorwing.farmersdelight.common.block.FeastBlock;
import vectorwing.farmersdelight.common.block.PieBlock;
import vectorwing.farmersdelight.common.block.entity.CookingPotBlockEntity;
import vectorwing.farmersdelight.common.registry.ModBlocks;
import vectorwing.farmersdelight.common.registry.ModItems;
import vectorwing.farmersdelight.common.registry.ModRecipeTypes;
import vectorwing.farmersdelight.common.tag.ModTags;

@GameTestHolder(CCKCommon.ID)
@PrefixGameTestTemplate(false)
public class FarmersDelightRecipeGameTests {
    private static final int SAWING_DURATION = 50;

    @GameTest(templateNamespace = Create.ID, template = "gametest/processing/iron_compacting")
    public static void convertedCuttingBoardRecipesHaveSawingDuration(GameTestHelper helper) {
        var recipes = helper.getLevel()
                .getRecipeManager()
                .getAllRecipesFor(ModRecipeTypes.CUTTING.get())
                .stream()
                .filter(AllRecipeTypes.CAN_BE_AUTOMATED)
                .filter(CuttingBoardRecipeConverters::canSaw)
                .toList();
        helper.assertTrue(!recipes.isEmpty(), "Farmer's Delight must provide a cutting board recipe usable by a saw");

        for (var recipe : recipes) {
            var converted = CuttingBoardRecipeConverters.SAWING.apply(recipe);
            helper.assertValueEqual(
                    converted.value().getProcessingDuration(),
                    SAWING_DURATION,
                    "Converted sawing duration for " + recipe.id());
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = Create.ID, template = "gametest/processing/iron_compacting")
    public static void convertedCuttingBoardRecipesDoNotConsumeHeldTools(GameTestHelper helper) {
        helper.assertTrue(
                BeltDeployerCallbacks.class.getDeclaredMethods().length > 0,
                "Create's belt deployer callback must load with the cutting tool mixin");
        var recipes = helper.getLevel()
                .getRecipeManager()
                .getAllRecipesFor(ModRecipeTypes.CUTTING.get())
                .stream()
                .filter(AllRecipeTypes.CAN_BE_AUTOMATED)
                .toList();
        helper.assertTrue(!recipes.isEmpty(), "Farmer's Delight must provide a cutting board recipe");

        for (var recipe : recipes) {
            var converted = CuttingBoardRecipeConverters.DEPLOYING.apply(recipe);
            helper.assertTrue(
                    converted.value().shouldKeepHeldItem(),
                    "Converted deploying recipe must not consume its held tool: " + recipe.id());
            helper.assertTrue(
                    converted.value() instanceof CuttingBoardDeployerRecipe,
                    "Converted deploying recipe must retain cutting board tool semantics: " + recipe.id());
        }

        var converted = (CuttingBoardDeployerRecipe) CuttingBoardRecipeConverters.DEPLOYING.apply(recipes.getFirst()).value();
        var damageableKnife = CuttingBoardRecipeConverters.sawAsKnife();
        helper.assertTrue(damageableKnife.isDamageableItem(), "The test knife must normally take durability damage");
        helper.assertTrue(!converted.shouldKeepHeldTool(damageableKnife), "A normal knife must take durability damage");

        var unbreakableKnife = damageableKnife.copy();
        unbreakableKnife.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
        helper.assertTrue(!unbreakableKnife.isDamageableItem(), "The test knife must be unbreakable");
        helper.assertTrue(converted.shouldKeepHeldTool(unbreakableKnife), "An unbreakable knife must be retained");

        var nonDamageableTool = new ItemStack(Items.PAPER);
        helper.assertTrue(!nonDamageableTool.isDamageableItem(), "The test sheet substitute must have no durability");
        helper.assertTrue(converted.shouldKeepHeldTool(nonDamageableTool), "A tool without durability must be retained");
        helper.succeed();
    }

    @GameTest(templateNamespace = Create.ID, template = "gametest/processing/iron_compacting")
    public static void packagersUnpackCookingIngredientsFromEveryUsableSide(GameTestHelper helper) {
        var potPosition = new BlockPos(1, 2, 1);
        helper.setBlock(potPosition, ModBlocks.COOKING_POT.get().defaultBlockState());
        var cookingPot = helper.getBlockEntity(potPosition);
        helper.assertTrue(cookingPot instanceof CookingPotBlockEntity, "The test cooking pot must have a block entity");

        var ingredients = List.of(
                new ItemStack(Items.CARROT),
                new ItemStack(Items.POTATO),
                new ItemStack(Items.BEETROOT),
                new ItemStack(ModItems.CABBAGE_LEAF.get()));
        for (var side : List.of(Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST)) {
            var packagerPosition = potPosition.relative(side);
            helper.setBlock(
                    packagerPosition,
                    AllBlocks.PACKAGER.getDefaultState().setValue(PackagerBlock.FACING, side));
            var packager = helper.getBlockEntity(packagerPosition);
            helper.assertTrue(packager instanceof PackagerBlockEntity, "The test packager must have a block entity");

            var remainder = ((PackagerBlockEntity) packager).inventory
                    .insertItem(0, PackageItem.containing(ingredients), false);
            helper.assertTrue(remainder.isEmpty(), "Packager failed to unpack a complete recipe from side " + side);
            for (int slot = 0; slot < ingredients.size(); slot++) {
                helper.assertTrue(
                        ItemStack.isSameItemSameComponents(
                                ((CookingPotBlockEntity) cookingPot).getInventory().getStackInSlot(slot),
                                ingredients.get(slot)),
                        "Cooking pot ingredient slot " + slot + " was not filled from side " + side);
            }

            ((CookingPotBlockEntity) cookingPot).clearContent();
            helper.setBlock(packagerPosition, Blocks.AIR);
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = Create.ID, template = "gametest/processing/iron_compacting")
    public static void untaggedBoilerHeatersDoNotHeatCookingPots(GameTestHelper helper) {
        var potPosition = new BlockPos(1, 2, 1);
        var heaterPosition = potPosition.below();
        helper.setBlock(potPosition, ModBlocks.COOKING_POT.get().defaultBlockState());
        var cookingPot = helper.getBlockEntity(potPosition);
        helper.assertTrue(cookingPot instanceof CookingPotBlockEntity, "The test cooking pot must have a block entity");

        var activeBurner = AllBlocks.BLAZE_BURNER.getDefaultState()
                .setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.KINDLED);
        helper.setBlock(heaterPosition, activeBurner);
        helper.assertTrue(
                helper.getBlockState(heaterPosition).is(ModTags.Blocks.HEAT_SOURCES),
                "CCK must add Blaze Burners to Farmer's Delight heat sources");
        helper.assertTrue(
                ((CookingPotBlockEntity) cookingPot).isHeated(helper.getLevel(), helper.absolutePos(potPosition)),
                "An active tagged Blaze Burner must heat a cooking pot");

        helper.setBlock(heaterPosition, Blocks.DIAMOND_BLOCK.defaultBlockState());
        helper.assertTrue(
                !helper.getBlockState(heaterPosition).is(ModTags.Blocks.HEAT_SOURCES),
                "The synthetic boiler heater must not be a Farmer's Delight heat source");
        BoilerHeater.REGISTRY.register(Blocks.DIAMOND_BLOCK, (level, position, state) -> BoilerHeater.PASSIVE_HEAT);

        helper.assertTrue(
                !((CookingPotBlockEntity) cookingPot).isHeated(helper.getLevel(), helper.absolutePos(potPosition)),
                "A boiler heater removed from farmersdelight:heat_sources must not heat a cooking pot");
        helper.succeed();
    }

    @GameTest(templateNamespace = Create.ID, template = "gametest/processing/iron_compacting")
    public static void portionableFoodLifecycleAndStackedReplacement(GameTestHelper helper) {
        var foodPos = new BlockPos(1, 2, 1);
        helper.setBlock(foodPos.below(), Blocks.STONE.defaultBlockState());

        var feast = (FeastBlock) ModBlocks.ROAST_CHICKEN_BLOCK.get();
        var servings = feast.getServingsProperty();
        var feastInitial = feast.defaultBlockState().setValue(FeastBlock.FACING, Direction.EAST);
        helper.setBlock(foodPos, feastInitial);
        var feastPoint = new PortionableFoodArmInteractionPoint.Type()
                .createPoint(helper.getLevel(), helper.absolutePos(foodPos), feastInitial);
        helper.assertTrue(feastPoint != null, "FeastBlock must create a PortionableFoodArmInteractionPoint");

        for (int current = 4; current > 1; current--) {
            var simulated = feastPoint.extract(null, 0, 1, true);
            helper.assertTrue(simulated.is(ModItems.ROAST_CHICKEN.get()), "Simulated feast extraction must yield one serving");
            helper.assertValueEqual(helper.getBlockState(foodPos).getValue(servings), current, "Simulated extraction changed servings");

            var extracted = feastPoint.extract(null, 0, 1, false);
            helper.assertTrue(extracted.is(ModItems.ROAST_CHICKEN.get()), "Feast extraction must yield one serving");
            helper.assertValueEqual(helper.getBlockState(foodPos).getValue(servings), current - 1, "Extraction did not decrement servings");
            helper.assertValueEqual(helper.getBlockState(foodPos).getValue(FeastBlock.FACING), Direction.EAST, "Extraction changed facing");
        }

        helper.assertTrue(feastPoint.extract(null, 0, 1, true).isEmpty(), "Simulated extraction must keep the final serving in place");
        helper.assertTrue(feastPoint.extract(null, 0, 1, false).isEmpty(), "Final serving must stay in place");

        var replacementFeast = new ItemStack(ModItems.ROAST_CHICKEN_BLOCK.get());
        var simulatedReplace = feastPoint.insert(null, replacementFeast, true);
        helper.assertTrue(simulatedReplace.is(ModItems.ROAST_CHICKEN.get()), "Simulated feast replacement must return the final serving");
        helper.assertValueEqual(helper.getBlockState(foodPos).getValue(servings), 1, "Simulated replacement changed servings");

        var replaced = feastPoint.insert(null, replacementFeast, false);
        helper.assertTrue(replaced.is(ModItems.ROAST_CHICKEN.get()), "Feast replacement must return the final serving");
        helper.assertValueEqual(helper.getBlockState(foodPos).getValue(servings), 4, "Feast replacement did not restore max servings");
        helper.assertValueEqual(helper.getBlockState(foodPos).getValue(FeastBlock.FACING), Direction.EAST, "Feast replacement changed facing");

        var nextCycle = feastPoint.extract(null, 0, 1, false);
        helper.assertTrue(nextCycle.is(ModItems.ROAST_CHICKEN.get()), "Next feast cycle must extract normally");
        helper.assertValueEqual(helper.getBlockState(foodPos).getValue(servings), 3, "Next feast cycle did not decrement servings");

        helper.setBlock(foodPos, feastInitial.setValue(servings, 0));
        helper.assertTrue(feastPoint.extract(null, 0, 1, false).isEmpty(), "Leftovers must not yield servings");
        helper.assertTrue(ItemStack.matches(feastPoint.insert(null, replacementFeast, false), replacementFeast), "Leftovers must reject replacement");

        // Verify stacked PieBlock replacement works with Create's ArmBlockEntity simulation & real replacement
        var pie = (PieBlock) ModBlocks.APPLE_PIE.get();
        var pieInitial = pie.defaultBlockState().setValue(PieBlock.FACING, Direction.SOUTH);
        helper.setBlock(foodPos, pieInitial);
        var piePoint = new PortionableFoodArmInteractionPoint.Type()
                .createPoint(helper.getLevel(), helper.absolutePos(foodPos), pieInitial);
        helper.assertTrue(piePoint != null, "PieBlock must create a PortionableFoodArmInteractionPoint");

        for (int bites = 0; bites < 3; bites++) {
            var slice = piePoint.extract(null, 0, 1, false);
            helper.assertTrue(slice.is(ModItems.APPLE_PIE_SLICE.get()), "Pie extraction must yield one slice");
            helper.assertValueEqual(helper.getBlockState(foodPos).getValue(PieBlock.BITES), bites + 1, "Pie bites did not advance");
        }
        helper.assertTrue(piePoint.extract(null, 0, 1, false).isEmpty(), "Final pie slice must stay in place");

        var pieStack = new ItemStack(ModItems.APPLE_PIE.get(), 4);
        var simulatedStacked = piePoint.insert(null, pieStack, true);
        helper.assertTrue(simulatedStacked.is(ModItems.APPLE_PIE.get()) && simulatedStacked.getCount() == 3,
                "Simulated stacked replacement must consume 1 item so ArmBlockEntity extracts 1");
        helper.assertValueEqual(helper.getBlockState(foodPos).getValue(PieBlock.BITES), 3, "Simulated stacked replacement changed bites");

        // End-to-end ArmBlockEntity verification: full 4-serving Roast Chicken lifecycle + stacked Pie replacement
        var supplyPos = new BlockPos(3, 2, 1);
        var barrelPos = new BlockPos(0, 1, 1);
        var funnelPos = new BlockPos(0, 2, 1);
        var extractArmPos = new BlockPos(1, 2, 2);
        var replaceArmPos = new BlockPos(2, 2, 2);

        helper.setBlock(supplyPos.below(), Blocks.STONE.defaultBlockState());
        helper.setBlock(extractArmPos.below(), Blocks.STONE.defaultBlockState());
        helper.setBlock(replaceArmPos.below(), Blocks.STONE.defaultBlockState());
        helper.setBlock(barrelPos, Blocks.BARREL.defaultBlockState());
        helper.setBlock(funnelPos, AllBlocks.BRASS_FUNNEL.getDefaultState()
                .setValue(FunnelBlock.FACING, Direction.UP)
                .setValue(FunnelBlock.EXTRACTING, false));
        helper.setBlock(supplyPos, AllBlocks.DEPOT.getDefaultState());
        helper.setBlock(extractArmPos, AllBlocks.MECHANICAL_ARM.getDefaultState());
        helper.setBlock(replaceArmPos, AllBlocks.MECHANICAL_ARM.getDefaultState());

        var supplyDepot = (DepotBlockEntity) helper.getBlockEntity(supplyPos);
        var barrel = (BarrelBlockEntity) helper.getBlockEntity(barrelPos);
        var funnel = (FunnelBlockEntity) helper.getBlockEntity(funnelPos);
        var extractArm = (ArmBlockEntity) helper.getBlockEntity(extractArmPos);
        var replaceArm = (ArmBlockEntity) helper.getBlockEntity(replaceArmPos);
        var funnelFilter = BlockEntityBehaviour.get(helper.getLevel(), helper.absolutePos(funnelPos), FilteringBehaviour.TYPE);
        helper.assertTrue(supplyDepot != null && barrel != null && funnel != null && extractArm != null && replaceArm != null && funnelFilter != null,
                "All mechanical arm test block entities must exist");
        funnel.tick();
        funnel.tick();

        var depotPointType = ResourceLocation.fromNamespaceAndPath("create", "depot");
        var funnelPointType = ResourceLocation.fromNamespaceAndPath("create", "funnel");
        var foodPointType = FDArmInteractionPointTypes.PORTIONABLE_FOOD.getId();

        // 1) Roast Chicken full 2-arm automated cycle: 4 -> 3 -> 2 -> 1 -> replacement -> 4 -> 3 -> 2 -> 1
        helper.setBlock(foodPos, feastInitial);
        funnelFilter.setFilter(new ItemStack(ModItems.ROAST_CHICKEN.get()));
        supplyDepot.setHeldItem(new ItemStack(ModItems.ROAST_CHICKEN_BLOCK.get()));

        configureArm(helper, extractArm, List.of(
                armPointTag(foodPointType, foodPos.subtract(extractArmPos), "TAKE"),
                armPointTag(funnelPointType, funnelPos.subtract(extractArmPos), "DEPOSIT")));
        configureArm(helper, replaceArm, List.of(
                armPointTag(depotPointType, supplyPos.subtract(replaceArmPos), "TAKE"),
                armPointTag(foodPointType, foodPos.subtract(replaceArmPos), "DEPOSIT"),
                armPointTag(funnelPointType, funnelPos.subtract(replaceArmPos), "DEPOSIT")));

        tickArms(120, extractArm);
        helper.assertValueEqual(helper.getBlockState(foodPos).getValue(servings), 1,
                "Extraction arm must portion out the first 3 servings and leave the final serving");
        helper.assertValueEqual(countItem(barrel, ModItems.ROAST_CHICKEN.get()), 3,
                "Barrel must receive the first 3 feast servings");

        tickArms(120, replaceArm);
        helper.assertValueEqual(helper.getBlockState(foodPos).getValue(servings), 4,
                "Replacement arm must replace the final serving with a fresh feast block");
        helper.assertTrue(supplyDepot.getHeldItem().isEmpty(),
                "Replacement arm must consume the fresh feast block from supply");
        helper.assertValueEqual(countItem(barrel, ModItems.ROAST_CHICKEN.get()), 4,
                "Replacement arm must deposit the returned final serving into storage");

        tickArms(120, extractArm);
        helper.assertValueEqual(helper.getBlockState(foodPos).getValue(servings), 1,
                "Extraction arm must resume portioning the replaced feast");
        helper.assertValueEqual(countItem(barrel, ModItems.ROAST_CHICKEN.get()), 7,
                "Barrel must receive 3 additional servings from the replaced feast");

        // 2) Stacked Apple Pie replacement via real ArmBlockEntity (supply depot holds 4 stacked pies)
        barrel.clearContent();
        helper.setBlock(foodPos, pieInitial.setValue(PieBlock.BITES, 3));
        funnelFilter.setFilter(new ItemStack(ModItems.APPLE_PIE_SLICE.get()));
        supplyDepot.setHeldItem(new ItemStack(ModItems.APPLE_PIE.get(), 4));

        tickArms(120, replaceArm);
        helper.assertValueEqual(helper.getBlockState(foodPos).getValue(PieBlock.BITES), 0,
                "Mechanical arm must replace final pie slice from a stacked supply");
        helper.assertValueEqual(helper.getBlockState(foodPos).getValue(PieBlock.FACING), Direction.SOUTH,
                "Pie replacement must preserve facing");
        helper.assertValueEqual(supplyDepot.getHeldItem().getCount(), 3,
                "Mechanical arm must extract exactly one pie from the stacked supply");
        helper.assertValueEqual(countItem(barrel, ModItems.APPLE_PIE_SLICE.get()), 1,
                "Mechanical arm must deliver the returned final pie slice into storage");
        helper.assertTrue(
                helper.getEntities(EntityType.ITEM)
                        .stream()
                        .noneMatch(entity -> entity.getItem().is(ModItems.APPLE_PIE_SLICE.get())),
                "No slice should be dropped in-world when arm extracts single replacement");

        // 3) Direct stacked non-simulated insert stays consistent with simulation (drops serving, returns count - 1)
        helper.setBlock(foodPos, pieInitial.setValue(PieBlock.BITES, 3));
        var directStacked = piePoint.insert(null, new ItemStack(ModItems.APPLE_PIE.get(), 2), false);
        helper.assertTrue(directStacked.is(ModItems.APPLE_PIE.get()) && directStacked.getCount() == 1,
                "Non-simulated stacked insert must return remaining replacement stack");
        helper.assertValueEqual(helper.getBlockState(foodPos).getValue(PieBlock.BITES), 0,
                "Non-simulated stacked insert must restore the pie block");
        helper.assertTrue(
                helper.getEntities(EntityType.ITEM)
                        .stream()
                        .anyMatch(entity -> entity.getItem().is(ModItems.APPLE_PIE_SLICE.get())),
                "Non-simulated stacked insert must drop the displaced final slice rather than voiding it");

        helper.succeed();
    }

    private static void configureArm(GameTestHelper helper, ArmBlockEntity arm, List<CompoundTag> pointTags) {
        var armTag = arm.saveWithFullMetadata(helper.getLevel().registryAccess());
        var points = new ListTag();
        points.addAll(pointTags);
        armTag.put("InteractionPoints", points);
        arm.loadWithComponents(armTag, helper.getLevel().registryAccess());
        arm.tick();
        arm.setSpeed(256f);
    }

    private static void tickArms(int ticks, ArmBlockEntity... arms) {
        for (int tick = 0; tick < ticks; tick++) {
            for (var arm : arms) {
                arm.setSpeed(256f);
                arm.tick();
                if (tick % 5 == 0)
                    arm.lazyTick();
            }
        }
    }

    private static int countItem(BarrelBlockEntity barrel, Item item) {
        int total = 0;
        for (int slot = 0; slot < barrel.getContainerSize(); slot++) {
            var stack = barrel.getItem(slot);
            if (stack.is(item))
                total += stack.getCount();
        }
        return total;
    }

    private static CompoundTag armPointTag(ResourceLocation type, BlockPos relativePos, String mode) {
        var tag = new CompoundTag();
        tag.putString("Type", type.toString());
        tag.put("Pos", NbtUtils.writeBlockPos(relativePos));
        tag.putString("Mode", mode);
        return tag;
    }
}
