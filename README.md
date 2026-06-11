# CommerceFlow

Distributed E-Commerce Microservices Platform built with Java 17, Spring Boot, Spring Cloud Gateway, Spring Security, JWT, PostgreSQL, Redis, RabbitMQ, Docker Compose, Swagger/OpenAPI, JUnit, and Mockito.

## Architecture

```mermaid
flowchart LR
    Client[Client / Frontend] --> Gateway[API Gateway :8080]
    Gateway --> Auth[Auth Service :8081]
    Gateway --> Product[Product Service :8082]
    Gateway --> Cart[Cart Service :8083]
    Gateway --> Order[Order Service :8084]
    Gateway --> Inventory[Inventory Service :8085]
    Gateway --> Payment[Payment Service :8086]
    Product --> Redis[(Redis)]
    Auth --> AuthDb[(authdb)]
    Product --> ProductDb[(productdb)]
    Cart --> CartDb[(cartdb)]
    Order --> OrderDb[(orderdb)]
    Inventory --> InventoryDb[(inventorydb)]
    Notification[Notification Service :8087] --> NotificationDb[(notificationdb)]
    Order -- order.created --> Rabbit[(RabbitMQ)]
    Rabbit --> Inventory
    Payment -- payment.success / payment.failed --> Rabbit
    Rabbit --> Order
    Rabbit --> Notification
```

## Order Flow

1. User registers or logs in through `auth-service` and receives a JWT.
2. User browses products through `product-service`; product reads are cached in Redis.
3. User adds items to `cart-service`.
4. User creates an order through `order-service`, which stores the order as `PENDING` and publishes `order.created`.
5. `inventory-service` reserves stock when it receives `order.created`.
6. `payment-service` simulates success or failure and publishes a payment event.
7. `order-service` updates status to `PAID` or `CANCELLED`.
8. `notification-service` logs fake email notifications for order and payment events.

## Services

| Service | Port | Responsibility |
| --- | ---: | --- |
| api-gateway | 8080 | Routes requests, validates JWT, CORS |
| auth-service | 8081 | Registration, login, JWT, roles |
| product-service | 8082 | Product CRUD, search/filter, Redis cache |
| cart-service | 8083 | User cart item management |
| order-service | 8084 | Order creation, history, status, events |
| inventory-service | 8085 | Stock, reservations, release/reduction |
| payment-service | 8086 | Mock payment processing |
| notification-service | 8087 | Fake email notification logs |

## Run

Prerequisites:

- Java 17+
- Maven 3.9+
- Docker and Docker Compose

Build locally:

```bash
mvn clean test
mvn clean package
```

Run the full platform:

```bash
docker compose up --build
```

## AWS Cloud Deployment

CommerceFlow includes an AWS deployment layer that upgrades the project from a local Docker demo into a cloud-ready backend platform.

Cloud stack:

- EKS for Kubernetes orchestration
- ECR repositories for service images
- RDS PostgreSQL for service-level logical databases
- ElastiCache Redis for product caching
- Amazon MQ RabbitMQ for async events
- AWS Load Balancer Controller compatible ALB ingress
- Secrets Manager for infrastructure-level secrets
- GitHub Actions workflow for build, push, and deploy
- Kubernetes manifests for each microservice

```mermaid
flowchart LR
    Internet[Internet] --> ALB[AWS ALB Ingress]
    ALB --> Gateway[API Gateway on EKS]
    Gateway --> Services[Spring Boot Microservices on EKS]
    Services --> RDS[(RDS PostgreSQL)]
    Services --> Redis[(ElastiCache Redis)]
    Services --> MQ[(Amazon MQ RabbitMQ)]
    Actions[GitHub Actions] --> ECR[(Amazon ECR)]
    ECR --> Services
    Terraform[Terraform] --> AWS[AWS Infrastructure]
```

### Terraform Infrastructure

```bash
cd infra/aws
cp terraform.tfvars.example terraform.tfvars
terraform init
terraform plan
terraform apply
```

Configure kubectl:

```bash
aws eks update-kubeconfig --region us-east-1 --name commerceflow-dev
```

Install the AWS Load Balancer Controller before applying the ingress. In a real AWS account, this requires an IAM role for the controller service account.

Create application secrets:

