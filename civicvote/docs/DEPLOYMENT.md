# Deploying CivicVote to Azure (Docker + Terraform)

**Target:** one Azure VM running the whole platform with Docker Compose, created by Terraform, served over HTTPS at a free Azure DNS name.
**Cost:** a `Standard_B2s` VM (2 vCPU, 4 GB) is roughly $30–40/month. *Azure for Students* gives $100 credit with no credit card. Stop the VM when you're not using it (see §6).

```
                 Internet
                    │  https://civicvote-xxxxxx.centralindia.cloudapp.azure.com
                    ▼
 ┌──────────────── Azure (created by Terraform) ────────────────────────────┐
 │ Resource group · VNet/Subnet · NSG firewall (80, 443 open; 22 SSH only)   │
 │ Static public IP + DNS name · Ubuntu 22.04 VM (Standard_B2s + 4 GB swap)  │
 │  ┌───────────────────── Docker Compose on the VM ──────────────────────┐  │
 │  │ Caddy :443 (auto Let's Encrypt HTTPS, security headers)            │  │
 │  │   └─► API Gateway :8080 (serves the React UI + routes the API)      │  │
 │  │         ├─► Auth · Election · Voting · Result services (lb://)      │  │
 │  │         └─ Eureka :8761 (localhost only — SSH tunnel)               │  │
 │  │ PostgreSQL 16 (volume) — 4 databases, one per service               │  │
 │  └─────────────────────────────────────────────────────────────────────┘  │
 └───────────────────────────────────────────────────────────────────────────┘
```

## Files
| File | Purpose |
|---|---|
| `civicvote/Dockerfile` | Multi-stage build used for all 6 services (`--build-arg MODULE=…`): Maven build, then a slim JRE running as a non-root user |
| `civicvote/deploy/docker-compose.yml` | The whole platform: health checks, start-up order, memory limits, private network |
| `civicvote/deploy/Caddyfile` | HTTPS reverse proxy with automatic certificates |
| `civicvote/deploy/postgres-init.sql` | Creates the 4 service databases |
| `civicvote/deploy/terraform/azure/*.tf` | Infrastructure as code (resource group, network, firewall, IP/DNS, VM, generated secrets) |
| `civicvote/deploy/terraform/azure/cloud-init.yaml.tftpl` | First boot: installs Docker, adds swap, clones the repo, writes `.env`, runs `docker compose up -d --build` |
| `civicvote/deploy/smoke-test.sh` | Checks a deployment from your laptop |
| `.github/workflows/ci.yml` | Also builds every Docker image and validates the Terraform on each push |

## 1. Before you start (once)
1. **Push the code to GitHub.** The VM clones `main` from GitHub, so every change must be pushed first. Check that the **CI run is green** (it now builds all Docker images too).
2. **The repository must be public**, or the VM can't clone it. GitHub → Settings → General → Danger Zone → Change visibility. (For a private repo, use `repo_url = "https://<token>@github.com/…"` with a read-only token.)
3. **Activate Azure for Students** with your KLU e-mail at https://azure.microsoft.com/free/students. No credit card is needed.

## 2. Open Azure Cloud Shell (no installs needed)
Go to https://portal.azure.com, click the **`>_` Cloud Shell** icon in the top bar, and choose **Bash**. Terraform, the Azure CLI and git are pre-installed and already logged in.

> Prefer your Mac? Install the tools with `brew install azure-cli hashicorp/tap/terraform` (update the Xcode Command Line Tools first), run `az login`, then follow the same steps.

## 3. Configure
```bash
git clone https://github.com/Akhil-28407/SOA_PROJECT.git
cd SOA_PROJECT/civicvote/deploy/terraform/azure
[ -f ~/.ssh/id_ed25519.pub ] || ssh-keygen -t ed25519 -N "" -f ~/.ssh/id_ed25519
cp terraform.tfvars.example terraform.tfvars
sed -i "s/00000000-0000-0000-0000-000000000000/$(az account show --query id -o tsv)/" terraform.tfvars
cat terraform.tfvars        # check subscription_id, repo_url, location
```

