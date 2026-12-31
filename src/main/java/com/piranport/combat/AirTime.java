package com.piranport.combat;

/** 各档独立累计连续达标时间，升高不能借用低空时间，降低只重置不再满足的档位。 */
public final class AirTime {
    private int oneBlock;
    private int twoBlocks;
    private int threeBlocks;

    void tick(double clearance) {
        oneBlock = clearance >= 1 ? Math.min(oneBlock + 1, 200) : 0;
        twoBlocks = clearance >= 2 ? Math.min(twoBlocks + 1, 100) : 0;
        threeBlocks = clearance >= 3 ? Math.min(threeBlocks + 1, 20) : 0;
    }

    boolean qualifies() {
        return threeBlocks >= 20 || twoBlocks >= 100 || oneBlock >= 200;
    }
}
