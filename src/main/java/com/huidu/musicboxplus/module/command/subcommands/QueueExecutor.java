package com.huidu.musicboxplus.module.command.subcommands;

import com.huidu.musicboxplus.common.Permissions;
import com.huidu.musicboxplus.common.lang.Lang;
import com.huidu.musicboxplus.common.utils.MessageUtils;
import com.huidu.musicboxplus.core.playback.PlayerWrapper;
import com.huidu.musicboxplus.core.player.playlist.QueuedPlaylist;
import com.huidu.musicboxplus.core.song.MusicBoxSong;
import com.huidu.musicboxplus.core.song.MusicBoxSongManager;
import com.huidu.musicboxplus.module.command.SubCommand;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class QueueExecutor implements SubCommand {
    private static final List<String> ACTIONS = List.of("list", "add", "next", "remove", "move");

    @Override
    public void execute(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            MessageUtils.send(sender, Lang.ONLY_PLAYERS);
            return;
        }

        PlayerWrapper wrapper = PlayerWrapper.getInstance(player);
        QueuedPlaylist queue = wrapper.getQueue();
        String action = args.length == 0 ? "list" : args[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "list" -> {
                var pending = queue == null ? List.<com.huidu.musicboxplus.api.song.MusicBoxSong>of() : queue.pending();
                MessageUtils.send(player, pending.isEmpty() ? Lang.QUEUE_EMPTY : Lang.QUEUE_HEADING);
                for (int i = 0; i < pending.size(); i++) {
                    player.sendMessage(Component.text((i + 1) + ". " + pending.get(i).getName()));
                }
            }
            case "add", "next" -> {
                if (args.length < 2) {
                    MessageUtils.send(player, Lang.QUEUE_USAGE);
                    return;
                }
                String name = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
                MusicBoxSong song = MusicBoxSongManager.findByName(name).orElse(null);
                if (song == null) {
                    MessageUtils.send(player, Lang.SONG_NOT_FOUND);
                    return;
                }
                enqueue(wrapper, song, action.equals("next"));
            }
            case "remove", "move" -> {
                boolean remove = action.equals("remove");
                if (args.length != (remove ? 2 : 3)) {
                    MessageUtils.send(player, Lang.QUEUE_USAGE);
                    return;
                }
                try {
                    int from = Integer.parseInt(args[1]) - 1;
                    boolean changed = queue != null && (remove
                            ? queue.remove(from) : queue.move(from, Integer.parseInt(args[2]) - 1));
                    MessageUtils.send(player, changed ? Lang.QUEUE_CHANGED : Lang.QUEUE_BAD_POSITION);
                } catch (NumberFormatException e) {
                    MessageUtils.send(player, Lang.QUEUE_BAD_POSITION);
                }
            }
            default -> MessageUtils.send(player, Lang.QUEUE_USAGE);
        }
    }

    public static void enqueue(PlayerWrapper wrapper, MusicBoxSong song, boolean next) {
        Player player = wrapper.getPlayer();
        if (player == null) {
            return;
        }
        if (!wrapper.enqueue(song, next)) {
            MessageUtils.send(player, wrapper.getQueue() == null ? Lang.QUEUE_NEEDS_PLAYBACK : Lang.QUEUE_FULL);
            return;
        }
        MessageUtils.send(player, Lang.QUEUE_ADDED);
    }

    @Override
    public boolean canExecute(CommandSender sender) {
        return sender.hasPermission(Permissions.USE);
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        return ACTIONS.stream().filter(action -> action.startsWith(prefix)).toList();
    }
}
