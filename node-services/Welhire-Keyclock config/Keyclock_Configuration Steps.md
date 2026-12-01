
JWT

Scopes
tenant_id
all_bill_entities
user_bill_entities


## Master Realm


Console url
http://127.0.0.1:8080/admin/master/console/

temporary username
admin/admin

permanent username
deepak/ 2ct#Eq!NwqA)g0cS

role
	-> admin
	-> default-roles-master
	

Realm : welhire-app

users
deepak / password@123 - 


## Realm : welhire-app

## client app : 

auth_client_gw
PeNlUspHB8RDAU9wMfTt6b8ehd2TkAPf

### Endpoints 
OpenID Endpoint Configuration  : http://127.0.0.1:8080/realms/welhire-app/.well-known/openid-configuration
SAML 2.0 Identity Provider Metadata : http://127.0.0.1:8080/realms/welhire-app/protocol/saml/descriptor

deepak / password123
deepak_raja / password123

```
D:\Onedrive\OneDrive - Welspun Group\Code\Wel-Infra\business-services\wel-auth\keycloak_pkce_tester>
D:\Onedrive\OneDrive - Welspun Group\Code\Wel-Infra\business-services\wel-auth\keycloak_pkce_tester>npm install
D:\Onedrive\OneDrive - Welspun Group\Code\Wel-Infra\business-services\wel-auth\keycloak_pkce_tester>npm start
```
http://localhost:3000

/login

```
{
"access_token": "",
"expires_in": 300,
"refresh_expires_in": 0,
"refresh_token": "",
"token_type": "Bearer",
"id_token": "",
"not-before-policy": 0,
"session_state": "e9e6dd26-16c2-4f02-a21e-d1fc34e7ed57",
"scope": "openid offline_access email profile"
}

```

Console 
	tokens.refresh_token=""

http://localhost:3000

/refresh
{
  "access_token": "",
  "expires_in": 300,
  "refresh_expires_in": 0,
  "refresh_token": "",
  "token_type": "Bearer",
  "id_token": "",
  "not-before-policy": 0,
  "session_state": "e9e6dd26-16c2-4f02-a21e-d1fc34e7ed57",
  "scope": "openid offline_access email profile"
}

http://localhost:3000

Console 
	tokens.id_token=""
	
/verify
{
  "exp": 1756316086,
  "iat": 1756315786,
  "auth_time": 1756315597,
  "jti": "4375b0d7-16b7-3a69-ff69-c53d3f27221e",
  "iss": "http://localhost:8080/realms/welhire-app",
  "aud": "auth_client",
  "sub": "9ee2b948-bf09-4c7f-874e-ef43e596c8a4",
  "typ": "ID",
  "azp": "auth_client",
  "sid": "e9e6dd26-16c2-4f02-a21e-d1fc34e7ed57",
  "at_hash": "mY6KKBvIDJOC3azFyVTojw",
  "acr": "1",
  "email_verified": true,
  "name": "Deepak Raja",
  "preferred_username": "deepak",
  "given_name": "Deepak",
  "family_name": "Raja",
  "email": "ddeepakraja@yahoo.com"
}


Console 
	tokens.access_token=""

/userinfo
{
  "sub": "9ee2b948-bf09-4c7f-874e-ef43e596c8a4",
  "email_verified": true,
  "name": "Deepak Raja",
  "preferred_username": "deepak",
  "given_name": "Deepak",
  "family_name": "Raja",
  "email": "ddeepakraja@yahoo.com"
}

Console 
	tokens.access_token
	
/introspect

{
  "error": "invalid_request",
  "error_description": "Client not allowed."
}

This will not work for public client 

/logout

curl -k -X POST "https://40.81.244.140/auth/realms/welhire-app/protocol/openid-connect/token" \
  -H "Content-Type: application/x-www-form-urlencoded" \
  -d "client_id=<your-client-id>" \
  -d "client_secret=<your-secret>" \
  -d "grant_type=client_credentials"

