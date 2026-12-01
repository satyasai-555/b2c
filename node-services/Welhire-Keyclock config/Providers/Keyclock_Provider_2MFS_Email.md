# Keyclock providers

### keycloak-2fa-email-authenticator

https://github.com/mesutpiskin/keycloak-2fa-email-authenticator

https://github.com/mesutpiskin/keycloak-2fa-email-authenticator/blob/main/LICENSE
Apache License
Version 2.0, January 2004
http://www.apache.org/licenses/

### Build steps

```
java -version
mvn -version
git clone https://github.com/mesutpiskin/keycloak-2fa-email-authenticator.git
cd keycloak-2fa-email-authenticator

mvn clean package

target/keycloak-2fa-email-authenticator-26.0.0-SNAPSHOT.jar

cp target/keycloak-2fa-email-authenticator-26.0.0-SNAPSHOT.jar <keycloak-home>/providers/

docker cp target/keycloak-2fa-email-authenticator-26.0.0-SNAPSHOT.jar 4c089c0e6042:/opt/keycloak/providers

bin/kc.sh build

```

### Email Configuration
Don't forget to configure your realm's SMTP settings, otherwise no email will be send:

Login as admin on your KeyCloak installation.
Switch to your realm
Click Realm settings from the menu on the left.
Click on the Email-tab and enter your smpt data.

### Authentication Flow
Create new browser login authentication flow and add Email OTP flow after Username Password Form.