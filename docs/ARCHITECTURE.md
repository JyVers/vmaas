# VMaaS
**VM as a Service (VMaaS)** is a platform used to **deploy and monitor VM and Workloads** from a Web-UI. Behind the scene, it uses **kubevirt** inside a Kubernetes cluster. A Quarkus API handles requests from the React frontend and talks directly to the kube-api server to create, delete, get or lists resources.

The application is divided into 4 main modules:
- **Keycloak Module** used to authenticate users and handle permissions.
- **RBAC Module** used to provision a Kubernetes environment for each user and issue a namespace-scoped credential for Quarkus to use on the user's behalf.
- **VM Module** used to deploy and manage predefined VM templates inside user-namespace.
- **Workload Module** used to deploy and manage containers and Pods inside user-namespace.

## RBAC Module

On account creation, the RBAC module creates a Namespace, a ServiceAccount, a Role with permissions limited to that namespace, and a RoleBinding that grants the Role to the ServiceAccount.

After Keycloak authenticates the user, the authentication module asks the RBAC module to request a short-lived token for the user's ServiceAccount from the Kubernetes API. Quarkus keeps the token server-side and associates it with the user's VMaaS session. The browser receives only the VMaaS session cookie. For authenticated VM and workload requests, Quarkus uses the server-side token to call the Kubernetes API on the user's behalf, where the RoleBinding limits access to the user's namespace.

The RBAC Module should then be able to manage the following resources: Namespace, ServiceAccount, Role, RoleBinding, ServiceAccount/Token. This limited scope is defined by a ServiceAccount, a Role and a RoleBinding associated with the authentication module Pod.

## Domain-Driven Design

The software architecture is structured through Domain-Driven Design. All the code should respect this layered-architecture.

| Layer | Responsibility |
|---|---|
| HTTP Layer | HTTP endpoints, request validation and responses. |
| Service Layer | Business logic and use case orchestration. |
| Repository Layer | Direct interactions with Kubernetes, databases or external APIs. |
| Ports | Interfaces defining contracts between services and repositories. |
| Domains | Business entities, value objects and business rules. |