curl -k -X POST "https://40.81.244.140/auth/realms/welhire-app/protocol/openid-connect/token" \
  -H "Content-Type: application/x-www-form-urlencoded" \
  -d "grant_type=authorization_code" \
  -d "client_id=<your-client-id>" \
  -d "client_secret=<your-secret>" \
  -d "code=<auth-code-from-login>" \
  -d "redirect_uri=<your-redirect-uri>"





curl -H "Authorization: Bearer " http://localhost:9001/user/profile


eyJhbGciOiJSUzI1NiIsInR5cCIgOiAiSldUIiwia2lkIiA6ICI4eV9EVG5VdEF4UTk2bHgyM2VBYW1WS053R29UdUtybWJmQ1F0Sm5sTFZJIn0.eyJleHAiOjE3NTg0NjE3MTMsImlhdCI6MTc1ODQ2MTQxMywiYXV0aF90aW1lIjoxNzU4NDYxNDEzLCJqdGkiOiJvZnJ0YWM6ZmJjOTkxMWYtOTVlZi0xMGNjLTRlZGYtMDMwYTJiMGMzODg3IiwiaXNzIjoiaHR0cHM6Ly80MC44MS4yNDQuMTQwL2F1dGgvcmVhbG1zL3dlbGhpcmUtYXBwIiwiYXVkIjoiYWNjb3VudCIsInN1YiI6ImU0MjIyYWMxLTU2NWQtNGQ3MC04NWM5LTNjOTU0OGMzZDc3MiIsInR5cCI6IkJlYXJlciIsImF6cCI6ImF1dGhfY2xpZW50Iiwic2lkIjoiMWE5NDQ0NzctN2Y5Ni00NmE4LWFjZTQtN2FmMjJhOWYxYzk1IiwiYWxsb3dlZC1vcmlnaW5zIjpbImh0dHA6Ly9sb2NhbGhvc3Q6MzAwMC8iXSwicmVhbG1fYWNjZXNzIjp7InJvbGVzIjpbImRlZmF1bHQtcm9sZXMtd2VsaGlyZS1hcHAiLCJvZmZsaW5lX2FjY2VzcyIsInVtYV9hdXRob3JpemF0aW9uIiwiUi1XSC1BRE1JTiIsIlAtV0gtQURNSU5fMSJdfSwicmVzb3VyY2VfYWNjZXNzIjp7ImFjY291bnQiOnsicm9sZXMiOlsibWFuYWdlLWFjY291bnQiLCJtYW5hZ2UtYWNjb3VudC1saW5rcyIsInZpZXctcHJvZmlsZSJdfX0sInNjb3BlIjoib3BlbmlkIGVtYWlsIG9mZmxpbmVfYWNjZXNzIiwidGVuYW50X2lkIjp7IndlbHNwdW4iOnsiYmlsbF9lbnRpdHlfMiI6WyJXVFNMIl0sImJpbGxfZW50aXR5XzAiOlsiV0xMIl0sImlkIjoiNTdiMzEwNzYtN2Y3OS00NjllLWE4ZDQtOGE0ZDg5NDU2MDI0IiwiYmlsbF9lbnRpdHlfMSI6WyJXT0xQIl19fSwiZW1haWxfdmVyaWZpZWQiOnRydWUsInVzZXJfYmlsbF9lbnRpdGllcyI6WyJXVFNMIl0sImVtYWlsIjoiYWRpdHlhX3NpbmdoQHdlbHNwdW4uY29tIn0.hRL2D-XxRc4W9TJmG2n6khn52UoXzi43TCOJxc67i3smBy87Myzd5wJ-BiEBD-tMnX2rLHnZwCiB151a98zcf9d4jbkBDWE8SCsN-ODCqkuQhohPu5qPvGb8NRSB5LC34J45N4rOMdlnchKcz8gdz0zh2zKr9F_rVTyVwc7-BFXc9W3jMMa9QLIDii26YDKttHUV-NyOk5fhGStTeDurcZ-bQgWAovHcdMNur0widsUU-5PD17VWl3zYj52JICGPnK16EU_rUyR9ap-wSu4DSUtmHKFhGYnWlyiCcMLUVY7KEm71jN5GbaYJumxih_RdvFJVuwjiWD7f6kQWqXQqCA


