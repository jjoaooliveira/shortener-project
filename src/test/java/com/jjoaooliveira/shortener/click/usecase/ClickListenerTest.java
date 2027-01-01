package com.jjoaooliveira.shortener.click.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import com.jjoaooliveira.shortener.resource.usecase.ResourceAccessed;

@Timeout(20)
@ExtendWith(OutputCaptureExtension.class)
class ClickListenerTest {
    private static final ResourceAccessed ACCESS =
        new ResourceAccessed(1L, Instant.EPOCH, "https://example.com/private", "secret-agent");

    private final RecordClick recordClick = mock();
    private final ClickListener listener = new ClickListener(recordClick);

    @Test
    void shouldRecordTheQueueBeforeClosing() {
        // Arrange
        for (int i = 0; i < 100; i++) {
            listener.onAccess(ACCESS);
        }

        // Act
        listener.close();

        // Assert
        verify(recordClick, times(100)).execute(ACCESS);
    }

    @Test
    void shouldKeepRecordingAfterAFailure(CapturedOutput output) {
        // Arrange
        doThrow(new IllegalStateException("secret-agent")).doNothing().when(recordClick).execute(any());

        // Act
        listener.onAccess(ACCESS);
        listener.onAccess(ACCESS);
        listener.close();

        // Assert
        verify(recordClick, times(2)).execute(ACCESS);
        assertThat(output).contains("1 click(s) not recorded").doesNotContain("secret-agent", "private");
    }

    @Test
    void shouldDiscardWithoutAWarningForEachClickWhenTheQueueIsFull(CapturedOutput output) throws Exception {
        // Arrange
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        doAnswer(call -> {
            started.countDown();
            release.await();
            return null;
        }).when(recordClick).execute(any());
        listener.onAccess(ACCESS);
        started.await();

        // Act
        for (int i = 0; i < ClickListener.QUEUE_CAPACITY + 50; i++) {
            listener.onAccess(ACCESS);
        }
        release.countDown();
        listener.close();

        // Assert
        verify(recordClick, times(ClickListener.QUEUE_CAPACITY + 1)).execute(ACCESS);
        // The first one, and the others together when closing.
        assertThat(output.getOut().split("not recorded", -1)).hasSize(3);
        assertThat(output).contains("1 click(s) not recorded;", "49 click(s) not recorded before the shutdown");
    }

    @Test
    void shouldIgnoreAccessesAfterClosing() {
        // Arrange
        listener.close();

        // Act
        listener.onAccess(ACCESS);

        // Assert
        verify(recordClick, times(0)).execute(any());
    }
}
