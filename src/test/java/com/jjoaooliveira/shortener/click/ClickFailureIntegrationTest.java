package com.jjoaooliveira.shortener.click;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.jjoaooliveira.shortener.IntegrationTest;
import com.jjoaooliveira.shortener.click.domain.Clicks;
import com.jjoaooliveira.shortener.resource.domain.Resource;
import com.jjoaooliveira.shortener.resource.domain.ResourceFactory;
import com.jjoaooliveira.shortener.resource.domain.Resources;
import com.jjoaooliveira.shortener.resource.usecase.ResourceAccessed;

/** Whatever happens to the click, the visitor is redirected. */
@Timeout(60)
@IntegrationTest
class ClickFailureIntegrationTest {
    private static final String ADDRESS = "https://example.com/page";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private Resources resources;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @MockitoBean
    private Clicks clicks;

    private Resource link;

    @BeforeEach
    void setUp() {
        String code = UUID.randomUUID().toString().substring(0, 8);
        link = resources.save(ResourceFactory.makeResource(code, ADDRESS, Instant.now(), "failure"));
    }

    @Test
    void shouldRedirectWhenTheClickCannotBeRecorded() throws Exception {
        // Arrange
        when(clicks.save(any())).thenThrow(new DataAccessResourceFailureException("Database is down"));

        // Act and Assert
        expectRedirect();
        verify(clicks, timeout(10_000)).save(any());
        expectRedirect();
        verify(clicks, timeout(10_000).times(2)).save(any());
    }

    @Test
    void shouldRedirectWithoutWaitingWhenTheQueueIsFull() throws Exception {
        // Arrange
        var release = new CountDownLatch(1);
        doAnswer(call -> {
            release.await();
            return null;
        }).when(clicks).save(any());

        try {
            // More than the queue holds, while the recording is stuck.
            for (int i = 0; i < 2000; i++) {
                eventPublisher.publishEvent(new ResourceAccessed(link.getId(), Instant.now(), null, null));
            }
            verify(clicks, timeout(10_000).atLeastOnce()).save(any());

            // Act and Assert
            expectRedirect();
        } finally {
            release.countDown();
        }

        // The queue is recorded afterwards.
        verify(clicks, timeout(10_000).atLeast(1000)).save(any());
    }

    private void expectRedirect() throws Exception {
        mockMvc.perform(get("/{code}", link.getCode()))
            .andExpect(status().isFound())
            .andExpect(header().string("Location", ADDRESS));
    }
}
