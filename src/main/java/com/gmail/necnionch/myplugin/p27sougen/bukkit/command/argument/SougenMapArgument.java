package com.gmail.necnionch.myplugin.p27sougen.bukkit.command.argument;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.command.Command;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenManager;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenMap;
import com.google.common.collect.Sets;

import java.util.HashSet;
import java.util.Optional;
import java.util.stream.Stream;

public class SougenMapArgument extends Command.Argument<SougenMapArgument.Result> {

    private final SougenManager manager;
    private final boolean allowAll;

    public SougenMapArgument(SougenManager manager, boolean allowAll) {
        this.manager = manager;
        this.allowAll = allowAll;
    }

    @Override
    public Result execute(Command.Context context, String input) {
        if (allowAll && "*".equalsIgnoreCase(input)) {
            return Result.ALL;
        }
        return Optional.ofNullable(manager.getMaps().get(input))
                .map(Result.Select::new)
                .orElseThrow(() -> new NotExistError(SougenMap.class, input));
    }

    @Override
    public Stream<String> completeEntries(Command.Context context, String input) {
        if (allowAll) {
            HashSet<String> result = Sets.newHashSet(manager.getMaps().keySet());
            result.add("*");
            return result.stream();
        }
        return manager.getMaps().keySet().stream();
    }


    public interface Result {

        Result ALL = new Result() {
            @Override
            public boolean all() {
                return true;
            }
        };

        record Select(SougenMap map) implements Result {
            @Override
            public SougenMap selected() {
                return map;
            }
        }

        default boolean all() {
            return false;
        }

        default SougenMap selected() {
            throw new IllegalArgumentException();
        }

    }

}
