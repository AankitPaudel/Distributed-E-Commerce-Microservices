package com.commerceflow.product;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class ProductServiceTest {
    @Test
    void createPersistsProduct() {
        ProductRepository repository = mock(ProductRepository.class);
        ProductService service = new ProductService(repository);
        when(repository.save(any(Product.class))).thenAnswer(invocation -> {
            Product product = invocation.getArgument(0);
            product.id = 10L;
            return product;
        });

        ProductResponse response = service.create(new ProductRequest("Keyboard", "Mechanical", "Electronics", new BigDecimal("79.99"), 25));

        assertThat(response.id()).isEqualTo(10L);
        assertThat(response.name()).isEqualTo("Keyboard");
        assertThat(response.stock()).isEqualTo(25);
    }

    @Test
    void getReturnsProductResponse() {
        ProductRepository repository = mock(ProductRepository.class);
        Product product = Product.from(new ProductRequest("Mouse", "Wireless", "Electronics", new BigDecimal("39.99"), 30));
        product.id = 11L;
        when(repository.findById(11L)).thenReturn(Optional.of(product));

        ProductResponse response = new ProductService(repository).get(11L);

        assertThat(response.category()).isEqualTo("Electronics");
        assertThat(response.price()).isEqualByComparingTo("39.99");
    }
}
