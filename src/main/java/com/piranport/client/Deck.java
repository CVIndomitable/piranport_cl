package com.piranport.client;

import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import static com.piranport.client.PortScenes.item;

record Deck(SceneBuilder scene, SceneBuildingUtil util) {
    static Deck open(SceneBuilder scene, SceneBuildingUtil util) {
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(15);
        return new Deck(scene, util);
    }

    void breakBlock(int x, int y) {
        scene.world().destroyBlock(new BlockPos(x, y, 2));
        scene.idle(10);
    }

    void place(int x, int y, BlockState state) {
        var cell = util.select().fromTo(x, y, 2, x, y, 2);
        scene.world().setBlocks(cell, state, false);
        scene.world().showSection(cell, Direction.DOWN);
        scene.idle(12);
    }

    void change(int x, int y, BlockState state) {
        scene.world().setBlocks(util.select().fromTo(x, y, 2, x, y, 2), state, false);
        scene.idle(12);
    }

    void use(int y, String id) {
        var click = scene.overlay().showControls(new Vec3(2.5, y + 1.1, 2.5), Pointing.DOWN, 50).rightClick();
        if (id != null) click.withItem(item(id));
    }

    void result(int y, String id) {
        scene.world().createItemEntity(new Vec3(3.5, y + 1, 2.5), Vec3.ZERO, item(id));
        scene.effects().indicateSuccess(new BlockPos(2, y, 2));
    }

    void explain(int x, int y, String text) {
        scene.overlay().showText(100).text(text).pointAt(new Vec3(x + .5, y + .5, 2.5)).attachKeyFrame();
        scene.idle(110);
    }

    static BlockState block(String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)).defaultBlockState();
    }
}
