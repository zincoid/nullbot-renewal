package com.zincoid.nullbot.core.bot.command.builtin.content;

import com.zincoid.nullbot.api.cmd.Cmd;
import com.zincoid.nullbot.api.cmd.CmdArgs;
import com.zincoid.nullbot.api.cmd.CmdContext;
import com.zincoid.nullbot.api.cmd.CmdException;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.http.HttpService;
import com.zincoid.nullbot.api.i18n.CmdText;
import com.zincoid.nullbot.api.input.InputOperations;
import com.zincoid.nullbot.api.model.BizType;
import com.zincoid.nullbot.api.model.Language;
import com.zincoid.nullbot.core.bot.account.BotNameResolver;
import com.zincoid.nullbot.core.module.content.FileService;
import com.zincoid.nullbot.core.module.content.QuoteService;
import com.zincoid.nullbot.core.module.i18n.Text;
import com.zincoid.nullbot.core.platform.persistence.mapper.FileMapper;
import com.zincoid.nullbot.core.platform.persistence.mapper.QuoteMapper;
import com.zincoid.nullbot.core.platform.persistence.po.File;
import com.zincoid.nullbot.core.platform.persistence.po.Quote;
import com.zincoid.nullbot.core.platform.storage.FileStorage;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import com.zincoid.nullbot.spi.model.MsgContent;
import com.zincoid.nullbot.spi.model.MsgDetail;
import com.zincoid.nullbot.spi.port.BotClient;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ContentCmdTests {

    private final FileMapper files = mock(FileMapper.class);
    private final QuoteMapper quotes = mock(QuoteMapper.class);
    private final FileStorage storage = mock(FileStorage.class);
    private final FileService fileService = new FileService(files, storage, mock(HttpService.class));
    private final QuoteService quoteService = new QuoteService(quotes);
    private final DeleteCmd delete = new DeleteCmd(fileService, quoteService);
    private final BotClient client = mock(BotClient.class);
    private final GroupMsgEvent event = new GroupMsgEvent(
            "bot", "room", "user", "id", "Admin", MsgContent.of(""), false);

    @Test
    void saveAttributesAReplyToTheSpeakerInsteadOfTheCollector() {
        var save = new SaveCmd(mock(BotNameResolver.class), fileService, quoteService);
        var reply = new GroupMsgEvent("bot", "room", "user", "id", "Admin",
                MsgContent.builder().reply("source").text("#Save").build(), false);
        var ctx = new CmdContext(client, mock(InputOperations.class), reply, save, List.of(), Language.ZH, true);
        String text = "  first\n" + "好".repeat(1001);
        when(client.getMsg("source")).thenReturn(new MsgDetail("source", "007", "Alice", MsgContent.of(text)));
        when(quotes.insert(any(Quote.class))).thenAnswer(call -> {
            Quote quote = call.getArgument(0);
            assertThat(quote.getAuthorId()).isEqualTo("007");
            assertThat(quote.getAuthorName()).isEqualTo("Alice");
            assertThat(quote.getText()).isEqualTo(text);
            quote.setId(42L);
            return 1;
        });

        save.run(ctx, reply, CmdArgs.of(ctx.params()));
        verify(client).sendGroupMsg("room", MsgContent.of(ctx.text(Text.QUOTE_SAVED, 42L)));
    }

    @Test
    void deleteChecksTheStoredTypeInOneLookup() {
        when(files.selectById(42L)).thenReturn(File.builder().type(BizType.AUDIO).stored("song").build());
        when(files.deleteById(42L)).thenReturn(1);

        var ctx = run(delete, "AUD");

        verify(files).selectById(42L);
        verify(storage).deleteAfterCommit("song");
        verify(client).sendGroupMsg("room", MsgContent.of(ctx.text(Text.AUDIO_DELETED, 42L)));
    }

    @Test
    void typeMismatchLeavesFileAndRowIntact() {
        when(files.selectById(42L)).thenReturn(File.builder().type(BizType.VIDEO).build());

        assertThatThrownBy(() -> run(delete, "img"))
                .isInstanceOfSatisfying(CmdException.class, e -> assertThat(e.kind()).isEqualTo(CmdException.Kind.WARN))
                .hasMessage(Text.TYPE_MISMATCH.of(Language.ZH, 42L));
        verify(files, never()).deleteById(42L);
        verifyNoInteractions(storage, client);
    }

    @Test
    void deleteLocalizesMissingRowsWithoutHidingBackendFailures() {
        assertThatThrownBy(() -> run(delete, "quot")).isInstanceOf(CmdException.class)
                .hasMessage(CmdText.QUOTE_NOT_FOUND.of(Language.ZH, 42L));
        verify(quotes).deleteById(42L);
        verify(quotes, never()).selectById(42L);
        assertThatThrownBy(() -> run(delete, "vid")).isInstanceOf(CmdException.class)
                .hasMessage(Text.FILE_NOT_FOUND.of(Language.ZH, 42L));

        var failure = BotException.internal("database detail");
        when(files.selectById(42L)).thenThrow(failure);
        assertThatThrownBy(() -> run(delete, "vid")).isSameAs(failure);
        verifyNoInteractions(storage, client);
    }

    @Test
    void getSendsTheCorrespondingMediaSegment() {
        var get = new GetCmd(fileService, quoteService);
        when(files.selectById(42L)).thenReturn(File.builder().type(BizType.IMAGE).stored("a").build(),
                File.builder().type(BizType.AUDIO).stored("b").build(),
                File.builder().type(BizType.VIDEO).stored("c").build());
        when(storage.uri("a")).thenReturn("file:///a");
        when(storage.uri("b")).thenReturn("file:///b");
        when(storage.uri("c")).thenReturn("file:///c");

        run(get, "IMG");
        run(get, "aud");
        run(get, "vid");

        verify(client).sendGroupMsg("room", MsgContent.builder().image("file:///a").build());
        verify(client).sendGroupMsg("room", MsgContent.builder().voice("file:///b").build());
        verify(client).sendGroupMsg("room", MsgContent.builder().video("file:///c").build());
    }

    private CmdContext run(Cmd cmd, String type) {
        var ctx = new CmdContext(client, mock(InputOperations.class), event, cmd,
                List.of(type, "42"), Language.ZH, true);
        cmd.run(ctx, event, CmdArgs.of(ctx.params()));
        return ctx;
    }
}