## 4. Deploy
```bash
terraform init
terraform apply             # review the plan (8 resources + secrets) and type: yes
```
Terraform takes about 2 minutes and prints `app_url`, `ssh_command` and so on. **The VM then builds and starts everything for about 10–12 minutes.** To watch it:
```bash
$(terraform output -raw follow_first_boot)      # Ctrl-C when you see "CIVICVOTE DEPLOYED"
```

## 5. Use it
```bash
terraform output app_url                         # open in a browser
terraform output -raw admin_password; echo       # admin login: admin@civicvote.edu / this password
```
Check the deployment from a terminal:
```bash
../../smoke-test.sh "$(terraform output -raw app_url)" "$(terraform output -raw admin_password)"
```
Eureka dashboard (deliberately not public):
```bash
$(terraform output -raw eureka_dashboard_tunnel)    # then open http://localhost:8761
```

## 6. Day-to-day operations
| Task | Command |
|---|---|
| Deploy new code | push to GitHub, then `ssh azureuser@<fqdn> civicvote-redeploy` |
| Logs | `ssh azureuser@<fqdn>` then `cd /opt/civicvote/civicvote/deploy && docker compose logs -f api-gateway` |
| Status | `docker compose ps` (on the VM) |
| **Stop billing for compute** | `$(terraform output -raw stop_vm)` (or the **Stop** button in the portal) |
| Start again | `$(terraform output -raw start_vm)`. Same IP and URL; containers restart automatically |
| Remove everything | `terraform destroy` |

## 7. Troubleshooting
| Symptom | Fix |
|---|---|
| `RequestDisallowedByAzure` / region not allowed | Student subscriptions only allow some regions. Set `location = "southindia"` (or `eastus`, `westeurope`) in `terraform.tfvars`, then apply again |
| `SkuNotAvailable` / quota | Try `vm_size = "Standard_B2ms"` or another region |
| Site not reachable right after apply | The first build is still running (§4), so wait for "CIVICVOTE DEPLOYED" |
| Browser certificate warning for the first minute | Caddy is still getting the Let's Encrypt certificate; refresh after 1–2 minutes |
| `git clone` failed in cloud-init log | The repo is private (see §1.2) |
| A service keeps restarting | `docker compose logs <service>` on the VM. `docker compose up -d` restarts it |

## 8. Security notes (for the viva)
- Only **80/443** are open to the world. SSH (22) can be limited to your IP with `ssh_allowed_cidr`. Password login is disabled (SSH keys only).
- Database, Eureka and the services are **not reachable from the internet**: they live on a private Docker network. Eureka is bound to `127.0.0.1`.
- Secrets (DB password, JWT secret, internal API key, admin password) are **generated by Terraform** (`random_password`), written only to the VM's `.env` (mode 600), and never committed. Terraform state contains them, so keep `terraform.tfstate` private.
- HTTPS everywhere (Let's Encrypt via Caddy), HSTS, `X-Frame-Options`, `nosniff`. Containers run as a **non-root** user with memory limits.
- `OTP_DEV_MODE=true` shows one-time codes on screen because no mail server is configured. For a real deployment set `otp_dev_mode = false` and configure SMTP (`MAIL_HOST`, `MAIL_USERNAME`, `MAIL_PASSWORD`).

## 9. What to tell faculty (Rubric 4: cloud deployment & infrastructure)
- **Docker:** each microservice is a container built from one multi-stage Dockerfile. Compose runs 8 containers with health checks, dependency ordering, restart policies and memory limits.
- **IaC (Terraform):** the whole Azure environment (network, firewall, static IP with DNS name, VM, secrets) is code. `terraform apply` builds it from nothing, and `terraform destroy` removes it. CI validates the Terraform on every push.
- **Automation:** cloud-init provisions the VM with no manual steps (Docker install, swap, clone, configuration, start-up). `civicvote-redeploy` rolls out new commits.
- **Working URL:** `https://civicvote-xxxxxx.<region>.cloudapp.azure.com` over HTTPS with a valid certificate. The smoke test proves the deployment is healthy.
