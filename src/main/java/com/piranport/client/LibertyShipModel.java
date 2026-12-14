package com.piranport.client;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;

/** Generated together with liberty_ship.png by liberty_ship.py. Bow faces -Z. */
final class LibertyShipModel {
    private LibertyShipModel() {}

    static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        CubeListBuilder ship = CubeListBuilder.create();
        ship.texOffs(0, 0).addBox(-1, -1, -52, 2, 5, 4);
        ship.texOffs(12, 0).addBox(-2, -11, -52, 4, 10, 4);
        ship.texOffs(28, 0).addBox(-1, -12, -52, 2, 1, 4);
        ship.texOffs(40, 0).addBox(-2, -13, -52, 1, 2, 4);
        ship.texOffs(50, 0).addBox(1, -13, -52, 1, 2, 4);
        ship.texOffs(60, 0).addBox(-4, -1, -48, 8, 5, 5);
        ship.texOffs(86, 0).addBox(-5, -10, -48, 10, 9, 5);
        ship.texOffs(116, 0).addBox(-4, -11, -48, 8, 1, 5);
        ship.texOffs(142, 0).addBox(-5, -12, -48, 1, 2, 5);
        ship.texOffs(154, 0).addBox(4, -12, -48, 1, 2, 5);
        ship.texOffs(166, 0).addBox(-7, -1, -43, 14, 5, 6);
        ship.texOffs(206, 0).addBox(-8, -9, -43, 16, 8, 6);
        ship.texOffs(250, 0).addBox(-7, -10, -43, 14, 1, 6);
        ship.texOffs(290, 0).addBox(-8, -11, -43, 1, 2, 6);
        ship.texOffs(304, 0).addBox(7, -11, -43, 1, 2, 6);
        ship.texOffs(318, 0).addBox(-9, -1, -37, 18, 5, 76);
        ship.texOffs(0, 81).addBox(-10, -8, -37, 20, 7, 76);
        ship.texOffs(192, 81).addBox(-9, -9, -37, 18, 1, 76);
        ship.texOffs(0, 164).addBox(-10, -10, -37, 1, 2, 76);
        ship.texOffs(154, 164).addBox(9, -10, -37, 1, 2, 76);
        ship.texOffs(308, 164).addBox(-8, -1, 39, 16, 5, 8);
        ship.texOffs(356, 164).addBox(-9, -9, 39, 18, 8, 8);
        ship.texOffs(408, 164).addBox(-8, -10, 39, 16, 1, 8);
        ship.texOffs(456, 164).addBox(-9, -11, 39, 1, 2, 8);
        ship.texOffs(474, 164).addBox(8, -11, 39, 1, 2, 8);
        ship.texOffs(0, 242).addBox(-6, -1, 47, 12, 5, 4);
        ship.texOffs(32, 242).addBox(-7, -9, 47, 14, 8, 4);
        ship.texOffs(68, 242).addBox(-6, -10, 47, 12, 1, 4);
        ship.texOffs(100, 242).addBox(-7, -11, 47, 1, 2, 4);
        ship.texOffs(110, 242).addBox(6, -11, 47, 1, 2, 4);
        ship.texOffs(120, 242).addBox(-6, -12, -42, 12, 2, 5);
        ship.texOffs(154, 242).addBox(-6, -11, -27, 12, 2, 10);
        ship.texOffs(198, 242).addBox(-6, -11, -15, 12, 2, 10);
        ship.texOffs(242, 242).addBox(-6, -11, 17, 12, 2, 10);
        ship.texOffs(286, 242).addBox(-6, -11, 32, 12, 2, 7);
        ship.texOffs(324, 242).addBox(-7, -14, -2, 14, 5, 17);
        ship.texOffs(386, 242).addBox(-8, -15, -3, 16, 1, 19);
        ship.texOffs(456, 242).addBox(-6, -19, -2, 12, 4, 8);
        ship.texOffs(0, 264).addBox(-8, -20, -3, 16, 1, 10);
        ship.texOffs(52, 264).addBox(-5, -24, -2, 10, 4, 5);
        ship.texOffs(82, 264).addBox(-6, -25, -3, 12, 1, 7);
        ship.texOffs(120, 264).addBox(-2, -25, 8, 4, 10, 5);
        ship.texOffs(138, 264).addBox(-2, -28, 8, 4, 3, 5);
        ship.texOffs(156, 264).addBox(-8, -17, 7, 4, 2, 8);
        ship.texOffs(180, 264).addBox(-7, -18, 8, 2, 1, 6);
        ship.texOffs(196, 264).addBox(4, -17, 7, 4, 2, 8);
        ship.texOffs(220, 264).addBox(5, -18, 8, 2, 1, 6);
        ship.texOffs(236, 264).addBox(-1, -31, -30, 2, 22, 2);
        ship.texOffs(244, 264).addBox(-4, -30, -30, 8, 1, 2);
        ship.texOffs(264, 264).addBox(-1, -15, -32, 1, 2, 2);
        ship.texOffs(270, 264).addBox(-1, -16, -34, 1, 2, 2);
        ship.texOffs(276, 264).addBox(-1, -17, -36, 1, 2, 2);
        ship.texOffs(282, 264).addBox(-1, -18, -38, 1, 2, 2);
        ship.texOffs(288, 264).addBox(-1, -19, -40, 1, 2, 2);
        ship.texOffs(294, 264).addBox(1, -15, -28, 1, 2, 2);
        ship.texOffs(300, 264).addBox(1, -16, -26, 1, 2, 2);
        ship.texOffs(306, 264).addBox(1, -17, -24, 1, 2, 2);
        ship.texOffs(312, 264).addBox(1, -18, -22, 1, 2, 2);
        ship.texOffs(318, 264).addBox(1, -19, -20, 1, 2, 2);
        ship.texOffs(324, 264).addBox(-1, -31, -4, 2, 22, 2);
        ship.texOffs(332, 264).addBox(-4, -30, -4, 8, 1, 2);
        ship.texOffs(352, 264).addBox(-1, -15, -6, 1, 2, 2);
        ship.texOffs(358, 264).addBox(-1, -16, -8, 1, 2, 2);
        ship.texOffs(364, 264).addBox(-1, -17, -10, 1, 2, 2);
        ship.texOffs(370, 264).addBox(-1, -18, -12, 1, 2, 2);
        ship.texOffs(376, 264).addBox(-1, -19, -14, 1, 2, 2);
        ship.texOffs(382, 264).addBox(-1, -31, 29, 2, 22, 2);
        ship.texOffs(390, 264).addBox(-4, -30, 29, 8, 1, 2);
        ship.texOffs(410, 264).addBox(-1, -15, 27, 1, 2, 2);
        ship.texOffs(416, 264).addBox(-1, -16, 25, 1, 2, 2);
        ship.texOffs(422, 264).addBox(-1, -17, 23, 1, 2, 2);
        ship.texOffs(428, 264).addBox(-1, -18, 21, 1, 2, 2);
        ship.texOffs(434, 264).addBox(-1, -19, 19, 1, 2, 2);
        ship.texOffs(440, 264).addBox(1, -15, 31, 1, 2, 2);
        ship.texOffs(446, 264).addBox(1, -16, 33, 1, 2, 2);
        ship.texOffs(452, 264).addBox(1, -17, 35, 1, 2, 2);
        ship.texOffs(458, 264).addBox(1, -18, 37, 1, 2, 2);
        ship.texOffs(464, 264).addBox(1, -19, 39, 1, 2, 2);
        mesh.getRoot().addOrReplaceChild("ship", ship, PartPose.ZERO);
        return LayerDefinition.create(mesh, 512, 512);
    }
}
