# XenoTools Discord Bot Privacy Policy

Last updated November 28, 2026

XenoTools is self-hosted. The person or organization running the bot in your server (the operator) manages the data described here.

## What the bot uses and keeps

- **Discord information.** The bot uses account, server, channel, and message IDs to route commands and replies. Features such as welcome messages and member counters also use member profiles, join and leave events, and server statistics.
- **Saved features.** The bot stores reminder text, delivery times and destinations, saved screenshot URLs and options, watch targets and notification settings (including webhook URLs), and server settings such as counters and welcome messages. It uses these records to run the features you or a server administrator configure.
- **Logs and cached results.** The bot logs your Discord username and ID, the server name and ID or direct-message context, and the command you ran. Command logs can include the values you entered, even when the reply is private. Avoid entering passwords or other secrets as command text. The bot also records errors for troubleshooting and caches some lookup results until they expire.

## Who receives information

Discord delivers the bot’s replies, screenshots, reminders, and alerts. Depending on the feature and settings, these may be visible in a server channel, a direct message, or the channel connected to a webhook. Discord handles its own copies under its [Privacy Policy](https://discord.com/privacy).

When you use an AI command, the configured AI provider receives your prompt. If you reply to or link a message in the same channel, the prompt can include its author and text. Attachments can contribute filenames, file links, or excerpts of their text.

Network lookups send the relevant query, such as a domain or IP address, to the resolver or lookup provider. Screenshot and monitoring features contact the target you specify. A watch repeats those checks while active.

## Retention and deletion

Use `/remind delete` to remove a pending reminder, `/screenshot delete` to remove a saved target, or `/watch delete` to remove a watch you manage. Removing the bot from a server does not automatically erase stored records. Server settings and logs can remain on the operator’s host until the operator deletes them.

To ask what data the operator holds about you, request a correction, or request deletion (including command logs), privately message the administrator who added XenoTools and ask them to forward your request to the operator. Include your Discord user ID and, if relevant, the server ID so the operator can locate your records.
