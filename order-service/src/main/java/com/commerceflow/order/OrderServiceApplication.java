package com.commerceflow.order;

import jakarta.persistence.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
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
import java.time.Instant;
import java.util.List;
import java.util.Map;

@SpringBootApplication
public class OrderServiceApplication {
    static final String EXCHANGE = "commerceflow.events";
    static final String ORDER_CREATED_KEY = "order.created";
    static final String PAYMENT_SUCCESS_KEY = "payment.success";
    static final String PAYMENT_FAILED_KEY = "payment.failed";

    public static void main(String[] args) {
        SpringApplication.run(OrderServiceApplication.class, args);
    }

    @Bean
    TopicExchange commerceExchange() {
        return new TopicExchange(EXCHANGE);
    }

    @Bean
    Queue orderPaymentsQueue() {
        return QueueBuilder.durable("order.payments").build();
    }

    @Bean
    Binding orderPaymentSuccess(Queue orderPaymentsQueue, TopicExchange commerceExchange) {
        return BindingBuilder.bind(orderPaymentsQueue).to(commerceExchange).with(PAYMENT_SUCCESS_KEY);
    }

    @Bean
    Binding orderPaymentFailed(Queue orderPaymentsQueue, TopicExchange commerceExchange) {
        return BindingBuilder.bind(orderPaymentsQueue).to(commerceExchange).with(PAYMENT_FAILED_KEY);
    }

    @Bean
    org.springframework.amqp.support.converter.MessageConverter jsonMessageConverter() {
        return new org.springframework.amqp.support.converter.Jackson2JsonMessageConverter();
    }
}

@RestController
@RequestMapping("/api/orders")
class OrderController {
    private final OrderService orders;

    OrderController(OrderService orders) {
        this.orders = orders;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    OrderResponse create(@Valid @RequestBody CreateOrderRequest request) {
        return orders.create(request);
    }

    @GetMapping("/user/{userId}")
    List<OrderResponse> history(@PathVariable Long userId) {
        return orders.history(userId);
    }

    @GetMapping("/{id}")
    OrderResponse get(@PathVariable Long id) {
        return orders.get(id);
    }

    @PatchMapping("/{id}/status")
    OrderResponse status(@PathVariable Long id, @RequestParam OrderStatus status) {
        return orders.status(id, status);
    }
}

@Service
class OrderService {
    private final OrderRepository orders;
    private final RabbitTemplate rabbit;

    OrderService(OrderRepository orders, RabbitTemplate rabbit) {
        this.orders = orders;
        this.rabbit = rabbit;
    }

    @Transactional
    OrderResponse create(CreateOrderRequest request) {
        if (request.items().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Order requires at least one item");
        }
        CustomerOrder order = new CustomerOrder();
        order.userId = request.userId();
        order.status = OrderStatus.PENDING;
        order.items = request.items().stream().map(item -> OrderItem.from(order, item)).toList();
        order.total = order.items.stream().map(i -> i.unitPrice.multiply(BigDecimal.valueOf(i.quantity))).reduce(BigDecimal.ZERO, BigDecimal::add);
        CustomerOrder saved = orders.save(order);
        rabbit.convertAndSend(OrderServiceApplication.EXCHANGE, OrderServiceApplication.ORDER_CREATED_KEY, OrderCreatedEvent.from(saved).toMap());
        return OrderResponse.from(saved);
    }

    List<OrderResponse> history(Long userId) {
        return orders.findByUserIdOrderByCreatedAtDesc(userId).stream().map(OrderResponse::from).toList();
    }

    OrderResponse get(Long id) {
        return orders.findById(id).map(OrderResponse::from).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
    }

    @Transactional
    OrderResponse status(Long id, OrderStatus status) {
        CustomerOrder order = orders.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        order.status = status;
        return OrderResponse.from(orders.save(order));
    }

    @RabbitListener(queues = "order.payments")
    @Transactional
    void onPayment(Map<String, Object> event) {
        Long orderId = ((Number) event.get("orderId")).longValue();
        boolean success = Boolean.TRUE.equals(event.get("success"));
        CustomerOrder order = orders.findById(orderId).orElseThrow();
        order.status = success ? OrderStatus.PAID : OrderStatus.CANCELLED;
        orders.save(order);
    }
}

@Entity
@Table(name = "orders")
class CustomerOrder {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @Column(nullable = false)
    Long userId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    OrderStatus status;
    @Column(nullable = false)
    BigDecimal total;
    @Column(nullable = false)
    Instant createdAt = Instant.now();
    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    List<OrderItem> items = new java.util.ArrayList<>();
}

@Entity
class OrderItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @ManyToOne(fetch = FetchType.LAZY)
    CustomerOrder order;
    @Column(nullable = false)
    Long productId;
    @Column(nullable = false)
    String productName;
    @Column(nullable = false)
    BigDecimal unitPrice;
    @Column(nullable = false)
    Integer quantity;

    static OrderItem from(CustomerOrder order, OrderItemRequest request) {
        OrderItem item = new OrderItem();
        item.order = order;
        item.productId = request.productId();
        item.productName = request.productName();
        item.unitPrice = request.unitPrice();
        item.quantity = request.quantity();
        return item;
    }
}

enum OrderStatus { PENDING, PAID, SHIPPED, CANCELLED }

@Repository
interface OrderRepository extends JpaRepository<CustomerOrder, Long> {
    List<CustomerOrder> findByUserIdOrderByCreatedAtDesc(Long userId);
}

record CreateOrderRequest(@NotNull Long userId, List<OrderItemRequest> items) {}
record OrderItemRequest(@NotNull Long productId, @NotNull String productName, @NotNull BigDecimal unitPrice, @Min(1) Integer quantity) {}
record OrderItemResponse(Long productId, String productName, BigDecimal unitPrice, Integer quantity) {
    static OrderItemResponse from(OrderItem item) {
        return new OrderItemResponse(item.productId, item.productName, item.unitPrice, item.quantity);
    }
}
record OrderResponse(Long id, Long userId, OrderStatus status, BigDecimal total, Instant createdAt, List<OrderItemResponse> items) {
    static OrderResponse from(CustomerOrder order) {
        return new OrderResponse(order.id, order.userId, order.status, order.total, order.createdAt, order.items.stream().map(OrderItemResponse::from).toList());
    }
}
record OrderCreatedEvent(Long orderId, Long userId, BigDecimal total, List<OrderItemRequest> items) {
    static OrderCreatedEvent from(CustomerOrder order) {
        return new OrderCreatedEvent(order.id, order.userId, order.total,
                order.items.stream().map(item -> new OrderItemRequest(item.productId, item.productName, item.unitPrice, item.quantity)).toList());
    }

    Map<String, Object> toMap() {
        return Map.of("orderId", orderId, "userId", userId, "total", total, "items", items);
    }
}
