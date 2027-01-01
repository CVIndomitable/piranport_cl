package com.piranport.aviation.combat;

import com.piranport.aviation.AircraftClass;
import com.piranport.aviation.AircraftDefinition;
import com.piranport.aviation.AircraftDefinition.AttackProfile;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FighterBomberAttackTest {
    private final AircraftDefinition definition = new AircraftDefinition(
            ResourceLocation.parse("piranportr:zero_model52"), AircraftClass.FIGHTER_BOMBER,
            AttackProfile.FIGHTER_BOMBER, ResourceLocation.parse("piranportr:aerial_bomb"),
            "zero_model52", 1200, 1, 14, 0.6F, 12, 16, 140, null);
    private final DiveBombState dive = new DiveBombState();
    private final List<String> events = new ArrayList<>();
    private int bombs = 1;
    private boolean release;

    @AfterEach
    void restore() { AttackStrategyRegistry.resetToBuiltIns(); }

    private AttackStrategy phase(AttackProfile profile) {
        return new AttackStrategy() {
            public String id() { return profile.id(); }
            public void execute(AircraftAttackContext context, Player owner) { record("player"); }
            public void executeAutonomous(AircraftAttackContext context) { record("autonomous"); }
            private void record(String source) {
                events.add(source + "/" + id());
                if (profile == AttackProfile.DIVE_BOMB && release) bombs = 0;
            }
        };
    }

    @Test
    void abortRetainsBombAndReleaseSwitchesToGunsForRestOfSortie() {
        AttackStrategyRegistry.register(phase(AttackProfile.DIVE_BOMB));
        AttackStrategyRegistry.register(phase(AttackProfile.GUN));
        var context = (AircraftAttackContext) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{AircraftAttackContext.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "definition" -> definition;
                    case "remainingAmmo" -> bombs;
                    case "diveBombState" -> dive;
                    case "resumeCruising" -> { events.add("regroup"); yield null; }
                    default -> throw new AssertionError(method.getName());
                });
        AircraftCombatService.executeAttacking(definition, context, null);
        assertEquals(1, bombs);
        dive.committed = true;
        release = true;
        AircraftCombatService.executeAttacking(definition, context, null);
        assertFalse(dive.committed);
        AircraftCombatService.executeAttacking(definition, context, null);
        AircraftCombatService.executeAttacking(definition, context, null);
        assertEquals(List.of("player/dive_bomb", "player/dive_bomb", "regroup", "player/gun", "player/gun"), events);
        bombs = 1;
        events.clear();
        AircraftCombatService.executeAutonomous(definition, context);
        AircraftCombatService.executeAutonomous(definition, context);
        assertEquals(List.of("autonomous/dive_bomb", "regroup", "autonomous/gun"), events);
    }
}
