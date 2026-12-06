package com.marginallyclever.discordbot;

import club.minnced.discord.jdave.interop.JDaveSessionFactory;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.audio.AudioModuleConfig;
import net.dv8tion.jda.api.audio.AudioSendHandler;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.channel.concrete.VoiceChannel;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.exceptions.InvalidTokenException;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.managers.AudioManager;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.requests.GatewayIntent;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.*;
import javax.swing.event.EventListenerList;
import java.util.ArrayList;
import java.util.List;
import java.util.prefs.Preferences;

public class DiscordBot extends ListenerAdapter {
    private static final Logger logger = LoggerFactory.getLogger(DiscordBot.class);

    private final Class<?> owner;
    private JDA jda;
    private Guild guild;
    private VoiceChannel selectedVoiceChannel;
    private AudioManager audioManager;
    private final EventListenerList listeners = new EventListenerList();

    private void forgetToken() {
        logger.debug("Removing token.");
        Preferences preferences = Preferences.userNodeForPackage(owner);
        preferences.remove("token");
    }

    /**
     * Get the bot token from Preferences.  if not available, ask the user and save it to preferences.
     * @return the token or "" if the user cancels.
     */
    private String getTokenFromPreferencesOrQueryUser() {
        // read the token from preferences
        Preferences preferences = Preferences.userNodeForPackage(owner);
        String token = preferences.get("token", "");
        if(token.isEmpty()) {
            // prompt the user for the token
            token = javax.swing.JOptionPane.showInputDialog("Please enter your Discord bot token.");
            if(token == null || token.isEmpty()) {
                JOptionPane.showMessageDialog(null, "No token provided. Exiting.");
                System.exit(1);
            } else {
                preferences.put("token", token);
            }
        }
        return token;
    }

    public DiscordBot(@NotNull Class<?> owner) {
        super();
        this.owner = owner;
        // start JDA
        String token = getTokenFromPreferencesOrQueryUser();
        try {
            var daveSessionFactory = new JDaveSessionFactory();
            jda = JDABuilder.createLight(token,
                            GatewayIntent.GUILD_MEMBERS,
                            GatewayIntent.GUILD_MESSAGES,
                            GatewayIntent.DIRECT_MESSAGES,
                            GatewayIntent.MESSAGE_CONTENT,
                            GatewayIntent.GUILD_VOICE_STATES)
                    .setAudioModuleConfig(new AudioModuleConfig().withDaveSessionFactory(daveSessionFactory))
                    .addEventListeners(this)
                    .build();

            // wait for JDA to be ready
            try {
                jda.awaitReady();
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
        } catch(InvalidTokenException e) {
            forgetToken();
            jda=null;
        }
    }

    DiscordBot(@NotNull Class<?> owner, JDA jda) {
        this.owner = owner;
        this.jda = jda;
    }

    public String getInviteUrl() {
        if (jda == null) return null;
        return jda.getInviteUrl(Permission.VIEW_CHANNEL, Permission.VOICE_CONNECT, Permission.VOICE_SPEAK);
    }

    public List<GuildOption> getGuilds() {
        if (jda == null) return List.of();
        return toGuildOptions(jda.getGuilds());
    }

    public List<GuildOption> refreshGuilds() {
        if (jda == null) {
            setGuild(null);
            return List.of();
        }

        var guilds = jda.getGuilds();
        if (guild != null) {
            Guild refreshedGuild = guilds.stream()
                    .filter(candidate -> candidate.getId().equals(guild.getId()))
                    .findFirst().orElse(null);
            if (refreshedGuild == null) {
                setGuild(null);
            } else {
                guild = refreshedGuild;
                audioManager = refreshedGuild.getAudioManager();
                if (selectedVoiceChannel != null) {
                    selectedVoiceChannel = refreshedGuild.getVoiceChannels().stream()
                            .filter(channel -> channel.getId().equals(selectedVoiceChannel.getId()))
                            .findFirst().orElse(null);
                    if (selectedVoiceChannel == null) leaveVoiceChannel();
                }
            }
        }
        return toGuildOptions(guilds);
    }

    public List<VoiceChannelOption> getVoiceChannels() {
        if (guild == null) return List.of();
        var channels = new ArrayList<VoiceChannelOption>();
        guild.getVoiceChannels().forEach(channel -> channels.add(new VoiceChannelOption(channel.getId(), channel.getName())));
        return channels;
    }

    public String getSelectedGuildId() {
        return guild == null ? null : guild.getId();
    }

    public String getSelectedVoiceChannelId() {
        return selectedVoiceChannel == null ? null : selectedVoiceChannel.getId();
    }

    public boolean setGuild(String guildId) {
        if (guildId == null || guildId.isBlank()) {
            leaveVoiceChannel();
            guild = null;
            audioManager = null;
            return true;
        }

        if (jda == null) return false;
        Guild selectedGuild = jda.getGuilds().stream()
                .filter(candidate -> candidate.getId().equals(guildId))
                .findFirst().orElse(null);
        if (selectedGuild == null) {
            logger.error("Could not find guild " + guildId);
            return false;
        }

        if (guild == null || !guild.getId().equals(selectedGuild.getId())) leaveVoiceChannel();
        guild = selectedGuild;
        audioManager = selectedGuild.getAudioManager();
        return true;
    }

    public boolean selectVoiceChannel(String channelId, AudioSendHandler sendHandler) {
        if (channelId == null || channelId.isBlank()) {
            leaveVoiceChannel();
            return true;
        }
        if (guild == null || audioManager == null) return false;

        VoiceChannel channel = guild.getVoiceChannels().stream()
                .filter(candidate -> candidate.getId().equals(channelId))
                .findFirst().orElse(null);
        if (channel == null) {
            logger.error("Voice channel not found: " + channelId);
            leaveVoiceChannel();
            return false;
        }

        leaveVoiceChannel();
        try {
            audioManager.setSendingHandler(sendHandler);
            audioManager.openAudioConnection(channel);
            selectedVoiceChannel = channel;
            logger.info("Selected voice channel: " + channel.getName());
            return true;
        } catch (RuntimeException e) {
            logger.warn("Could not connect to voice channel " + channel.getId(), e);
            leaveVoiceChannel();
            return false;
        }
    }

    public void leaveVoiceChannel() {
        if (audioManager != null) {
            try {
                audioManager.setSendingHandler(null);
            } catch (RuntimeException e) {
                logger.warn("Could not detach the audio send handler", e);
            }
            try {
                audioManager.closeAudioConnection();
            } catch (RuntimeException e) {
                logger.warn("Could not close the voice connection", e);
            }
        }
        selectedVoiceChannel = null;
    }

    private List<GuildOption> toGuildOptions(List<Guild> guilds) {
        var options = new ArrayList<GuildOption>();
        guilds.forEach(item -> options.add(new GuildOption(item.getId(), item.getName())));
        return options;
    }

    @Override
    public void onMessageReceived(@NotNull MessageReceivedEvent event) {
        super.onMessageReceived(event);
        for( var ear : listeners.getListeners(MessageReceivedEventListener.class) ) {
            ear.onMessageReceived(event);
        }
    }

    public void addMessageListener(MessageReceivedEventListener listener) {
        listeners.add(MessageReceivedEventListener.class, listener);
    }

    public void removeMessageListener(MessageReceivedEventListener listener) {
        listeners.remove(MessageReceivedEventListener.class, listener);
    }
}
