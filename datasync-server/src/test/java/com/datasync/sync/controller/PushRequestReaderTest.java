package com.datasync.sync.controller;

import com.datasync.sync.config.SyncProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class PushRequestReaderTest {
    private final PushRequestReader reader = new PushRequestReader(new SyncProperties(2, 128), new ObjectMapper());

    @Test
    void enforcesTheByteLimitEvenWithoutContentLength() {
        var request = spy(new MockHttpServletRequest());
        request.setContent(" ".repeat(129).getBytes(StandardCharsets.UTF_8));
        when(request.getContentLengthLong()).thenReturn(-1L);
        assertThatThrownBy(() -> reader.read(request)).isInstanceOfSatisfying(ResponseStatusException.class,
                failure -> assertThat(failure.getStatusCode()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE));
    }

    @Test
    void requiresAnExactEnvelopeAndRejectsTrailingJson() {
        String valid = "{\"deviceId\":\"00000000-0000-0000-0000-000000000001\",\"operations\":[null]}";
        var request = new MockHttpServletRequest();
        request.setContent(valid.getBytes(StandardCharsets.UTF_8));
        assertThat(reader.read(request).operations()).hasSize(1);
        for (String invalid : new String[] {valid + " {}", valid.replace("[null]", "[0,1,2]"),
                valid.replace("[null]", "[]"), valid.replace("\"operations\"", "\"wrong\"")}) {
            var broken = new MockHttpServletRequest();
            broken.setContent(invalid.getBytes(StandardCharsets.UTF_8));
            assertThatThrownBy(() -> reader.read(broken)).isInstanceOfSatisfying(ResponseStatusException.class,
                    failure -> assertThat(failure.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        }
    }
}
