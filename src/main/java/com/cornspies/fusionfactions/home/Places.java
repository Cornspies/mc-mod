package com.cornspies.fusionfactions.home;

import java.util.SortedMap;

import net.minecraft.network.chat.Component;

// Places with names that a player can go to: homes (Homes) or the server's warps (Warps). HomeTrip takes them there.
interface Places {
    SortedMap<String, Home> all();

    // The player is there now.
    void arrived();

    // What they read if there is no room to stand there any more, or no such dimension.
    Component blocked();

    // The keys of everything else they read on the way start with this. The first argument is the place's name.
    String tripTexts();
}
