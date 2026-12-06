package com.marginallyclever.discordbot;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.audio.AudioSendHandler;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.channel.concrete.VoiceChannel;
import net.dv8tion.jda.api.managers.AudioManager;
import org.junit.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

public class DiscordBotTest {
    private static final String INVITE_URL = "https://discord.com/oauth2/authorize?client_id=bot";

    @Test
    public void inviteUrlRequestsOnlyRequiredPermissions() {
        var fixture = new Fixture();

        assertEquals(INVITE_URL, fixture.bot.getInviteUrl());
        assertArrayEquals(new Permission[]{Permission.VIEW_CHANNEL, Permission.VOICE_CONNECT, Permission.VOICE_SPEAK},
                fixture.requestedPermissions);
    }

    @Test
    public void selectionUsesIdsAndSwitchingGuildsDetachesPreviousDestination() {
        var fixture = new Fixture();
        var firstChannel = voiceChannel("first-channel", "Music");
        var secondChannel = voiceChannel("second-channel", "Music");
        var first = fixture.addGuild("first-guild", "Same name", firstChannel);
        var second = fixture.addGuild("second-guild", "Same name", secondChannel);

        assertTrue(fixture.bot.setGuild("second-guild"));
        assertEquals("second-guild", fixture.bot.getSelectedGuildId());
        assertEquals("second-channel", fixture.bot.getVoiceChannels().getFirst().id());
        assertTrue(fixture.bot.getGuilds().getFirst().toString().contains("first-guild"));

        var sendHandler = sendHandler();
        assertTrue(fixture.bot.selectVoiceChannel("second-channel", sendHandler));
        assertSame(sendHandler, second.audioState.sendingHandler);
        assertEquals("second-channel", second.audioState.openChannel.getId());

        assertTrue(fixture.bot.setGuild("first-guild"));
        assertNull(fixture.bot.getSelectedVoiceChannelId());
        assertNull(second.audioState.sendingHandler);
        assertTrue(second.audioState.closeCount > 0);

        assertTrue(fixture.bot.selectVoiceChannel("first-channel", sendHandler));
        assertTrue(fixture.bot.setGuild(null));
        assertNull(fixture.bot.getSelectedGuildId());
        assertNull(first.audioState.sendingHandler);
        assertTrue(first.audioState.closeCount > 0);
    }

    @Test
    public void optionsDisplayIdsForDuplicateNamesAndKeepNoneLabelsPlain() {
        var fixture = new Fixture();
        fixture.addGuild("first-guild", "Same name", voiceChannel("first-channel", "Music"));
        fixture.addGuild("second-guild", "Same name", voiceChannel("second-channel", "Music"));

        var guildOptions = fixture.bot.getGuilds();
        assertEquals("Same name (first-guild)", guildOptions.get(0).toString());
        assertEquals("Same name (second-guild)", guildOptions.get(1).toString());

        assertTrue(fixture.bot.setGuild("first-guild"));
        assertEquals("Music (first-channel)", fixture.bot.getVoiceChannels().getFirst().toString());
        assertTrue(fixture.bot.setGuild("second-guild"));
        assertEquals("Music (second-channel)", fixture.bot.getVoiceChannels().getFirst().toString());

        assertEquals("None", GuildOption.NONE.toString());
        assertEquals("None", VoiceChannelOption.NONE.toString());
    }

    @Test
    public void missingGuildOrChannelDoesNotSelectAnInvalidDestination() {
        var fixture = new Fixture();
        var valid = fixture.addGuild("guild", "Server", voiceChannel("channel", "Music"));

        assertFalse(fixture.bot.setGuild("missing-guild"));
        assertNull(fixture.bot.getSelectedGuildId());
        assertTrue(fixture.bot.setGuild("guild"));
        assertFalse(fixture.bot.selectVoiceChannel("missing-channel", sendHandler()));
        assertNull(fixture.bot.getSelectedVoiceChannelId());
        assertNull(valid.audioState.sendingHandler);
    }

    @Test
    public void connectionFailureDetachesHandlerAndDoesNotKeepASelectedChannel() {
        var fixture = new Fixture();
        var guild = fixture.addGuild("guild", "Server", voiceChannel("channel", "Music"));
        guild.audioState.failToOpen = true;

        assertTrue(fixture.bot.setGuild("guild"));
        assertFalse(fixture.bot.selectVoiceChannel("channel", sendHandler()));
        assertNull(fixture.bot.getSelectedVoiceChannelId());
        assertNull(guild.audioState.sendingHandler);
    }

