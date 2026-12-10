# Interviews module

Interview persistence, questions, answers, lifecycle, speech tokens, upload grants, storage verification, and evaluation are owned by `java-services` under `/api/v1/interview`. The legacy Node candidate interview API has been removed. Interview, interview setup, and JD requests are no longer proxied by Node; the frontend interview client calls `VITE_JAVA_API_BASE_URL` directly.
