package com.restaurant67.neoforge;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * 领域喊话工具：以「<玩家名> 文本」样式向该维度所有玩家广播，
 * 读起来像使用者本人发言。跨版本稳健（系统消息样式，非签名聊天）。
 */
public final class R67Chat {

    private R67Chat() {
    }

    /** 以使用者名义向该维度所有玩家喊话。 */
    public static void sayAsPlayer(ServerLevel level, ServerPlayer speaker, String text) {
        if (level == null || speaker == null) {
            return;
        }
        Component message = Component.literal("<" + speaker.getGameProfile().getName() + "> " + text);
        for (ServerPlayer player : level.players()) {
            player.sendSystemMessage(message);
        }
    }
}
