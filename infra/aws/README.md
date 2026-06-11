# CommerceFlow AWS Infrastructure

This Terraform stack provisions a realistic AWS deployment target for CommerceFlow:

- VPC with public and private subnets
- EKS cluster and managed node group
- ECR repositories for each microservice image
- RDS PostgreSQL for service databases
- ElastiCache Redis for product caching
- Amazon MQ RabbitMQ for asynchronous messaging
- Secrets Manager entry for application secrets

## Apply

```bash
cd infra/aws
cp terraform.tfvars.example terraform.tfvars
terraform init
terraform plan
terraform apply
```

After apply, configure kubectl:

```bash
aws eks update-kubeconfig --region us-east-1 --name commerceflow-dev
```

Install the AWS Load Balancer Controller before using `k8s/ingress.yaml`. The ingress is configured for an internet-facing ALB with IP targets.

Create Kubernetes secrets:

```bash
kubectl apply -f ../../k8s/namespace.yaml
kubectl -n commerceflow create secret generic commerceflow-secrets \
  --from-literal=JWT_SECRET="replace-with-64-char-production-secret" \
  --from-literal=DB_PASSWORD="replace-with-rds-password" \
  --from-literal=RABBIT_PASS="replace-with-amazon-mq-password"
terraform output -raw kubernetes_endpoint_secret_command
```

Run the printed endpoint secret command, then deploy:

```bash
kubectl apply -k ../../k8s
```

For a lower-cost portfolio demo, destroy resources when finished:

```bash
terraform destroy
```
