# DiscordDND
 My Discord DND personal assistant.
```
!help : This message
!image : A helpful image for people new to DND.
!set S W : Set attribute S to W
!add S W : Add W to attribute S
!sub S W : Subtract W from attribute S
!get S : Show my attribute S
!roll [a][d(b)][kc]\[+/-e] : Show result of rolling
  ...'b' sided dice 'a' times (default 1)
  ...keeping 'c' of them (default all, negative number for keeping worst dice)
  ...and adding 'e' (default 0).
  [parts in braces are optional]
  example: !r 5d20k-2+5 rolls 5 d20s, sums the worst two, and adds 5.
!st S : Roll a Saving Throw for a given attribute S
!save : Save your attributes for next time.

S is a string (text), W is a whole number. Stuff [in brackets] is optional.

Many attributes have abbreviations - for example, i or int will both equal intelligence.
```

# MusicStreamer

A simple music streamer for Discord. Drag and drop music files into the window, wipe 
the progress bar to seek/scratch.

**Please note that if you stream copyrighted music you are liable for any legal consequences.**

On first launch, enter the Discord bot token. Use **Invite bot** to open the bot's
Discord authorization page and add it to another server. The invite requests view,
connect, and speak permissions. If a browser cannot be opened, the app displays a
copyable invite link.

After inviting the bot, click **Refresh** to update the server list. Select a server
and voice channel to route the current music there; the server and channel IDs are
shown to distinguish duplicate names. Select **None** for either control to leave
the voice channel. Changing destinations does not clear the current track or queue.
