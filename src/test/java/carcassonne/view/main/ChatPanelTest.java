package carcassonne.view.main;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import carcassonne.multiplayer.Chat;
import carcassonne.settings.GameSettings;

class ChatPanelTest {
    private ChatPanel openChat() {
        ChatPanel chat = new ChatPanel(new GameSettings());
        chat.connect(_ -> {
        });
        return chat;
    }

    @Test
    void anOpenChatHasNothingUnread() {
        ChatPanel chat = openChat();
        chat.append(Chat.GAME, "somebody left");
        chat.append(1, "hello");
        assertTrue(chat.isExpanded());
        assertEquals(0, chat.unreadCount());
    }

    @Test
    void aFoldedChatCountsTheMessagesThatArriveAndOpeningItClearsThem() {
        ChatPanel chat = openChat();
        chat.setExpanded(false);
        chat.append(1, "hello");
        chat.append(Chat.HOST, "ready?");
        chat.append(Chat.GAME, "somebody left");
        assertFalse(chat.isExpanded());
        assertEquals(3, chat.unreadCount());
        chat.setExpanded(true);
        assertEquals(0, chat.unreadCount());
    }

    @Test
    void aNewGameOpensAFoldedChat() {
        ChatPanel chat = openChat();
        chat.setExpanded(false);
        chat.append(1, "hello");
        chat.connect(_ -> {
        });
        assertTrue(chat.isExpanded());
        assertEquals(0, chat.unreadCount());
    }
}
