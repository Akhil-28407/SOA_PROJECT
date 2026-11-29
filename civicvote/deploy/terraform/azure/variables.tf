variable "subscription_id" {
  description = "Azure subscription id — run: az account show --query id -o tsv"
  type        = string
}

variable "location" {
  description = "Azure region. Azure for Students only allows some regions; if you get RequestDisallowedByAzure try southindia, eastus or westeurope."
  type        = string
  default     = "centralindia"
}

variable "prefix" {
  description = "Name prefix for every resource (lowercase letters/digits)"
  type        = string
  default     = "civicvote"
}

variable "vm_size" {
  description = "VM size. Standard_B2s = 2 vCPU / 4 GB RAM (enough for 6 services + PostgreSQL with 4 GB swap)."
  type        = string
  default     = "Standard_B2s"
}

variable "admin_username" {
  description = "Linux user for SSH"
  type        = string
  default     = "azureuser"
}

variable "ssh_public_key_path" {
  description = "Your SSH public key (create one with: ssh-keygen -t ed25519)"
  type        = string
  default     = "~/.ssh/id_ed25519.pub"
}

variable "ssh_allowed_cidr" {
  description = "Who may SSH to the VM. Use your own IP for safety, e.g. \"203.0.113.10/32\" (find it at https://ifconfig.me)."
  type        = string
  default     = "*"
}

variable "repo_url" {
  description = "Git repository the VM clones and builds (must be public, or include a read token)"
  type        = string
}

variable "repo_branch" {
  description = "Branch to deploy"
  type        = string
  default     = "main"
}

variable "bootstrap_admin_email" {
  description = "E-mail of the first administrator account"
  type        = string
  default     = "admin@civicvote.edu"
}

variable "otp_dev_mode" {
  description = "true = OTP sign-in codes are shown on screen (demo without a mail server)"
  type        = bool
  default     = true
}
