package messenger.backend.services;

import messenger.backend.dtos.ChatCreated;
import messenger.backend.dtos.MessageDto;
import messenger.backend.exceptions.repostitories.ReposException;
import messenger.backend.exceptions.repostitories.NoSuchMessageException;
import messenger.backend.exceptions.repostitories.NoSuchUserException;
import messenger.backend.exceptions.services.DatabaseException;
import messenger.backend.generated.model.Chat;
import messenger.backend.generated.model.ChatListResponse;
import messenger.backend.generated.model.ChatSummary;
import messenger.backend.generated.model.CreateChatRequest;
import messenger.backend.generated.model.MessagePage;
import messenger.backend.generated.model.UserSummary;
import messenger.backend.repositories.ChatMembersRepository;
import messenger.backend.repositories.ChatsRepository;
import messenger.backend.repositories.MessagesRepository;
import messenger.backend.repositories.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChatServiceTest {

    @Mock
    private ChatsRepository chatsRepository;

    @Mock
    private ChatMembersRepository chatMembersRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private MessagesRepository messagesRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private ChatService chatService;

    @BeforeEach
    void setUp() {
        chatService = new ChatService(
                chatsRepository,
                chatMembersRepository,
                userRepository,
                messagesRepository,
                eventPublisher
        );
    }

    //TODO: тесты на кидание DatabaseException,
    // который кидается после NoSuchUserException/NoSuchMessageException/NoSuchChatException
    // для 3 методов класса

    @Test
    void createChat_validRequest_returnsCreatedChat() throws SQLException, ReposException {

        long creatorId = 1L;
        long memberId = 2L;
        long chatId = 10L;

        CreateChatRequest request = new CreateChatRequest(memberId);

        UserSummary creator = new UserSummary(creatorId, "creator");
        UserSummary member = new UserSummary(memberId, "member");

        when(chatsRepository.insertNewChatReturnsChatID()).thenReturn(chatId);
        when(userRepository.getUserSummaryByID(creatorId)).thenReturn(creator);
        when(userRepository.getUserSummaryByID(memberId)).thenReturn(member);

        Chat result = chatService.createChat(request, creatorId);

        assertEquals(chatId, result.getId());
        List<UserSummary> expected = List.of(creator, member);
        assertEquals(expected, result.getMembers());
        verify(chatMembersRepository).insertNewChatMember(chatId, creatorId);
        verify(chatMembersRepository).insertNewChatMember(chatId, memberId);
        verify(eventPublisher).publishEvent(new ChatCreated(result));
    }

    @Test
    void getChatMessages_moreMessagesThanLimit_returnsPageWithCursor() throws SQLException {
        long chatId = 10L;
        long userId = 1L;
        int limit = 2;

        MessageDto newestMessage = new MessageDto(3L, chatId, userId, "newestMessage", Timestamp.from(Instant.parse("2026-08-24T12:02:00Z")));
        MessageDto middleMessage = new MessageDto(2L, chatId, 2L, "middleMessage", Timestamp.from(Instant.parse("2026-08-24T12:01:00Z")));
        MessageDto oldestMessage = new MessageDto(1L, chatId, userId, "oldestMessage", Timestamp.from(Instant.parse("2026-08-24T12:00:00Z")));

        when(messagesRepository.getLastNMessagesInTheChat(limit + 1, chatId))
                .thenReturn(List.of(newestMessage, middleMessage, oldestMessage));

        MessagePage result = chatService.getChatMessages(chatId, null, limit);

        assertEquals(2, result.getItems().size());
        assertEquals(3L, result.getItems().getFirst().getId());
        assertEquals(2L, result.getItems().getLast().getId());
        assertEquals(2L, result.getNextBeforeMessageId());

    }

    @Test
    void getChatMessages_messagesCountEqualsLimit_returnsPageWithNullCursor() throws SQLException {
        long chatId = 10L;
        long userId = 1L;
        int limit = 3;

        MessageDto newestMessage = new MessageDto(3L, chatId, userId, "newestMessage", Timestamp.from(Instant.parse("2026-08-24T12:02:00Z")));

        MessageDto middleMessage = new MessageDto(2L, chatId, 2L, "middleMessage", Timestamp.from(Instant.parse("2026-08-24T12:01:00Z")));

        MessageDto oldestMessage = new MessageDto(1L, chatId, userId, "oldestMessage", Timestamp.from(Instant.parse("2026-08-24T12:00:00Z")));

        when(messagesRepository.getLastNMessagesInTheChat(limit + 1, chatId))
                .thenReturn(List.of(newestMessage, middleMessage, oldestMessage));

        MessagePage result = chatService.getChatMessages(chatId, null, limit);

        assertEquals(3, result.getItems().size());
        assertEquals(3L, result.getItems().getFirst().getId());
        assertEquals(2L, result.getItems().get(1).getId());
        assertEquals(1L, result.getItems().getLast().getId());
        assertNull(result.getNextBeforeMessageId());
    }

    @Test
    void getChatMessagesBefore_messagesCountEqualsLimit_returnsPageWithNullCursor() throws SQLException, NoSuchMessageException {
        long chatId = 10L;
        long userId = 1L;
        int limit = 2;
        long beforeId = 3L;

        MessageDto newestMessage = new MessageDto(3L, chatId, userId, "newestMessage", Timestamp.from(Instant.parse("2026-08-24T12:02:00Z")));
        MessageDto middleMessage = new MessageDto(2L, chatId, 2L, "middleMessage", Timestamp.from(Instant.parse("2026-08-24T12:01:00Z")));
        MessageDto oldestMessage = new MessageDto(1L, chatId, userId, "oldestMessage", Timestamp.from(Instant.parse("2026-08-24T12:00:00Z")));

        when(messagesRepository.getNMessagesInTheChatBeforeMessageWithID(limit + 1, chatId, newestMessage.id()))
                .thenReturn(List.of(middleMessage, oldestMessage));
        when(messagesRepository.getMessageById(beforeId))
                .thenReturn(newestMessage);

        MessagePage result = chatService.getChatMessages(chatId, beforeId, limit);

        assertEquals(2, result.getItems().size());
        assertEquals(2L, result.getItems().getFirst().getId());
        assertEquals(1L, result.getItems().getLast().getId());
        assertNull(result.getNextBeforeMessageId());
    }

    @Test
    void getChats_userHasChats_returnsCorrectSummaries() throws SQLException, NoSuchUserException {
        long userId = 1L;
        long firstMemberId = 2L;
        long secondMemberId = 3L;
        long firstChatId = 10L;
        long secondChatId = 20L;

        UserSummary user = new UserSummary(userId, "current-user");
        UserSummary firstMember = new UserSummary(firstMemberId, "first-member");
        UserSummary secondMember = new UserSummary(secondMemberId, "second-member");
        MessageDto lastMessage = new MessageDto(100L, firstChatId, firstMemberId, "last message", Timestamp.from(Instant.parse("2026-08-24T12:00:00Z")));

        when(chatMembersRepository.getAllChatsOfTheMember(userId)).thenReturn(Set.of(firstChatId, secondChatId));
        when(chatMembersRepository.getAllMembersOfTheChat(firstChatId)).thenReturn(Set.of(userId, firstMemberId));
        when(chatMembersRepository.getAllMembersOfTheChat(secondChatId)).thenReturn(Set.of(userId, secondMemberId));
        when(userRepository.getUserSummariesByIDs(Set.of(userId, firstMemberId))).thenReturn(List.of(user, firstMember));
        when(userRepository.getUserSummariesByIDs(Set.of(userId, secondMemberId))).thenReturn(List.of(user, secondMember));
        when(messagesRepository.getLastNMessagesInTheChat(1, firstChatId)).thenReturn(List.of(lastMessage));
        when(messagesRepository.getLastNMessagesInTheChat(1, secondChatId)).thenReturn(List.of());

        ChatListResponse result = chatService.getChats(userId);

        assertEquals(2, result.getItems().size());

        ChatSummary firstChat = result.getItems().stream()
                .filter(chat -> chat.getId().equals(firstChatId))
                .findFirst().orElseThrow();
        ChatSummary secondChat = result.getItems().stream()
                .filter(chat -> chat.getId().equals(secondChatId))
                .findFirst().orElseThrow();


        assertThat(firstChat.getMembers()).containsExactlyInAnyOrder(user, firstMember);
        assertNotNull(firstChat.getLastMessage());

        assertEquals(lastMessage.id(), firstChat.getLastMessage().getId());
        assertEquals(lastMessage.chatID(), firstChat.getLastMessage().getChatId());
        assertEquals(lastMessage.userID(), firstChat.getLastMessage().getUserId());
        assertEquals(lastMessage.content(), firstChat.getLastMessage().getContent());
        assertEquals(lastMessage.createdAt().toInstant(), firstChat.getLastMessage().getCreatedAt().toInstant());
        assertThat(secondChat.getMembers()).containsExactlyInAnyOrder(user, secondMember);
        assertNull(secondChat.getLastMessage());
    }

    @Test
    void getChats_repositoryThrowsSQLException_throwsDatabaseException() throws SQLException {
        long userId = 1L;
        SQLException repositoryException = new SQLException("Database is unavailable");

        when(chatMembersRepository.getAllChatsOfTheMember(userId)).thenThrow(repositoryException);

        DatabaseException result = assertThrows(DatabaseException.class, () -> chatService.getChats(userId));

        assertSame(repositoryException, result.getCause());
    }
}
