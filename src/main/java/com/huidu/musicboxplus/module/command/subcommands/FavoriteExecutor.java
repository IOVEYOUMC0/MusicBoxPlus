package com.huidu.musicboxplus.module.command.subcommands;

import com.huidu.musicboxplus.common.lang.Lang;
import com.huidu.musicboxplus.common.utils.MessageUtils;
import com.huidu.musicboxplus.common.utils.StringUtils;
import com.huidu.musicboxplus.core.playback.PlayerWrapper;
import com.huidu.musicboxplus.core.song.MusicBoxSong;
import com.huidu.musicboxplus.core.song.MusicBoxSongManager;
import com.huidu.musicboxplus.module.command.SubCommand;
import com.huidu.musicboxplus.module.gui.song.FavoriteSongs;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

public final class FavoriteExecutor implements SubCommand {
    @Override
    public void execute(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            MessageUtils.send(sender, Lang.ONLY_PLAYERS);
            return;
        }
        if (!MusicBoxSongManager.isLoaded()) {
            MessageUtils.send(sender, Lang.PLUGIN_NOT_LOADED);
            return;
        }
        PlayerWrapper wrapper = PlayerWrapper.getInstance(player);
        if (args.length == 0 || (args.length == 1 && args[0].equalsIgnoreCase("list"))) {
            FavoriteSongs.open(wrapper);
        } else if (args[0].equalsIgnoreCase("toggle")) {
            MusicBoxSong song;
            if (args.length > 1) {
                String name = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
                song = MusicBoxSongManager.findByName(name).orElse(null);
            } else {
                var active = wrapper.getActivePlayer();
                if (active == null || active.isDestroyed() || !(active.getMusicBoxSong() instanceof MusicBoxSong current)) {
                    MessageUtils.send(player, Lang.NO_MUSIC_PLAYING);
                    return;
                }
                song = current;
            }
            FavoriteSongs.toggle(wrapper, song, null);
        } else {
            MessageUtils.send(sender, Lang.FAVORITE_USAGE);
        }
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String[] args) {
        if (args.length == 2 && args[0].equalsIgnoreCase("toggle")) {
            return StringUtils.tabCompletePrepare(args, 2, MusicBoxSongManager.getAllSongs().stream()
                    .filter(song -> !song.shouldUseVanillaJukeboxPlayback())
                    .map(song -> song.getName().replace(' ', '_')));
        }
        return StringUtils.tabCompletePrepare(args, Stream.of("list", "toggle"));
    }
}
