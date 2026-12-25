package com.gmail.necnionch.myplugin.p27sougen.bukkit;

import org.bukkit.permissions.Permission;

public interface SougenPerms {
    interface Item {
        Permission ADMIN = new Permission("p27sougen.item.admin");

        interface Bypass {
            Permission TOGGLE_REQUIRES = new Permission("p27sougen.item.bypass.toggle.requires");
            Permission TOGGLE_COOLTIME = new Permission("p27sougen.item.bypass.toggle.cooltime");
        }
    }
}
