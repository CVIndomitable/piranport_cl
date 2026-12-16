package com.piranport.npc.shipgirl;

import com.piranport.advancement.ModAdvancements;
import com.piranport.npc.shipgirl.ShipGirlEntity.FollowUpStage;
import com.piranport.npc.shipgirl.ShipGirlEntity.OrderMode;
import com.piranport.npc.shipgirl.ShipGirlEntity.QuestStage;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;

/** 使用实体原随机源，保留各分支的抽取次序。 */
final class ShipGirlDialogue {
    private ShipGirlDialogue() {}

    private static final String[] DIALOGUE_KEYS = {
            "message.piranport.ship_girl_greet",
            "message.piranport.ship_girl_patrol",
            "message.piranport.ship_girl_abyssal",
            "message.piranport.ship_girl_supplies"
    };

    private static final String[] INTEL_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_intel_1",
            "message.piranport.ship_girl_dialogue_intel_2"
    };

    private static final String[] PREPARATION_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_preparation_1",
            "message.piranport.ship_girl_dialogue_preparation_2"
    };

    private static final String[] CALIBRATION_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_calibration_1",
            "message.piranport.ship_girl_dialogue_calibration_2"
    };

    private static final String[] COMPLETE_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_complete_1",
            "message.piranport.ship_girl_dialogue_complete_2"
    };

    private static final String[] FOLLOWUP_FLAGSHIP_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_followup_flagship_1",
            "message.piranport.ship_girl_dialogue_followup_flagship_2",
            "message.piranport.ship_girl_dialogue_followup_flagship_3"
    };

    private static final String[] FOLLOWUP_BEACON_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_followup_shard_1",
            "message.piranport.ship_girl_dialogue_followup_shard_2",
            "message.piranport.ship_girl_dialogue_followup_shard_3"
    };

    private static final String[] FOLLOWUP_ALLIANCE_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_followup_alliance_1",
            "message.piranport.ship_girl_dialogue_followup_alliance_2",
            "message.piranport.ship_girl_dialogue_followup_alliance_3"
    };

    private static final String[] BRANCH_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_branch_1",
            "message.piranport.ship_girl_dialogue_branch_2",
            "message.piranport.ship_girl_dialogue_branch_3",
            "message.piranport.ship_girl_dialogue_branch_4"
    };

    private static final String[] BRANCH_COMPLETE_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_branch_complete_1",
            "message.piranport.ship_girl_dialogue_branch_complete_2"
    };

    private static final String[] HIGH_RAPPORT_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_rapport_1",
            "message.piranport.ship_girl_dialogue_rapport_2",
            "message.piranport.ship_girl_dialogue_rapport_3"
    };

    private static final String[] FACTION_J_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_faction_j_1",
            "message.piranport.ship_girl_dialogue_faction_j_2",
            "message.piranport.ship_girl_dialogue_faction_j_3"
    };

    private static final String[] FACTION_C_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_faction_c_1",
            "message.piranport.ship_girl_dialogue_faction_c_2",
            "message.piranport.ship_girl_dialogue_faction_c_3"
    };

    private static final String[] FACTION_G_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_faction_g_1",
            "message.piranport.ship_girl_dialogue_faction_g_2",
            "message.piranport.ship_girl_dialogue_faction_g_3"
    };

    private static final String[] FACTION_I_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_faction_i_1",
            "message.piranport.ship_girl_dialogue_faction_i_2",
            "message.piranport.ship_girl_dialogue_faction_i_3"
    };

    private static final String[] FACTION_E_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_faction_e_1",
            "message.piranport.ship_girl_dialogue_faction_e_2",
            "message.piranport.ship_girl_dialogue_faction_e_3"
    };

    private static final String[] FACTION_F_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_faction_f_1",
            "message.piranport.ship_girl_dialogue_faction_f_2",
            "message.piranport.ship_girl_dialogue_faction_f_3"
    };

    private static final String[] FACTION_U_DIALOGUE_KEYS = {
            "message.piranport.ship_girl_dialogue_faction_u_1",
            "message.piranport.ship_girl_dialogue_faction_u_2",
            "message.piranport.ship_girl_dialogue_faction_u_3"
    };

    static void send(Player player, RandomSource random, boolean combatAiEnabled, OrderMode orderMode,
                     int rapport, int skin, QuestStage questStage, FollowUpStage followUpStage, boolean completed) {
        String key;
        if (!combatAiEnabled) {
            key = "message.piranport.ship_girl_dialogue_combat_off";
        } else if (orderMode == OrderMode.FOLLOW) {
            key = "message.piranport.ship_girl_dialogue_follow";
        } else if (orderMode == OrderMode.HOLD_POSITION) {
            key = "message.piranport.ship_girl_dialogue_hold";
        } else {
            String[] narrativeDialogues = narrativeDialogueKeys(player, questStage, followUpStage, completed);
            String[] skinDialogues = skinFactionDialogueKeys(skin);
            if (rapport >= 80 && random.nextFloat() < 0.24f) {
                key = pick(random, HIGH_RAPPORT_DIALOGUE_KEYS);
            } else if (skinDialogues.length > 0 && random.nextFloat() < 0.30f) {
                key = pick(random, skinDialogues);
            } else if (random.nextFloat() < 0.72f) {
                key = pick(random, narrativeDialogues);
            } else {
                key = pick(random, DIALOGUE_KEYS);
            }
        }
        player.sendSystemMessage(Component.translatable(key));
    }

    private static String[] narrativeDialogueKeys(Player player, QuestStage questStage,
                                                   FollowUpStage followUpStage, boolean completed) {
        if (questStage != QuestStage.COMPLETE) {
            return switch (questStage) {
                case INTEL -> INTEL_DIALOGUE_KEYS;
                case PREPARATION -> PREPARATION_DIALOGUE_KEYS;
                case CALIBRATION -> CALIBRATION_DIALOGUE_KEYS;
                case COMPLETE -> COMPLETE_DIALOGUE_KEYS;
            };
        }

        if (followUpStage == FollowUpStage.FLAGSHIP_DEBRIEF) {
            if (player instanceof ServerPlayer serverPlayer
                    && ModAdvancements.has(serverPlayer, "story/defeat_abyssal_flagship")) {
                return FOLLOWUP_FLAGSHIP_DIALOGUE_KEYS;
            }
            return COMPLETE_DIALOGUE_KEYS;
        }
        if (followUpStage == FollowUpStage.BEACON_STABILIZATION) {
            return FOLLOWUP_BEACON_DIALOGUE_KEYS;
        }
        if (followUpStage == FollowUpStage.ALLIANCE_CONTACT) {
            return FOLLOWUP_ALLIANCE_DIALOGUE_KEYS;
        }
        if (completed) {
            return BRANCH_COMPLETE_DIALOGUE_KEYS;
        }
        return BRANCH_DIALOGUE_KEYS;
    }

    private static String[] skinFactionDialogueKeys(int skin) {
        return switch (skin) {
            case 4, 8, 9, 11, 13 -> FACTION_J_DIALOGUE_KEYS;
            case 5, 6, 7, 14, 15 -> FACTION_C_DIALOGUE_KEYS;
            case 12, 17 -> FACTION_G_DIALOGUE_KEYS;
            case 10, 16 -> FACTION_I_DIALOGUE_KEYS;
            case 18, 22 -> FACTION_E_DIALOGUE_KEYS;
            case 19 -> FACTION_F_DIALOGUE_KEYS;
            case 20, 21 -> FACTION_U_DIALOGUE_KEYS;
            default -> new String[0];
        };
    }

    private static String pick(RandomSource random, String[] keys) {
        return keys[random.nextInt(keys.length)];
    }
}
