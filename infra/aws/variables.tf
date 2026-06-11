variable "aws_region" {
  description = "AWS region used for CommerceFlow."
  type        = string
  default     = "us-east-1"
}

variable "project_name" {
  description = "Project name prefix for AWS resources."
  type        = string
  default     = "commerceflow"
}

variable "environment" {
  description = "Deployment environment name."
  type        = string
  default     = "dev"
}

variable "vpc_cidr" {
  description = "CIDR range for the CommerceFlow VPC."
  type        = string
  default     = "10.40.0.0/16"
}

variable "db_username" {
  description = "PostgreSQL admin username."
  type        = string
  default     = "commerce"
}

variable "db_password" {
  description = "PostgreSQL password. Use TF_VAR_db_password or a tfvars file."
  type        = string
  sensitive   = true
}

variable "rabbitmq_username" {
  description = "RabbitMQ username for Amazon MQ."
  type        = string
  default     = "commerce"
}

variable "rabbitmq_password" {
  description = "RabbitMQ password. Use TF_VAR_rabbitmq_password or a tfvars file."
  type        = string
  sensitive   = true
}

variable "jwt_secret" {
  description = "JWT signing secret for Kubernetes services."
  type        = string
  sensitive   = true
}
