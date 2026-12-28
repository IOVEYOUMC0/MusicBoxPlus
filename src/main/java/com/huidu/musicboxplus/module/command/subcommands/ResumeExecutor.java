package com.huidu.musicboxplus.module.command.subcommands;

import com.huidu.musicboxplus.common.lang.Lang;
import com.huidu.musicboxplus.common.utils.MessageUtils;
import com.huidu.musicboxplus.common.utils.StringUtils;
import com.huidu.musicboxplus.core.playback.ResumePlaybackService;
import com.huidu.musicboxplus.module.command.SubCommand;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.stream.Stream;

public final class ResumeExecutor implements SubCommand {
    @Override
    public void execute(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            MessageUtils.send(sender, Lang.ONLY_PLAYERS);
            return;
        }
        if (args.length == 1 && ("on".equalsIgnoreCase(args[0]) || "off".equalsIgnoreCase(args[0]))) {
            ResumePlaybackService.setEnabled(player, "on".equalsIgnoreCase(args[0]));
        } else if (args.length > 1 || (args.length == 1 && !"status".equalsIgnoreCase(args[0]))) {
            MessageUtils.send(sender, Lang.COMMAND_HELP_RESUME);
            return;
        }
        MessageUtils.send(player, ResumePlaybackService.isEnabled(player) ? Lang.RESUME_ENABLED : Lang.RESUME_DISABLED);
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String[] args) {
        return args.length <= 1 ? StringUtils.tabCompletePrepare(args, Stream.of("on", "off", "status")) : List.of();
    }
}
