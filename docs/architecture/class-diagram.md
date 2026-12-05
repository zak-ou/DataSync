# Modèle de classes

Les associations sont unidirectionnelles, chargées à la demande et sans cascade.

```mermaid
classDiagram
class AuditableEntity {
    <<abstract>>
    Instant createdAt
    Instant updatedAt
}
class User {
    UUID id
    String name
    String email
    String passwordHash
    UserRole role
}
class Project {
    UUID id
    String name
    String description
    User owner
}
class Device {
    UUID id
    String name
    DevicePlatform platform
    Project project
    User registeredBy
    Instant lastSyncAt
}
class SyncCollection {
    UUID id
    String name
    Project project
}
class Document {
    UUID id
    SyncCollection collection
    JsonNode data
    Long version
    boolean deleted
}
class SyncOperation {
    Project project
    UUID id
    Device device
    SyncCollection collection
    UUID documentId
    OperationType type
    JsonNode payload
    Long baseVersion
    Long resultVersion
    OperationStatus status
    String errorCode
    Instant createdAt
    Instant processedAt
}
class ChangeLog {
    UUID id
    Long cursor
    Project project
    SyncCollection collection
    UUID documentId
    OperationType operationType
    JsonNode snapshot
    Long version
    Instant createdAt
}
class UserRole {
    <<enumeration>>
    USER
    ADMIN
}
class DevicePlatform {
    <<enumeration>>
    ANDROID
    IOS
    WEB
    DESKTOP
    OTHER
}
class OperationType {
    <<enumeration>>
    CREATE
    UPDATE
    DELETE
}
class OperationStatus {
    <<enumeration>>
    PENDING
    APPLIED
    CONFLICT
    REJECTED
}
User ..> UserRole : role
AuditableEntity <|-- User
Project "0..*" --> "1" User : owner
AuditableEntity <|-- Project
Device ..> DevicePlatform : platform
Device "0..*" --> "1" Project : project
Device "0..*" --> "1" User : registeredBy
AuditableEntity <|-- Device
SyncCollection "0..*" --> "1" Project : project
AuditableEntity <|-- SyncCollection
Document "0..*" --> "1" SyncCollection : collection
AuditableEntity <|-- Document
SyncOperation "0..*" --> "1" Project : project
SyncOperation "0..*" --> "1" Device : device
SyncOperation "0..*" --> "1" SyncCollection : collection
SyncOperation ..> OperationType : type
SyncOperation ..> OperationStatus : status
ChangeLog "0..*" --> "1" Project : project
ChangeLog "0..*" --> "1" SyncCollection : collection
ChangeLog ..> OperationType : operationType
```
