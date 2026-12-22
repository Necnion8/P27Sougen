package com.gmail.necnionch.myplugin.p27sougen.bukkit.command.argument;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.command.Command;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Optional;
import java.util.stream.Stream;

public class PlayerArgument extends Command.Argument<Player> {

    @Override
    public Player execute(Command.Context context, String input) {
        return Optional.ofNullable(Bukkit.getPlayer(input))
                .orElseThrow(() -> new NotExistError(Player.class, input));
    }

    @Override
    public Stream<String> completeEntries(Command.Context context, String input) {
        return Bukkit.getOnlinePlayers().stream().map(Player::getName);
    }

}
