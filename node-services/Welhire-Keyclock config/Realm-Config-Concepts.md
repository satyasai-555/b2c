### Authorization Client

| S No | realm       | Global/tenant specific | Client Name                    | visibility(Open Internet)            | Credentials                           | Autorization Flow         | tenantid:entityids        | Comment                                                                     | Users                   | Default Roles                           |
| ---- | ----------- | ---------------------- | ------------------------------ | ------------------------------------ | ------------------------------------- | ------------------------- | ------------------------- | --------------------------------------------------------------------------- | ----------------------- | --------------------------------------- |
| 1    | welhire-app | Global                 | auth_client                    | public, Client authentication off    | NA                                    | Authentication flow on    | all tenant: all entity id | Authorization client for the public access                                  | any user                | Inherited from user authenticated       |
| 2    | welhire-app | welspun tenant         | welpro                         | restricted, Client authentication on | Client Authenticator(ClientID Secret) | Direct access grants on   | welspun: \*               | Should work on all welpro intergration into welspun tenant id only          | welpro                  | Inherited from user welpro only         |
| 3    | welhire-app | NA                     | auth_client_sa                 | restricted, Client authentication on | Client Authenticator(ClientID Secret) | Service accounts roles on | \*:\*                     | Auth client for Onboarding - From Pricing page backend                      | NA                      | R-WH-SUPER-ADMIN                        |
| 4    | welhire-app | Global                 | auth_client_intr_svc           | restricted, Client authentication on | Client Authenticator(ClientID Secret) | Direct access grants on   | \*:\*                     | Internal Facing - Auth Client for Interservice Communication inside Welhire | scheduler\* & shadown\* | Inherited from user authenticated       |
| 5    | welhire-app | NA                     | auth_client_sa_app             | restricted, Client authentication on | Client Authenticator(ClientID Secret) | Service accounts roles on | \*:\*                     | Auth client for Onboarding - From Super Admin App backend                   | NA                      | R-WH-SUPER-ADMIN                        |
| 6    | welhire-app | Each tenant            | <auth_tenant_name_entity_name> | restricted, Client authentication on | Client Authenticator(ClientID Secret) | Direct access grants on   | tenantid:billingid        | External Facing - Auth Client for Exporter CDC for tenantid:billingid       | exporter\*              | Inherited from exporter\* authenticated |

---

### Flow Diagram

```mermaid
flowchart LR
    A["Auth Clients (All)"]
    B["Keycloak"]
    C["Wel Gateway"]
    D["All Microservices"]

    A -->|1.Auth| B
    A -->|2.Bearer| C
    C -->|3.Verify| B
    C -->|4.Success| D
    D -->|4.Verify| B
```

---

### Every Organization User settings

| S No | tenant(Organization) | Client Name                    | User Name   | Comments                                                                               | Services Invoking this |
| ---- | -------------------- | ------------------------------ | ----------- | -------------------------------------------------------------------------------------- | ---------------------- |
| 1    | tenantid             | auth_client_intr_svc           | scheduler\* | Source/ Orginator - Running scheduler task for this Organization                       | interview, privacy,    |
| 2    | tenantid             | auth_client_intr_svc           | shadow\*    | External source - Interservice task for this Organization                              | Career, Adapter        |
| 3    | tenantid             | auth_client                    | any(\*)     | Physical User logged in system - Flows through all the microservices                   | any(\*)                |
| 4    | tenantid             | <auth_tenant_name_entity_name> | exporter\*  | External Facing - Auth Client/ exporter\* user for Exporter CDC for tenantid:billingid | Adapter, any(\*)       |

---
