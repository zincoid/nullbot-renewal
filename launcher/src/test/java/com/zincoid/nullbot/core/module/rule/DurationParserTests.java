package com.zincoid.nullbot.core.module.rule;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class DurationParserTests {

    @Test
    void acceptsPositiveMinutesHoursAndDays() {
        assertThat(DurationParser.parse(" 12M ")).isEqualTo(Duration.ofMinutes(12));
        assertThat(DurationParser.parse("2h")).isEqualTo(Duration.ofHours(2));
        assertThat(DurationParser.parse("1d")).isEqualTo(Duration.ofDays(1));
    }

    @Test
    void rejectsUnknownUnitsNonPositiveValuesAndOverflow() {
        assertThat(DurationParser.parse(null)).isNull();
        assertThat(DurationParser.parse("10s")).isNull();
        assertThat(DurationParser.parse("0m")).isNull();
        assertThat(DurationParser.parse("-1h")).isNull();
        assertThat(DurationParser.parse(Long.MAX_VALUE + "d")).isNull();
        assertThat(DurationParser.parse("99999999999999999999999m")).isNull();
    }
}
