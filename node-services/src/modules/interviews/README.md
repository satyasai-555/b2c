# Interviews module

This module owns interview persistence, state transitions, upload grants, and candidate ownership checks. Configure `AZURE_STORAGE_ACCOUNT`, `AZURE_STORAGE_CONTAINER`, and `AZURE_STORAGE_BLOB_ENDPOINT`. The storage adapter uses `DefaultAzureCredential` and a short-lived HTTPS-only user-delegation SAS scoped to one blob with create/write permissions.
