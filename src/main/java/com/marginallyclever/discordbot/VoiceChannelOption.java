package com.marginallyclever.discordbot;

public record VoiceChannelOption(String id, String name) {
    public static final VoiceChannelOption NONE = new VoiceChannelOption("", "None");

    public boolean isNone() {
        return id.isEmpty();
    }

    @Override
    public String toString() {
        return isNone() ? name : name + " (" + id + ")";
    }
}
