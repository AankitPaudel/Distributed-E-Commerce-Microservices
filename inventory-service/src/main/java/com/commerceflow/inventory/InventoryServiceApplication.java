package com.commerceflow.inventory;

import jakarta.persistence.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;

@SpringBootApplication
public class InventoryServiceApplication {
    static final String EXCHANGE = "commerceflow.events";

    public static void main(String[] args) {
        SpringApplication.run(InventoryServiceApplication.class, args);
    }

    @Bean
    TopicExchange commerceExchange() {
        return new TopicExchange(EXCHANGE);
    }

    @Bean
    Queue inventoryQueue() {
        return QueueBuilder.durable("inventory.events").build();
    }

    @Bean
    Binding inventoryOrderCreated(Queue inventoryQueue, TopicExchange commerceExchange) {
        return BindingBuilder.bind(inventoryQueue).to(commerceExchange).with("order.created");
    }

    @Bean
    Binding inventoryPaymentSuccess(Queue inventoryQueue, TopicExchange commerceExchange) {
        return BindingBuilder.bind(inventoryQueue).to(commerceExchange).with("payment.success");
    }

    @Bean
    Binding inventoryPaymentFailed(Queue inventoryQueue, TopicExchange commerceExchange) {
        return BindingBuilder.bind(inventoryQueue).to(commerceExchange).with("payment.failed");
    }

    @Bean
    org.springframework.amqp.support.converter.MessageConverter jsonMessageConverter() {
        return new org.springframework.amqp.support.converter.Jackson2JsonMessageConverter();
    }
}

@RestController
@RequestMapping("/api/inventory")
class InventoryController {
    private final InventoryService inventory;

    InventoryController(InventoryService inventory) {
        this.inventory = inventory;
    }

    @GetMapping("/{productId}")
    StockResponse get(@PathVariable Long productId) {
        return inventory.get(productId);
    }

    @PutMapping("/{productId}")
    StockResponse upsert(@PathVariable Long productId, @Valid @RequestBody StockRequest request) {
        return inventory.upsert(productId, request.quantity());
    }
}

@Service
class InventoryService {
    private final StockRepository stocks;
    private final ReservationRepository reservations;

    InventoryService(StockRepository stocks, ReservationRepository reservations) {
        this.stocks = stocks;
        this.reservations = reservations;
    }

    StockResponse get(Long productId) {
        Stock stock = stocks.findByProductId(productId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Stock not found"));
        return StockResponse.from(stock);
    }

    @Transactional
    StockResponse upsert(Long productId, int quantity) {
        Stock stock = stocks.findByProductId(productId).orElseGet(() -> {
            Stock created = new Stock();
            created.productId = productId;
            return created;
        });
        stock.available = quantity;
        return StockResponse.from(stocks.save(stock));
    }

    @RabbitListener(queues = "inventory.events")
    @Transactional
    void handle(Object event) {
        if (event instanceof java.util.Map<?, ?> payload && payload.containsKey("items")) {
            reserve((Number) payload.get("orderId"), (List<java.util.Map<String, Object>>) payload.get("items"));
        } else if (event instanceof java.util.Map<?, ?> payload && Boolean.TRUE.equals(payload.get("success"))) {
            complete(((Number) payload.get("orderId")).longValue());
        } else if (event instanceof java.util.Map<?, ?> payload && Boolean.FALSE.equals(payload.get("success"))) {
            release(((Number) payload.get("orderId")).longValue());
        }
    }

    private void reserve(Number orderIdNumber, List<java.util.Map<String, Object>> items) {
        Long orderId = orderIdNumber.longValue();
        for (java.util.Map<String, Object> item : items) {
            Long productId = ((Number) item.get("productId")).longValue();
            int quantity = ((Number) item.get("quantity")).intValue();
            Stock stock = stocks.findByProductId(productId).orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Stock missing for product " + productId));
            if (stock.available < quantity) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Insufficient stock for product " + productId);
            }
            stock.available -= quantity;
            stock.reserved += quantity;
            stocks.save(stock);
            Reservation reservation = new Reservation();
            reservation.orderId = orderId;
            reservation.productId = productId;
            reservation.quantity = quantity;
            reservations.save(reservation);
        }
    }

    private void complete(Long orderId) {
        reservations.findByOrderId(orderId).forEach(reservation -> {
            Stock stock = stocks.findByProductId(reservation.productId).orElseThrow();
            stock.reserved -= reservation.quantity;
            stocks.save(stock);
        });
        reservations.deleteByOrderId(orderId);
    }

    private void release(Long orderId) {
        reservations.findByOrderId(orderId).forEach(reservation -> {
            Stock stock = stocks.findByProductId(reservation.productId).orElseThrow();
            stock.reserved -= reservation.quantity;
            stock.available += reservation.quantity;
            stocks.save(stock);
        });
        reservations.deleteByOrderId(orderId);
    }
}

@Entity
class Stock {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @Column(nullable = false, unique = true)
    Long productId;
    int available;
    int reserved;
}

@Entity
class Reservation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    Long orderId;
    Long productId;
    int quantity;
}

@Repository
interface StockRepository extends JpaRepository<Stock, Long> {
    java.util.Optional<Stock> findByProductId(Long productId);
}

@Repository
interface ReservationRepository extends JpaRepository<Reservation, Long> {
    List<Reservation> findByOrderId(Long orderId);
    void deleteByOrderId(Long orderId);
}

record StockRequest(@NotNull @Min(0) Integer quantity) {}
record StockResponse(Long productId, int available, int reserved) {
    static StockResponse from(Stock stock) {
        return new StockResponse(stock.productId, stock.available, stock.reserved);
    }
}