curl -H "Authorization: Bearer eyJhbGciOiJSUzI1NiIsInR5cCIgOiAiSldUIiwia2lkIiA6ICI4eV9EVG5VdEF4UTk2bHgyM2VBYW1WS053R29UdUtybWJmQ1F0Sm5sTFZJIn0.eyJleHAiOjE3NTg2MzY3NzcsImlhdCI6MTc1ODYzNjQ3NywiYXV0aF90aW1lIjoxNzU4NjM2NDc3LCJqdGkiOiJvZnJ0YWM6ZTU4ODc0ZDctNDcxNy1kYzcxLTgxYzgtMjg1M2M5YzNmYTAxIiwiaXNzIjoiaHR0cHM6Ly91YXQud2VsaGlyZS5haS9hdXRoL3JlYWxtcy93ZWxoaXJlLWFwcCIsImF1ZCI6ImFjY291bnQiLCJzdWIiOiJlNDIyMmFjMS01NjVkLTRkNzAtODVjOS0zYzk1NDhjM2Q3NzIiLCJ0eXAiOiJCZWFyZXIiLCJhenAiOiJhdXRoX2NsaWVudCIsInNpZCI6Ijc3MjA1NDI4LTlkZGUtNDAwMi1iZmIxLTVlNTQxODQyNDdlZSIsImFsbG93ZWQtb3JpZ2lucyI6WyJodHRwOi8vbG9jYWxob3N0OjMwMDAvIl0sInJlYWxtX2FjY2VzcyI6eyJyb2xlcyI6WyJkZWZhdWx0LXJvbGVzLXdlbGhpcmUtYXBwIiwib2ZmbGluZV9hY2Nlc3MiLCJ1bWFfYXV0aG9yaXphdGlvbiIsIlItV0gtQURNSU4iLCJQLVdILUFETUlOXzEiXX0sInJlc291cmNlX2FjY2VzcyI6eyJhY2NvdW50Ijp7InJvbGVzIjpbIm1hbmFnZS1hY2NvdW50IiwibWFuYWdlLWFjY291bnQtbGlua3MiLCJ2aWV3LXByb2ZpbGUiXX19LCJzY29wZSI6Im9wZW5pZCBlbWFpbCBvZmZsaW5lX2FjY2VzcyIsInRlbmFudF9pZCI6eyJ3ZWxzcHVuIjp7ImJpbGxfZW50aXR5XzIiOlsiV1RTTCJdLCJiaWxsX2VudGl0eV8wIjpbIldMTCJdLCJpZCI6IjU3YjMxMDc2LTdmNzktNDY5ZS1hOGQ0LThhNGQ4OTQ1NjAyNCIsImJpbGxfZW50aXR5XzEiOlsiV09MUCJdfX0sImVtYWlsX3ZlcmlmaWVkIjp0cnVlLCJ1c2VyX2JpbGxfZW50aXRpZXMiOlsiV1RTTCJdLCJlbWFpbCI6ImFkaXR5YV9zaW5naEB3ZWxzcHVuLmNvbSJ9.Q6kNfzgLbt01OHuVQZbt9Q7SN2LReHxEPJduFd8H_EoMA3s3_aV1G2iFWoibVbfm-KKENrKzfi1pk9aT9b94qefe_HZYm9NR_C6xDLgGD2b41ffIFHo9pmQUCQql9ysCbeU4kIx2CXm97-CLDKPxd4yvvFttEp1uoOhWdRmq5xYJvdJO2zg7Rk4WLUt63aw6GLF_ffxZJwnyf5Kc84L9cbXqfohWN0h_IZ2aJnsssc0bncaFcUyeC_MUqIps041KCxr01pWXVHUVjpvT_RMIYlxEgVZ08ZCC3gdPWUvOfXXmrKkiNfZ9g4e3qxWYPmZe-icaoGRPY0v5aORnuotveA" http://localhost:9001/api/job-jd/profile

