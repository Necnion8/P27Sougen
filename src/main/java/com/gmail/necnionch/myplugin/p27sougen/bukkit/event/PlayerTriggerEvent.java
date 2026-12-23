package com.gmail.necnionch.myplugin.p27sougen.bukkit.event;

import com.gmail.necnionch.myplugin.p27sougen.bukkit.badge.trigger.Trigger;
import com.gmail.necnionch.myplugin.p27sougen.bukkit.sougen.SougenMap;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

public class PlayerTriggerEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();
    private final Player player;
    private final Trigger trigger;
    private final SougenMap map;
    private boolean cancelled;

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }


    public PlayerTriggerEvent(Player player, Trigger trigger, SougenMap map) {
        this.player = player;
        this.trigger = trigger;
        this.map = map;
    }

    public Player getPlayer() {
        return player;
    }

    public Trigger getTrigger() {
        return trigger;
    }

    public SougenMap getPlayerMap() {
        return map;
    }

    @Override
    public void setCancelled(boolean cancelled) {
        this.cancelled = cancelled;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

}
