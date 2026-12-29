group "default" {
  targets = [
    "api-gateway",
    "appointment-service",
    "billing-service",
    "blood-donation-service",
    "config-server",
    "eureka-server",
    "event-volunteer-service",
    "forum-service",
    "medical-record-service",
    "user-service",
  ]
}

target "api-gateway" {
  context = "./api-gateway"
  tags = ["medilink/api-gateway:local"]
}

target "appointment-service" {
  context = "./appointment-service"
  tags = ["medilink/appointment-service:local"]
}

target "billing-service" {
  context = "./billing-service"
  tags = ["medilink/billing-service:local"]
}

target "blood-donation-service" {
  context = "./blood-donation-service"
  tags = ["medilink/blood-donation-service:local"]
}

target "config-server" {
  context = "./config-server"
  tags = ["medilink/config-server:local"]
}

target "eureka-server" {
  context = "./eureka-server"
  tags = ["medilink/eureka-server:local"]
}

target "event-volunteer-service" {
  context = "./event-volunteer-service"
  tags = ["medilink/event-volunteer-service:local"]
}

target "forum-service" {
  context = "./forum-service"
  tags = ["medilink/forum-service:local"]
}

target "medical-record-service" {
  context = "./medical-record-service"
  tags = ["medilink/medical-record-service:local"]
}

target "user-service" {
  context = "./user-service"
  tags = ["medilink/user-service:local"]
}