```bash
cd ../..
kubectl apply -f k8s/namespace.yaml
kubectl -n commerceflow create secret generic commerceflow-secrets \
  --from-literal=JWT_SECRET="replace-with-64-char-production-secret" \
  --from-literal=DB_PASSWORD="replace-with-rds-password" \
  --from-literal=RABBIT_PASS="replace-with-amazon-mq-password"
```

Create endpoint secrets from Terraform output:

```bash
cd infra/aws
terraform output -raw kubernetes_endpoint_secret_command
```

Run the printed `kubectl create secret` command, then deploy:

```bash
kubectl apply -k k8s
```

### GitHub Actions Deployment

The workflow at `.github/workflows/deploy-aws.yml` builds each service Docker image, pushes it to ECR, applies Kubernetes manifests, and rolls out the new image on EKS.

Required repository secret:

- `AWS_ROLE_TO_ASSUME`: IAM role ARN trusted by GitHub OIDC with ECR and EKS deployment permissions.

For portfolio use, keep this workflow as manual or main-branch deploy. For real production, add approval gates and environment separation.

Swagger UI is available per service, for example:

- `http://localhost:8081/swagger-ui.html`
- `http://localhost:8082/swagger-ui.html`
- `http://localhost:8084/swagger-ui.html`

RabbitMQ management UI:

- `http://localhost:15672`
- username: `commerce`
- password: `commerce`

## Sample API Calls

Register:

```bash
curl -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"email":"user@example.com","fullName":"Demo User","password":"password123"}'
```

Create admin user:

```bash
curl -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"email":"admin@example.com","fullName":"Admin User","password":"password123","adminCode":"COMMERCEFLOW_ADMIN"}'
```

Login:

```bash
TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"admin@example.com","password":"password123"}' | jq -r .token)
```

Create product:

```bash
curl -X POST http://localhost:8080/api/products \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"name":"Mechanical Keyboard","description":"Hot-swappable keyboard","category":"Electronics","price":89.99,"stock":100}'
```

Seed inventory:

```bash
curl -X PUT http://localhost:8080/api/inventory/1 \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"quantity":100}'
```

Add to cart:

```bash
curl -X POST http://localhost:8080/api/carts/1/items \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"productId":1,"productName":"Mechanical Keyboard","unitPrice":89.99,"quantity":2}'
```

Create order:

```bash
curl -X POST http://localhost:8080/api/orders \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"userId":1,"items":[{"productId":1,"productName":"Mechanical Keyboard","unitPrice":89.99,"quantity":2}]}'
```

Process successful payment:

```bash
curl -X POST http://localhost:8080/api/payments \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"orderId":1,"amount":179.98,"forceSuccess":true}'
```

## Resume Description

Distributed E-Commerce Microservices Platform: Built a production-style e-commerce backend using Spring Boot microservices, API Gateway, JWT authentication, PostgreSQL, Redis, RabbitMQ, and Docker. Designed independent services for users, products, cart, orders, inventory, payments, and notifications, enabling asynchronous order processing and service-to-service communication. Implemented Redis caching, event-driven workflows, containerized deployment, Swagger API documentation, and automated testing with JUnit/Mockito.

Cloud upgrade version:

Distributed E-Commerce Microservices Platform: Built and cloud-deployed a production-style e-commerce backend using Spring Boot microservices, Spring Cloud Gateway, JWT authentication, PostgreSQL, Redis, RabbitMQ, Docker, Kubernetes, Terraform, and AWS. Provisioned EKS, RDS PostgreSQL, ElastiCache Redis, Amazon MQ, ECR, ALB ingress, and GitHub Actions CI/CD to demonstrate a realistic backend deployment workflow.

## Resume Bullets

- Designed and developed a distributed e-commerce backend using Spring Boot microservices, Spring Cloud Gateway, and JWT authentication to support secure user, product, cart, order, payment, and inventory workflows.
- Implemented event-driven communication with RabbitMQ for asynchronous order processing, payment confirmation, inventory updates, and notification delivery.
- Integrated PostgreSQL with service-level databases and Redis caching to improve product lookup performance and reduce repeated database queries.
- Containerized all services using Docker Compose and documented APIs with Swagger/OpenAPI, creating a production-style backend system ready for deployment and testing.
- Added unit tests using JUnit and Mockito and configured a GitHub Actions CI pipeline for automated build validation.
- Extended the platform with AWS deployment using Terraform, EKS, RDS PostgreSQL, ElastiCache Redis, Amazon MQ RabbitMQ, ECR, ALB ingress, Kubernetes manifests, and GitHub Actions CI/CD.
