package com.piranport.platform;

import net.minecraft.core.BlockPos;
import com.piranport.dungeon.network.OpenContinueScreenPayload;
import com.piranport.npc.follower.StageFormationInfo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ClientBridgeTest {
    @Test
    void previewFlagsPreserveAllEquipmentCombinations() {
        for (int roles = 0; roles < 32; roles++) {
            var info = new StageFormationInfo(true, false, true, false, true,
                    java.util.List.of(), java.util.List.of("carrier"), roles);
            assertEquals(info, StageFormationInfo.fromFlags(info.flags(), info.escorts(), info.shipTypes()));
        }
    }

    @AfterEach
    void resetBridge() {
        ClientHooks.install(new NoopClientBridge());
    }

    @Test
    void serverDefaultsWorkWithoutMinecraftClient() {
        ClientHooks.install(new NoopClientBridge());
        assertFalse(ClientHooks.isClient());
        assertNull(ClientHooks.getClientPlayer());
        assertEquals(-1, ClientHooks.getClientGameTime());
        assertEquals(123, ClientHooks.getAircraftGlowColor(null, 123));
        assertDoesNotThrow(() -> ClientHooks.openDungeonContinueScreen(formationAt(BlockPos.ZERO)));
        assertDoesNotThrow(() -> ClientHooks.playSound(null, 1, 1));
    }

    @Test
    void soundAndLecternArgumentsReachTypedClientImplementation() {
        RecordingBridge recording = new RecordingBridge();
        ClientHooks.install(recording);
        SoundEvent sound = SoundEvent.createVariableRangeEvent(ResourceLocation.parse("piranportr:test"));
        BlockPos pos = new BlockPos(1, 64, 2);

        ClientHooks.playSound(sound, 0.5f, 1.5f);
        var formation = formationAt(pos);
        ClientHooks.openDungeonContinueScreen(formation);

        assertTrue(ClientHooks.isClient());
        assertSame(sound, recording.sound);
        assertEquals(0.5f, recording.volume);
        assertEquals(1.5f, recording.pitch);
        assertSame(formation, recording.formation);
    }

    @Test
    void clientFailureIsNotSilentlyConvertedIntoDefaultValue() {
        IllegalStateException failure = new IllegalStateException("client failure");
        ClientHooks.install(new NoopClientBridge() {
            @Override
            public boolean isInReconMode() { throw failure; }
        });
        assertSame(failure, assertThrows(IllegalStateException.class, ClientHooks::isInReconMode));
    }

    private static OpenContinueScreenPayload formationAt(BlockPos pos) {
        return new OpenContinueScreenPayload(pos, false, java.util.List.of(),
                StageFormationInfo.fromFlags(1, java.util.List.of(">=2")));
    }

    private static final class RecordingBridge extends NoopClientBridge {
        SoundEvent sound;
        float volume;
        float pitch;
        OpenContinueScreenPayload formation;

        @Override
        public boolean isClient() { return true; }

        @Override
        public void playSound(SoundEvent sound, float volume, float pitch) {
            this.sound = sound;
            this.volume = volume;
            this.pitch = pitch;
        }

        @Override
        public void openDungeonContinueScreen(OpenContinueScreenPayload formation) {
            this.formation = formation;
        }
    }
}
