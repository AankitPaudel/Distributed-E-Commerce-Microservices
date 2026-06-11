output "cluster_name" {
  description = "EKS cluster name."
  value       = aws_eks_cluster.main.name
}

output "aws_region" {
  description = "AWS region."
  value       = var.aws_region
}

output "ecr_repositories" {
  description = "ECR repository URLs by service."
  value       = { for name, repo in aws_ecr_repository.services : name => repo.repository_url }
}

output "postgres_endpoint" {
  description = "RDS PostgreSQL endpoint."
  value       = aws_db_instance.postgres.address
}

output "redis_endpoint" {
  description = "ElastiCache Redis endpoint."
  value       = aws_elasticache_replication_group.redis.primary_endpoint_address
}

output "rabbitmq_endpoint" {
  description = "Amazon MQ RabbitMQ endpoint hostname."
  value       = trimsuffix(trimprefix(aws_mq_broker.rabbitmq.instances[0].endpoints[0], "amqps://"), ":5671")
}

output "kubernetes_endpoint_secret_command" {
  description = "Command to create the Kubernetes endpoint secret after Terraform apply."
  value = join(" ", [
    "kubectl -n commerceflow create secret generic commerceflow-db-endpoints",
    "--from-literal=AUTH_DB_HOST=${aws_db_instance.postgres.address}",
    "--from-literal=PRODUCT_DB_HOST=${aws_db_instance.postgres.address}",
    "--from-literal=CART_DB_HOST=${aws_db_instance.postgres.address}",
    "--from-literal=ORDER_DB_HOST=${aws_db_instance.postgres.address}",
    "--from-literal=INVENTORY_DB_HOST=${aws_db_instance.postgres.address}",
    "--from-literal=NOTIFICATION_DB_HOST=${aws_db_instance.postgres.address}",
    "--from-literal=REDIS_HOST=${aws_elasticache_replication_group.redis.primary_endpoint_address}",
    "--from-literal=RABBIT_HOST=${trimsuffix(trimprefix(aws_mq_broker.rabbitmq.instances[0].endpoints[0], "amqps://"), ":5671")}"
  ])
}
