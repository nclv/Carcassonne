# Play with friends over the internet

One person hosts the game and up to four others join from their own computers. Nobody needs to open a port or know an IP address: everybody connects to a small relay on the internet, and the game is encrypted between the host and each player, so the relay cannot read it. To run your own relay, see [Deploy the relay](deploy-the-relay.md). How it is secured is in [How remote play works and how it is secured](../explanation/multiplayer-security.md).

You need the address of a relay, for example `carcassonne-relay.example.workers.dev`. The field is filled in with the relay that you used last. If the relay asks for an access key, the host needs it too; players never do.

## Host a game

1. In **Options > Player Settings**, leave **AI player** unticked for every player who will join from another computer. Player 1 always plays on the host's computer, and computer players stay on the host's computer.
2. Open **Multiplayer > Host a Game...** in the menu.
3. Type the address of the relay. If player 1 still has the default name, it is filled in with the name you used last, or with the name of your computer account; change it if you like, other players see it. In the list of players who join from another computer, keep ticked the ones that will. If the relay asks for an access key, tick **This relay asks for an access key** and enter it. The key is kept on your computer, without encryption, only if you also tick **Remember the access key on this computer**.
4. Press **Connect**. Each player who joins from another computer gets a card with a code of three words, such as `amber-fox-river`.
5. Tell each player their code, by voice or in a message. The code is not a secret.
6. When a player types their code, a window opens on your computer: **Someone wants to join**. Ask that player to read you the three words on their screen, and type what you hear. The button **Let them in** works only when the words are the same.
7. When everybody has joined, press **Start the game**.

If a player cannot call you, press **Show the secure long code** on their card and send that code to that player only, in a private message. The long code needs no approval and is a secret: anybody who has it can take that seat.

You can stop at any time with **Stop hosting**. If you stop hosting or close the game, the players are disconnected.

## Join a game

1. Open **Multiplayer > Join a Game...** in the menu.
2. Type the three-word code that the host gave you, your name, and the address of the relay (the host tells you). If the host sent a long code, paste it instead; the relay address is inside it.
3. A window shows three other words. Read them aloud to the host. The host types them, and the game opens when the host lets you in.

If the window does not open, check the code and the relay address; the messages in the game say which one is wrong.

## During the game

- The chat below the board shows what the players write. Type a message and press Enter. Names and messages are shown as plain text.
- A player who loses the connection can come back with the long code, even in the middle of the game. While the player is away, a computer plays the seat, and the chat says so. The player plays again from the next turn on.
- Only the host starts, saves and ends the game.

## When something does not work

| Message | What to do |
|---|---|
| Could not reach the relay | Check the address and your internet connection. On some company or school networks a program must trust an extra certificate; ask who runs the network |
| This relay asks for an access key | Tick **This relay asks for an access key** in the host window and enter the key that the relay owner gave you |
| The relay is busy. Try again in a minute | The relay limits how fast one address can make games and look up codes; wait a minute |
| No game has this code | Check the three words, or ask the host for a new code. A code is valid for 2 hours |
| The connection to the relay was lost | Everybody has to join again; the host opens a new game |
