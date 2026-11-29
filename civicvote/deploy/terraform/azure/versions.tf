terraform {
  required_version = ">= 1.5.0"
  required_providers {
    azurerm = {
      source  = "hashicorp/azurerm"
      version = "~> 4.0"
    }
    random = {
      source  = "hashicorp/random"
      version = "~> 3.6"
    }
  }
}

provider "azurerm" {
  features {}
  # Authentication comes from `az login`.
  subscription_id = var.subscription_id
  # A new (student) subscription has almost no resource providers registered, and the
  # default "legacy" mode registers ~60 of them first, which can hang for many minutes.
  # Register only the two this deployment uses.
  resource_provider_registrations = "none"
  resource_providers_to_register  = ["Microsoft.Compute", "Microsoft.Network"]
}
