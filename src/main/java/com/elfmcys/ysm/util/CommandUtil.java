package com.elfmcys.ysm.util;

import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.network.chat.Component;
import net.fabricmc.api.EnvType;
import net.fabricmc.fabric.api.permission.v1.PermissionContext;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.fabricmc.loader.api.FabricLoader;

import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

public class CommandUtil {
    private static final String MESSAGE_HEADER = "§6§l【§aYSM§6§l】§r";

    public static Component wrapMessage(Component message) {
        return Component.literal(MESSAGE_HEADER).append(message);
    }

    // 是否为单人模式，或联机模式下的房主
    public static boolean isLocalPlayer(Entity player) {
        return player != null && FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT && player.getUUID().equals(Minecraft.getInstance().getUser().getProfileId());
    }

    public static boolean hasPermission(@Nullable Entity source, int level) {
        if (source == null) {
            return false;
        }
        if (source instanceof Player player
                && player.permissions().hasPermission(new net.minecraft.server.permissions.Permission.HasCommandLevel(net.minecraft.server.permissions.PermissionLevel.byId(level)))) {
            return true;
        }
        if (isLocalPlayer(source)) {
            return true;
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    public static Predicate<CommandSourceStack> permissionCheck(int level) {
        var requiredLevel = net.minecraft.server.permissions.PermissionLevel.byId(level);
        return (Predicate<CommandSourceStack>) (Predicate<?>) PermissionPredicates.custom(context ->
                context.permissionLevel().isEqualOrHigherThan(requiredLevel)
                        || isLocalPlayer(context.get(PermissionContext.ENTITY)), false);
    }

    @SuppressWarnings("unchecked")
    public static Predicate<CommandSourceStack> localPlayerCheck() {
        return (Predicate<CommandSourceStack>) (Predicate<?>) PermissionPredicates.custom(context ->
                isLocalPlayer(context.get(PermissionContext.ENTITY)), false);
    }

    public static void sendAsyncFeedback(@Nullable final CommandSourceStack oldSource, final Component feedbackMsg, final boolean allowLogging) {
        final MinecraftServer server = com.elfmcys.ysm.model.server.ServerModelService.current()
                .map(com.elfmcys.ysm.model.server.ServerModelService::server).orElse(null);
        if (server == null) {
            return;
        }
        server.execute(() -> {
            CommandSourceStack commandSource = null;
            if (oldSource != null && oldSource.getEntity() instanceof ServerPlayer) {
                ServerPlayer newSender = server.getPlayerList().getPlayer(oldSource.getEntity().getUUID());
                if (newSender != null) {
                    commandSource = newSender.createCommandSourceStack();
                }
            }
            if(commandSource == null) {
                commandSource = server.createCommandSourceStack();
            }
            commandSource.sendSuccess(() -> feedbackMsg, allowLogging);
        });
    }
}
