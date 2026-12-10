package com.elfmcys.ysm.event;

import com.elfmcys.ysm.YesSteveModel;
import com.elfmcys.ysm.client.command.ClientRootCommand;
import com.elfmcys.ysm.client.model.ClientModelService;
import com.elfmcys.ysm.command.RootCommand;
import com.elfmcys.ysm.model.server.ServerModelService;
import com.google.common.collect.Sets;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import net.fabricmc.api.EnvType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public final class CommandRegistry {
    public static final SuggestionProvider<CommandSourceStack> ALL_MODELS = SuggestionProviders.serverOnly((server, context, builder) -> {
        var paths = ServerModelService.current().flatMap(ServerModelService::snapshot)
                .map(snapshot -> snapshot.models().values().stream()
                        .map(handle -> handle.location().path().value()).distinct()
                        .map(CommandRegistry::filterSuggestionStr).toList()).orElse(List.of());
        return SuggestionContext.suggest(paths, builder);
    });

    public static final SuggestionProvider<CommandSourceStack> ALL_ANIMATIONS = SuggestionProviders.serverOnly((server, context, builder) -> {
        if (FabricLoader.getInstance().getEnvironmentType() == EnvType.SERVER) {
            return Suggestions.empty();
        }
        var main = ClientModelService.instance().defaultRenderTarget().playerResources().animations();
        Set<String> animations = Sets.newHashSet();
        animations.addAll(main.keySet().stream().map(CommandRegistry::filterSuggestionStr).toList());
        animations.add("stop");
        return SuggestionContext.suggest(animations, builder);
    });

    public static final SuggestionProvider<CommandSourceStack> ALL_TEXTURES = SuggestionProviders.serverOnly((server, context, builder) -> {
        String modelPath = context.getArgument("model_path", String.class);
        var model = ServerModelService.current().flatMap(ServerModelService::snapshot)
                .flatMap(snapshot -> snapshot.findPath(modelPath));
        if (model.isPresent()) {
            List<String> textures = model.get().descriptor().view().getPlayer().getTextureNames().stream()
                    .sorted()
                    .map(CommandRegistry::filterSuggestionStr).collect(Collectors.toList());
            textures.add(0, "-");
            return SuggestionContext.suggest(textures, builder);
        }
        return Suggestions.empty();
    });

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            if (!YesSteveModel.isAvailable()) {
                RootCommand.registerPlaceholder(dispatcher);
                return;
            }
            RootCommand.register(dispatcher);
            if (FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT) {
                ClientRootCommand.register(dispatcher);
            }
        });
    }

    private static String filterSuggestionStr(String str) {
        if (str.chars().allMatch(c -> StringReader.isAllowedInUnquotedString((char) c))) {
            return str;
        }
        return String.format("\"%s\"", str.replace("\"", "\\\"").replace("'", "\\'"));
    }
}
