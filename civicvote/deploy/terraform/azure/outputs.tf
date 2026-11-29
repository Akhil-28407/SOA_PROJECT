output "app_url" {
  description = "Public URL of CivicVote (HTTPS certificate is issued automatically)"
  value       = "https://${azurerm_public_ip.ip.fqdn}"
}

output "public_ip" {
  value = azurerm_public_ip.ip.ip_address
}

output "ssh_command" {
  value = "ssh ${var.admin_username}@${azurerm_public_ip.ip.fqdn}"
}

output "eureka_dashboard_tunnel" {
  description = "Run this, then open http://localhost:8761"
  value       = "ssh -N -L 8761:localhost:8761 ${var.admin_username}@${azurerm_public_ip.ip.fqdn}"
}

output "follow_first_boot" {
  description = "Watch the first build/start-up (about 10 minutes)"
  value       = "ssh ${var.admin_username}@${azurerm_public_ip.ip.fqdn} 'sudo tail -f /var/log/cloud-init-output.log'"
}

output "admin_email" {
  value = var.bootstrap_admin_email
}

output "admin_password" {
  description = "Show with: terraform output -raw admin_password"
  value       = random_password.admin.result
  sensitive   = true
}

output "resource_group" {
  value = azurerm_resource_group.rg.name
}

output "vm_name" {
  value = azurerm_linux_virtual_machine.vm.name
}

output "stop_vm" {
  description = "Stop compute billing while not demoing (URL and IP are kept)"
  value       = "az vm deallocate -g ${azurerm_resource_group.rg.name} -n ${azurerm_linux_virtual_machine.vm.name}"
}

output "start_vm" {
  value = "az vm start -g ${azurerm_resource_group.rg.name} -n ${azurerm_linux_virtual_machine.vm.name}"
}
