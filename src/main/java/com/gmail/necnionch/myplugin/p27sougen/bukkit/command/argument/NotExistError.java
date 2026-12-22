package com.gmail.necnionch.myplugin.p27sougen.bukkit.command.argument;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.command.Command;

public class NotExistError extends Command.CommandError {

    private final Class<?> argType;
    private final String input;

    public NotExistError(Class<?> argType, String input) {
        super(null);
        this.argType = argType;
        this.input = input;
    }

    public Class<?> getArgType() {
        return argType;
    }

    public String getInput() {
        return input;
    }
}
