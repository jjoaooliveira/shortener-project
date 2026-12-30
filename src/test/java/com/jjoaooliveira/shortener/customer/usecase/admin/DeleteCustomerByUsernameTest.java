package com.jjoaooliveira.shortener.customer.usecase.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.jjoaooliveira.shortener.customer.domain.Customers;
import com.jjoaooliveira.shortener.resource.domain.Resources;
import com.jjoaooliveira.shortener.resource.usecase.ResourcePageCache;

@ExtendWith(MockitoExtension.class)
class DeleteCustomerByUsernameTest {
    private static final String USERNAME = "customer-123";

    @Mock
    private Customers customers;

    @Mock
    private Resources resources;

    @Mock
    private ResourcePageCache resourcePageCache;

    @ParameterizedTest
    @CsvSource({"0, 0, false", "0, 1, true", "3, 0, true", "3, 1, true"})
    void shouldDeleteLinksAndCustomerAndReportWhetherAnythingWasDeleted(
        int deletedLinks, long deletedCustomers, boolean expected
    ) {
        // Arrange
        when(resources.deleteAllByUsername(USERNAME)).thenReturn(deletedLinks);
        when(customers.deleteByUsername(USERNAME)).thenReturn(deletedCustomers);
        var useCase = new DeleteCustomerByUsername(customers, resources, resourcePageCache);

        // Act
        boolean result = useCase.execute(new DeleteCustomerByUsernameRequest(USERNAME));

        // Assert
        assertThat(result).isEqualTo(expected);
        verify(resourcePageCache).evict(USERNAME);
    }
}
