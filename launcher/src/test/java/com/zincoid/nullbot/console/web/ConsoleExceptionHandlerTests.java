package com.zincoid.nullbot.console.web;

import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.console.controller.FileController;
import com.zincoid.nullbot.core.module.content.FileService;
import com.zincoid.nullbot.spi.SpiException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.stream.Stream;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ConsoleExceptionHandlerTests {

    @ParameterizedTest
    @MethodSource("failures")
    void knownFailuresKeepTheirStatusAndMessage(RuntimeException failure, int code) throws Exception {
        FileService files = mock(FileService.class);
        when(files.find(1L)).thenThrow(failure);
        var mvc = MockMvcBuilders.standaloneSetup(new FileController(files))
                .setControllerAdvice(new ConsoleExceptionHandler())
                .build();

        mvc.perform(get("/console/files/1/content"))
                .andExpect(status().is(code))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(code))
                .andExpect(jsonPath("$.detail").value(failure.getMessage()));
    }

    private static Stream<Arguments> failures() {
        return Stream.of(
                Arguments.of(BotException.invalid("Invalid name"), 400),
                Arguments.of(BotException.notFound("File missing"), 404),
                Arguments.of(BotException.conflict("File exists"), 409),
                Arguments.of(BotException.internal("Cannot read plugin config"), 500),
                Arguments.of(BotException.external("Download failed"), 502),
                Arguments.of(BotException.unavailable("Bot offline"), 503),
                Arguments.of(SpiException.invalid("Invalid ID"), 400),
                Arguments.of(SpiException.unsupported("sendGroupMsg"), 501),
                Arguments.of(SpiException.failure("Adapter disconnected"), 502));
    }
}
