package com.marginallyclever.discordbot;

public record GuildOption(String id, String name) {
    public static final GuildOption NONE = new GuildOption("", "None");

    public boolean isNone() {
        return id.isEmpty();
    }

    @Override
    public String toString() {
        return isNone() ? name : name + " (" + id + ")";
    }
}
