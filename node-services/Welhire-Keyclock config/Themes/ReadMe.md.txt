
### Steps to setup the theme in the Keycloak 26.3.0

```bash
docker cp ./welhire_keycloak_theme 4c089c0e6042:/opt/keycloak/themes

sudo docker exec b09994e917f7 sh -c "printf '\nspi-theme-cache-themes=false\nspi-theme-cache-templates=false\n' >> /opt/keycloak/conf/keycloak.conf"
sudo docker restart b09994e917f7

docker exec -it 4c089c0e6042 bash
cd /opt/keycloak/bin/
./kc.sh build
./kc.sh show-config

```

Then select the themes in the realm settings.