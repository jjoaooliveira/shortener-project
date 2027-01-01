package com.jjoaooliveira.shortener.click.usecase;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import com.jjoaooliveira.shortener.click.domain.Clicks;

class DeleteExpiredClicksTest {
    private final Clicks clicks = mock();
    private final DeleteExpiredClicks deleteExpiredClicks =
        new DeleteExpiredClicks(clicks, new ClickProperties(Duration.ofDays(400)));

    @Test
    void shouldContinueUntilABatchIsNotFull() {
        // Arrange
        when(clicks.deleteBatchBefore(any(), eq(DeleteExpiredClicks.BATCH_SIZE)))
            .thenReturn(DeleteExpiredClicks.BATCH_SIZE, DeleteExpiredClicks.BATCH_SIZE, 1);

        // Act
        deleteExpiredClicks.execute();

        // Assert
        verify(clicks, times(3)).deleteBatchBefore(any(), eq(DeleteExpiredClicks.BATCH_SIZE));
    }
}
