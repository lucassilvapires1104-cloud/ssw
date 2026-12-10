package me.randomnicks;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.scoreboard.AbstractTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.Team;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class RandomNicks implements ModInitializer {

    private static final Map<UUID, String> NICKS = new ConcurrentHashMap<>();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Random RANDOM = new Random();
    private static Path file;

    // >>> Edite as listas aqui (Adjetivo + Substantivo + numero) <<<
    private static final String[] ADJ = {"Sombrio", "Veloz", "Louco", "Quieto", "Feroz", "Azul", "Dourado",
            "Gelado", "Bravo", "Sutil", "Rapido", "Tenso", "Ninja", "Epico", "Caotico", "Mistico"};
    private static final String[] NOUN = {"Lobo", "Corvo", "Tigre", "Fantasma", "Dragao", "Urso", "Falcao",
            "Gato", "Raposa", "Golem", "Zumbi", "Creeper", "Aranha", "Fenix", "Samurai", "Mago"};

    /** Chamado pelos mixins. Retorna null se o jogador nao tem nick. */
    public static String nickOf(UUID id) { return NICKS.get(id); }

    @Override
    public void onInitialize() {
        file = FabricLoader.getInstance().getConfigDir().resolve("randomnicks.json");
        load();

        // Sorteia o nick ANTES do jogador entrar no mundo (mensagem de entrada ja sai com o nick)
        ServerPlayConnectionEvents.INIT.register((handler, server) -> {
            ServerPlayerEntity p = handler.getPlayer();
            roll(p.getUuid());
        });

        // Esconde o nick real e coloca o nick falso acima da cabeca
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                server.execute(() -> applyVisuals(server, handler.getPlayer())));

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                cleanup(server, handler.getPlayer()));

        ServerLifecycleEvents.SERVER_STARTED.register(server -> runCmd(server, "kill @e[type=text_display,tag=randomnicks]"));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) cleanup(server, p);
            save();
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) -> {
            var root = CommandManager.literal("rn")
                    .requires(CommandManager.requirePermissionLevel(CommandManager.GAMEMASTERS_CHECK));

            root.then(CommandManager.literal("reroll")
                    .executes(ctx -> {
                        MinecraftServer s = ctx.getSource().getServer();
                        for (ServerPlayerEntity p : s.getPlayerManager().getPlayerList()) reroll(s, p);
                        ctx.getSource().sendFeedback(() -> Text.literal("Nicks de todos sorteados de novo."), true);
                        return 1;
                    })
                    .then(CommandManager.argument("jogador", StringArgumentType.word()).executes(ctx -> {
                        MinecraftServer s = ctx.getSource().getServer();
                        String alvo = StringArgumentType.getString(ctx, "jogador");
                        for (ServerPlayerEntity p : s.getPlayerManager().getPlayerList()) {
                            if (p.getNameForScoreboard().equalsIgnoreCase(alvo)) {
                                reroll(s, p);
                                ctx.getSource().sendFeedback(() -> Text.literal("Novo nick: " + nickOf(p.getUuid())), true);
                                return 1;
                            }
                        }
                        ctx.getSource().sendError(Text.literal("Jogador offline."));
                        return 0;
                    })));

            root.then(CommandManager.literal("who").executes(ctx -> {
                for (ServerPlayerEntity p : ctx.getSource().getServer().getPlayerManager().getPlayerList()) {
                    String line = p.getNameForScoreboard() + " -> " + nickOf(p.getUuid());
                    ctx.getSource().sendFeedback(() -> Text.literal(line), false);
                }
                return 1;
            }));

            root.then(CommandManager.literal("reveal")
                    .then(CommandManager.argument("nick", StringArgumentType.word()).executes(ctx -> {
                        String nick = StringArgumentType.getString(ctx, "nick");
                        MinecraftServer s = ctx.getSource().getServer();
                        for (Map.Entry<UUID, String> e : NICKS.entrySet()) {
                            if (e.getValue().equalsIgnoreCase(nick)) {
                                ServerPlayerEntity p = s.getPlayerManager().getPlayer(e.getKey());
                                String real = p != null ? p.getNameForScoreboard() : e.getKey().toString() + " (offline)";
                                ctx.getSource().sendFeedback(() -> Text.literal(nick + " = " + real), false);
                                return 1;
                            }
                        }
                        ctx.getSource().sendError(Text.literal("Nick nao encontrado."));
                        return 0;
                    })));

            dispatcher.register(root);
        });
    }

    // ---------- logica ----------
    private static void roll(UUID id) {
        Set<String> used = new HashSet<>(NICKS.values());
        String nick;
        int tries = 0;
        do {
            nick = ADJ[RANDOM.nextInt(ADJ.length)] + NOUN[RANDOM.nextInt(NOUN.length)] + (10 + RANDOM.nextInt(90));
            tries++;
        } while ((used.contains(nick) || nick.length() > 16) && tries < 200);
        NICKS.put(id, nick);
        save();
    }

    private static void reroll(MinecraftServer server, ServerPlayerEntity p) {
        removeTag(server, p);
        roll(p.getUuid());
        applyVisuals(server, p);
        // atualiza o nome na lista de jogadores (TAB) para todos
        server.getPlayerManager().sendToAll(
                new net.minecraft.network.packet.s2c.play.PlayerListS2CPacket(
                        net.minecraft.network.packet.s2c.play.PlayerListS2CPacket.Action.UPDATE_DISPLAY_NAME, p));
    }

    private static String shortId(ServerPlayerEntity p) { return p.getUuidAsString().substring(0, 8); }

    private static void applyVisuals(MinecraftServer server, ServerPlayerEntity p) {
        String nick = nickOf(p.getUuid());
        if (nick == null) return;

        // 1) esconde a nametag vanilla (que mostraria o nick real)
        Scoreboard sb = server.getScoreboard();
        String teamName = "rn_" + shortId(p);
        Team team = sb.getTeam(teamName);
        if (team == null) team = sb.addTeam(teamName);
        team.setNameTagVisibilityRule(AbstractTeam.VisibilityRule.NEVER);
        sb.addScoreHolderToTeam(p.getNameForScoreboard(), team);

        // 2) cria um text_display com o nick falso montado no jogador
        String id = shortId(p);
        String uuid = p.getUuidAsString();
        removeTag(server, p);
        runCmd(server, "execute as " + uuid + " at @s run summon text_display ~ ~ ~ "
                + "{Tags:[\"randomnicks\",\"rn_" + id + "\"],billboard:\"center\",shadow:1b,"
                + "text:{text:\"" + nick + "\"},"
                + "transformation:{translation:[0f,0.3f,0f],left_rotation:[0f,0f,0f,1f],"
                + "scale:[1f,1f,1f],right_rotation:[0f,0f,0f,1f]}}");
        runCmd(server, "ride @e[type=text_display,tag=rn_" + id + ",limit=1] mount " + uuid);
    }

    private static void removeTag(MinecraftServer server, ServerPlayerEntity p) {
        runCmd(server, "kill @e[type=text_display,tag=rn_" + shortId(p) + "]");
    }

    private static void cleanup(MinecraftServer server, ServerPlayerEntity p) {
        removeTag(server, p);
        Scoreboard sb = server.getScoreboard();
        Team t = sb.getTeam("rn_" + shortId(p));
        if (t != null) sb.removeTeam(t);
    }

    private static void runCmd(MinecraftServer server, String cmd) {
        ServerCommandSource src = server.getCommandSource().withSilent();
        server.getCommandManager().parseAndExecute(src, cmd);
    }

    // ---------- persistencia ----------
    private static void load() {
        try {
            if (Files.exists(file)) {
                Type t = new TypeToken<Map<UUID, String>>() {}.getType();
                Map<UUID, String> m = GSON.fromJson(Files.readString(file), t);
                if (m != null) NICKS.putAll(m);
            }
        } catch (Exception ignored) {}
    }

    private static synchronized void save() {
        try { Files.writeString(file, GSON.toJson(NICKS)); } catch (IOException ignored) {}
    }
}
