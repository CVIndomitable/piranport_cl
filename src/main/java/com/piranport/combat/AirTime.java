package com.piranport.combat;

/** 各档独立累计连续达标时间，升高不能借用低空时间，降低只重置不再满足的档位。 */
public final class AirTime {
    private static final int LANDING_TICKS = 200;
    private static final int ONE_BLOCK_TICKS = 200;
    private static final int TWO_BLOCK_TICKS = 100;
    private static final int THREE_BLOCK_TICKS = 20;

    private enum State { UNKNOWN, GROUND_CANDIDATE, FLIGHT_CANDIDATE }

    private State state = State.UNKNOWN;
    private int groundedTicks;
    private int oneBlock;
    private int twoBlocks;
    private int threeBlocks;

    boolean isCandidate() {
        return state != State.UNKNOWN;
    }

    boolean flyingCandidate() {
        return state == State.FLIGHT_CANDIDATE;
    }

    // 只在初次识别时读取飞行信号。之后即使模组切换导航，也要按计时结果转换。
    void beginCandidate(boolean flying) {
        if (isCandidate()) return;
        state = flying ? State.FLIGHT_CANDIDATE : State.GROUND_CANDIDATE;
        oneBlock = twoBlocks = threeBlocks = 0;
    }

    void update(boolean grounded, double clearance) {
        if (flyingCandidate()) {
            if (!grounded) {
                groundedTicks = 0;
            } else if (++groundedTicks >= LANDING_TICKS) {
                state = State.GROUND_CANDIDATE;
                groundedTicks = 0;
            }
            return;
        }
        countClearance(grounded ? 0 : clearance);
        if (state == State.GROUND_CANDIDATE && qualifies()) {
            state = State.FLIGHT_CANDIDATE;
            oneBlock = twoBlocks = threeBlocks = 0;
        }
    }

    boolean airborne(boolean grounded) {
        return !grounded && (flyingCandidate() || qualifies());
    }

    private void countClearance(double clearance) {
        oneBlock = clearance >= 1 ? Math.min(oneBlock + 1, ONE_BLOCK_TICKS) : 0;
        twoBlocks = clearance >= 2 ? Math.min(twoBlocks + 1, TWO_BLOCK_TICKS) : 0;
        threeBlocks = clearance >= 3 ? Math.min(threeBlocks + 1, THREE_BLOCK_TICKS) : 0;
    }

    private boolean qualifies() {
        return threeBlocks >= THREE_BLOCK_TICKS || twoBlocks >= TWO_BLOCK_TICKS || oneBlock >= ONE_BLOCK_TICKS;
    }
}