curl -H "Authorization: Bearer eyJhbGciOiJSUzI1NiIsInR5cCIgOiAiSldUIiwia2lkIiA6ICI4eV9EVG5VdEF4UTk2bHgyM2VBYW1WS053R29UdUtybWJmQ1F0Sm5sTFZJIn0.eyJleHAiOjE3NTg2NTkzMzQsImlhdCI6MTc1ODY1OTAzNCwiYXV0aF90aW1lIjoxNzU4NjU5MDM0LCJqdGkiOiJvZnJ0YWM6MDM1MjUyMDYtYjc3OS1iODliLWI1YWMtMjA1OGUwMzI1OTk0IiwiaXNzIjoiaHR0cHM6Ly91YXQud2VsaGlyZS5haS9hdXRoL3JlYWxtcy93ZWxoaXJlLWFwcCIsImF1ZCI6ImFjY291bnQiLCJzdWIiOiJlNDIyMmFjMS01NjVkLTRkNzAtODVjOS0zYzk1NDhjM2Q3NzIiLCJ0eXAiOiJCZWFyZXIiLCJhenAiOiJhdXRoX2NsaWVudCIsInNpZCI6ImZiNTMyMWQzLWIzZDgtNDg3Ny05Yzk0LTQ2ZmQ4MzcxNDk5ZCIsImFsbG93ZWQtb3JpZ2lucyI6WyJodHRwOi8vbG9jYWxob3N0OjMwMDAvIl0sInJlYWxtX2FjY2VzcyI6eyJyb2xlcyI6WyJkZWZhdWx0LXJvbGVzLXdlbGhpcmUtYXBwIiwib2ZmbGluZV9hY2Nlc3MiLCJ1bWFfYXV0aG9yaXphdGlvbiIsIlItV0gtQURNSU4iLCJQLVdILUFETUlOXzEiXX0sInJlc291cmNlX2FjY2VzcyI6eyJhY2NvdW50Ijp7InJvbGVzIjpbIm1hbmFnZS1hY2NvdW50IiwibWFuYWdlLWFjY291bnQtbGlua3MiLCJ2aWV3LXByb2ZpbGUiXX19LCJzY29wZSI6Im9wZW5pZCBlbWFpbCBvZmZsaW5lX2FjY2VzcyIsInRlbmFudF9pZCI6eyJ3ZWxzcHVuIjp7ImJpbGxfZW50aXR5XzIiOlsiV1RTTCJdLCJiaWxsX2VudGl0eV8wIjpbIldMTCJdLCJpZCI6IjU3YjMxMDc2LTdmNzktNDY5ZS1hOGQ0LThhNGQ4OTQ1NjAyNCIsImJpbGxfZW50aXR5XzEiOlsiV09MUCJdfX0sImVtYWlsX3ZlcmlmaWVkIjp0cnVlLCJ1c2VyX2JpbGxfZW50aXRpZXMiOlsiV1RTTCJdLCJlbWFpbCI6ImFkaXR5YV9zaW5naEB3ZWxzcHVuLmNvbSJ9.lj99NgIHpXHNDszB1yT0OehF7TxB2N6xdnifKZu9Rlf_C8VrHjCMe5Cl5G4xW-M7VsOs7DaFw5jVoFXHKRsuP6-YiAoJHjunJjIYNp1cEzljYf84yvvP6hV_Cj2DvjB7TiYYi8IM1ymohPLL2DtpjqMLGdRHn73LSYdd-dxsGqthETTKZ2YD2kqJWoT84TleG4xNcIA-_l37zeP5iv7Y1SZ6dp3-PX3W26EK5ZTP66-ORpWoj_XSk6PueaodCUFY_ZFByWyjw_PdF3kDz1XlqbiXRkXeMJHMg9brojpw2wiIAPuGQCM7j9t1Lkd_iVJVvU7UTPDz6KD0D17yd8Xq6Q" http://localhost:9001/api/interview/startinterview




Authorization: Bearer <access_token>
/api/job-jd/


                .pathMatchers("/api/job-jd/*").hasRole("R-WH-ADMIN")
                .pathMatchers("/api/cv/*").hasRole("R-WH-ADMIN")
                .pathMatchers("/api/interview/*").hasRole("R-WH-ADMIN")
                .pathMatchers("/api/archival/*").hasRole("R-WH-ADMIN")
                .pathMatchers("/api/candidate/*").hasRole("R-WH-ADMIN")