    @Test
    public void refreshPreservesValidDestinationAndClearsRemovedChannelOrGuild() {
        var fixture = new Fixture();
        var channel = voiceChannel("channel", "Music");
        var guild = fixture.addGuild("guild", "Server", channel);

        assertTrue(fixture.bot.setGuild("guild"));
        assertTrue(fixture.bot.selectVoiceChannel("channel", sendHandler()));
        fixture.bot.refreshGuilds();
        assertEquals("guild", fixture.bot.getSelectedGuildId());
        assertEquals("channel", fixture.bot.getSelectedVoiceChannelId());

        fixture.addGuild("new-guild", "New Server");
        assertTrue(fixture.bot.refreshGuilds().stream().anyMatch(option -> option.id().equals("new-guild")));

        guild.channels.clear();
        fixture.bot.refreshGuilds();
        assertEquals("guild", fixture.bot.getSelectedGuildId());
        assertNull(fixture.bot.getSelectedVoiceChannelId());
        assertNull(guild.audioState.sendingHandler);

        assertTrue(fixture.bot.selectVoiceChannel("", sendHandler()));
        guild.channels.add(channel);
        assertTrue(fixture.bot.selectVoiceChannel("channel", sendHandler()));
        fixture.guilds.clear();
        assertTrue(fixture.bot.refreshGuilds().isEmpty());
        assertNull(fixture.bot.getSelectedGuildId());
        assertNull(guild.audioState.sendingHandler);
    }

    private static AudioSendHandler sendHandler() {
        return proxy(AudioSendHandler.class, (proxy, method, args) -> defaultValue(method.getReturnType()));
    }

    private static VoiceChannel voiceChannel(String id, String name) {
        return proxy(VoiceChannel.class, (proxy, method, args) -> switch (method.getName()) {
            case "getId" -> id;
            case "getName" -> name;
            default -> defaultValue(method.getReturnType());
        });
    }

    private static Object defaultValue(Class<?> returnType) {
        if (!returnType.isPrimitive() || returnType == void.class) return null;
        if (returnType == boolean.class) return false;
        if (returnType == char.class) return '\0';
        if (returnType == byte.class) return (byte) 0;
        if (returnType == short.class) return (short) 0;
        if (returnType == int.class) return 0;
        if (returnType == long.class) return 0L;
        if (returnType == float.class) return 0f;
        if (returnType == double.class) return 0d;
        return null;
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "toString" -> type.getSimpleName() + " test double";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                };
            }
            return handler.invoke(proxy, method, args);
        });
    }

    private static class Fixture {
        private final List<Guild> guilds = new ArrayList<>();
        private Permission[] requestedPermissions;
        private final DiscordBot bot;

        private Fixture() {
            JDA jda = proxy(JDA.class, (proxy, method, args) -> switch (method.getName()) {
                case "getInviteUrl" -> {
                    requestedPermissions = (Permission[]) args[0];
                    yield INVITE_URL;
                }
                case "getGuilds" -> guilds;
                default -> defaultValue(method.getReturnType());
            });
            bot = new DiscordBot(DiscordBotTest.class, jda);
        }

        private TestGuild addGuild(String id, String name, VoiceChannel... voiceChannels) {
            var channels = new ArrayList<>(List.of(voiceChannels));
            var audioState = new AudioState();
            AudioManager audioManager = proxy(AudioManager.class, (proxy, method, args) -> {
                switch (method.getName()) {
                    case "setSendingHandler" -> audioState.sendingHandler = (AudioSendHandler) args[0];
                    case "openAudioConnection" -> {
                        if (audioState.failToOpen) throw new IllegalStateException("Connection failed");
                        audioState.openChannel = (VoiceChannel) args[0];
                    }
                    case "closeAudioConnection" -> audioState.closeCount++;
                }
                return defaultValue(method.getReturnType());
            });
            Guild guild = proxy(Guild.class, (proxy, method, args) -> switch (method.getName()) {
                case "getId" -> id;
                case "getName" -> name;
                case "getVoiceChannels" -> channels;
                case "getAudioManager" -> audioManager;
                default -> defaultValue(method.getReturnType());
            });
            guilds.add(guild);
            return new TestGuild(channels, audioState);
        }
    }

    private static class AudioState {
        private AudioSendHandler sendingHandler;
        private VoiceChannel openChannel;
        private int closeCount;
        private boolean failToOpen;
    }

    private record TestGuild(List<VoiceChannel> channels, AudioState audioState) {}
}